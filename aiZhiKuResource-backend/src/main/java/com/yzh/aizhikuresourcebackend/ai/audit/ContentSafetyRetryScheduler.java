package com.yzh.aizhikuresourcebackend.ai.audit;

import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.constant.ContentSafetyConstant;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 内容安全熔断补扫消费者
 * <p>
 * 闭环：IMS 熔断 → fallback 入 retry-queue → 本任务每 5 分钟出队重扫。
 * 失败闭环（不丢任务）：熔断开 → executeScan 的 fallback 重新入队（正常返回，无异常上抛）；
 * 熔断关（滑动窗口内前 N 次失败）→ BusinessException 上抛 → 此处 catch 后重新入队。
 * 两条路径互斥，不会重复入队。
 * <p>
 * ⚠️ 必须跨 Bean 调用 executeScan：同类内 this.xxx() 会绕过 @CircuitBreaker 代理。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Component
@Slf4j
public class ContentSafetyRetryScheduler {

    /** 每轮最多出队条数（熔断滑动窗口 5 次即开，50 条/轮足够覆盖单轮积压） */
    private static final int BATCH_SIZE = 50;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private ContentSafetyScanExecutor contentSafetyScanExecutor;

    @Scheduled(fixedDelay = 5 * 60 * 1000)            // 每 5 分钟
    @DistributedScheduledLock(key = "aiZhiKu:content-safety:retry", leaseSeconds = 300)
    public void consumeRetryQueue() {
        // ⚠️ 2026-08-06 修复：批量 LPOP（LPOP key count）需 Redis 6.2+，低版本报
        // "ERR wrong number of arguments for 'lpop'"。改为循环单条 LPOP（兼容所有版本）；
        // 多实例并发安全由 @DistributedScheduledLock 保证（同一时刻仅一个实例消费），单条出队无竞争。
        // 每轮最多 BATCH_SIZE 条：循环遇空队列提前退出，单条开销可忽略（5 分钟一轮）。
        List<String> items = new ArrayList<>(BATCH_SIZE);
        for (int i = 0; i < BATCH_SIZE; i++) {
            String item = stringRedisTemplate.opsForList().leftPop(ContentSafetyConstant.RETRY_QUEUE_KEY);
            if (item == null) {
                break;   // 队列为空
            }
            items.add(item);
        }
        if (items.isEmpty()) {
            return;
        }
        for (String item : items) {
            // 载荷格式：type:id:scanType:urlsJson（urlsJson 内含冒号，split 限 4 段）
            String[] parts = item.split(":", 4);
            if (parts.length != 4) {
                log.warn("[Layer0] 重试队列脏数据，丢弃: {}", item);
                continue;
            }
            try {
                Long targetId = Long.parseLong(parts[1]);
                List<String> urls = JSONUtil.toList(parts[3], String.class);
                contentSafetyScanExecutor.executeScan(parts[0], targetId, urls, parts[2]);
            } catch (Exception e) {
                // 熔断关闭窗口内的失败：重新入队保证不丢（熔断开时 fallback 已入队，不会重复）
                log.warn("[Layer0] 补扫失败，重新入队: {}, err={}", item, e.getMessage());
                stringRedisTemplate.opsForList().rightPush(ContentSafetyConstant.RETRY_QUEUE_KEY, item);
            }
        }
    }
}
