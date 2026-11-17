package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * 点赞模块指标出口。
 *
 * <p>标签只允许低基数值（模式、状态、事件类型），禁止把 userId / targetId
 * 放进标签，否则 Prometheus 时间序列会被热点资源撑爆。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class LikeMetrics {

    @Resource
    private MeterRegistry meterRegistry;

    /**
     * 记录一条写命令的终态。
     *
     * @param mode   写入模式
     * @param status 命令状态
     */
    public void command(LikeWriteMode mode, LikeCommandStatusEnum status) {
        Counter.builder("like.command")
                .description("点赞写命令数量")
                .tag("mode", mode.name())
                .tag("status", status.name())
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录一次缓存访问事件。
     *
     * @param kind  缓存类型：state / count
     * @param event 事件：hit / miss / put / stale_reject / lease_skip / error
     */
    public void cache(String kind, String event) {
        Counter.builder("like.cache.access")
                .description("点赞缓存访问次数")
                .tag("kind", kind)
                .tag("event", event)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录一次限流判定。
     *
     * @param result allow / block_user / block_ip / degrade / disabled
     */
    public void admission(String result) {
        Counter.builder("like.admission")
                .description("点赞命令限流判定")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    /**
     * Stage 3 计数访问事件。
     *
     * @param kind  base / delta
     * @param event hit / miss / put / error / lease_skip
     */
    public void countAccess(String kind, String event) {
        Counter.builder("like.count.access")
                .description("点赞实时计数访问次数")
                .tag("kind", kind)
                .tag("event", event)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 计数排水结果。
     *
     * @param result applied / duplicate / failed / skipped
     */
    public void countDrain(String result) {
        Counter.builder("like.count.drain")
                .description("点赞计数排水结果")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 计数对账结果。
     *
     * @param result clean / fixed / skipped / failed / disabled
     */
    public void countReconcile(String result) {
        Counter.builder("like.count.reconcile")
                .description("点赞计数对账结果")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }
}
