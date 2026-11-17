package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeRateLimitAlgorithm;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/**
 * 点赞写命令准入控制。
 *
 * <p>只做限流，不做鉴权/参数校验；放在命令解析之后、进入事务之前，
 * 非法请求不占用额度，合法脚本流量在写库前被挡住。
 *
 * <p>限流算法通过 {@link LikeRateLimitStrategy} 切换：默认滑动窗口，
 * 保证任意连续窗口内不超过配置值；可配置回退固定窗口。Redis 异常时
 * fail-open：点赞是低价值写操作，Redis 故障不应阻断全部用户；明确
 * 超限才抛 {@code OPERATION_ERROR}。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
@Slf4j
public class LikeAdmission {

    private static final String BLOCK_MESSAGE = "点赞操作过于频繁，请稍后再试";

    /**
     * 所有限流算法实现；按 {@link LikeRateLimitStrategy#supportAlgorithm()} 路由。
     */
    @Resource
    private List<LikeRateLimitStrategy> rateLimitStrategies;

    @Resource
    private LikeProperties properties;

    @Resource
    private LikeMetrics metrics;

    /**
     * 检查本次写命令是否放行。
     *
     * @param userId 操作用户 ID
     * @param ip     客户端 IP；为空时只检查用户维度
     * @throws BusinessException 明确超限时抛出 50001
     */
    public void check(long userId, String ip) {
        LikeProperties.RateLimit cfg = properties.getRateLimit();
        if (!cfg.isEnabled()) {
            metrics.admission("disabled");
            return;
        }
        LikeRateLimitAlgorithm algorithm = cfg.getAlgorithm();
        if (algorithm == null) {
            // 配置缺失属于部署错误；按 fail-open 处理，避免点赞全站不可用。
            metrics.admission("degrade");
            log.warn("点赞限流算法未配置，降级放行: userId={}", userId);
            return;
        }
        LikeRateLimitStrategy strategy = rateLimitStrategies.stream()
                .filter(item -> item.supportAlgorithm() == algorithm)
                .findFirst()
                .orElse(null);
        if (strategy == null) {
            // Bean 缺失同样是部署错误；不能把配置问题变成用户点赞失败。
            metrics.admission("degrade");
            log.warn("未找到点赞限流策略，降级放行: algorithm={}", algorithm);
            return;
        }

        // 每次请求生成唯一 member：滑动窗口不能用 requestId，
        // 否则同一 requestId 重放不会增加 ZCARD，等于绕过限流。
        String member = UUID.randomUUID().toString();
        try {
            if (!strategy.tryAcquire(userRateKey(algorithm, userId),
                    cfg.getUserLimit(), cfg.getWindowSeconds(), member)) {
                metrics.admission("block_user");
                throw new BusinessException(ErrorCode.OPERATION_ERROR, BLOCK_MESSAGE);
            }
            if (ip != null && !ip.isBlank()
                    && !strategy.tryAcquire(ipRateKey(algorithm, ip),
                    cfg.getIpLimit(), cfg.getWindowSeconds(), member)) {
                metrics.admission("block_ip");
                throw new BusinessException(ErrorCode.OPERATION_ERROR, BLOCK_MESSAGE);
            }
            metrics.admission("allow");
        } catch (BusinessException e) {
            // 超限是业务判定，必须原样上抛；不能被下面的降级分支吞掉。
            throw e;
        } catch (Exception e) {
            metrics.admission("degrade");
            log.debug("点赞限流降级（Redis 不可用）: userId={}", userId, e);
        }
    }

    /**
     * 选择用户维度 key。
     *
     * <p>固定窗口和滑动窗口使用不同后缀：String 与 ZSET 共用同一个 key
     * 会在算法切换时触发 WRONGTYPE，导致限流 fail-open。
     *
     * @param algorithm 限流算法
     * @param userId    用户 ID
     * @return 用户维度限流 key
     */
    private String userRateKey(LikeRateLimitAlgorithm algorithm, long userId) {
        return algorithm == LikeRateLimitAlgorithm.SLIDING
                ? LikeCacheKeys.rateUserSliding(userId)
                : LikeCacheKeys.rateUser(userId);
    }

    /**
     * 选择 IP 维度 key，后缀规则与 {@link #userRateKey} 一致。
     *
     * @param algorithm 限流算法
     * @param ip        客户端 IP
     * @return IP 维度限流 key
     */
    private String ipRateKey(LikeRateLimitAlgorithm algorithm, String ip) {
        return algorithm == LikeRateLimitAlgorithm.SLIDING
                ? LikeCacheKeys.rateIpSliding(ip)
                : LikeCacheKeys.rateIp(ip);
    }
}
