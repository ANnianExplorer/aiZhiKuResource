package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.DistributionSummary;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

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

    /** 最近一次采样的消费组积压；Gauge 持有稳定引用，避免每次采样新建仪表。 */
    private final AtomicLong mqLagHolder = new AtomicLong();

    /** 懒注册的积压 Gauge；Micrometer 的 register 幂等，但显式缓存可避免每 3 秒构造一次 Builder。 */
    private volatile Gauge mqLagGauge;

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
     * 记录一条写命令的端到端耗时（只含策略执行，不含提交后的缓存/计数维护）。
     *
     * @param mode       写入模式
     * @param status     命令终态
     * @param durationMs 耗时（毫秒）
     */
    public void commandDuration(LikeWriteMode mode, LikeCommandStatusEnum status, long durationMs) {
        Timer.builder("like.command.duration")
                .description("点赞写命令耗时")
                .tag("mode", mode.name())
                .tag("status", status.name())
                .register(meterRegistry)
                .record(Math.max(0L, durationMs), TimeUnit.MILLISECONDS);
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

    /**
     * 记录一次 MQ 发送结果。
     *
     * @param result ok / unknown / unavailable
     */
    public void mqSend(String result) {
        Counter.builder("like.mq.send")
                .description("点赞 MQ 发送结果")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录一次消息消费结果。
     *
     * @param result success / invalid / retry
     */
    public void mqConsume(String result) {
        Counter.builder("like.mq.consume")
                .description("点赞 MQ 消费结果")
                .tag("result", result)
                .register(meterRegistry)
                .increment();
    }

    /**
     * 记录一批消费的大小与耗时。
     *
     * <p>不把 batchSize 作为标签：批次大小是连续值，做成标签会膨胀时间序列。
     *
     * @param size       本批合法消息数
     * @param durationMs 消费与落库耗时（毫秒）
     */
    public void mqBatch(int size, long durationMs) {
        DistributionSummary.builder("like.mq.batch")
                .description("点赞 MQ 单批消息数")
                .register(meterRegistry)
                .record(size);
        Timer.builder("like.mq.batch.duration")
                .description("点赞 MQ 单批处理耗时")
                .register(meterRegistry)
                .record(durationMs, TimeUnit.MILLISECONDS);
    }

    /**
     * 更新消费组积压 Gauge。
     *
     * @param lag 主队列 + 重试队列积压；负数按 0 处理
     */
    public void mqLag(long lag) {
        mqLagHolder.set(Math.max(0L, lag));
        if (mqLagGauge == null) {
            synchronized (this) {
                if (mqLagGauge == null) {
                    mqLagGauge = Gauge.builder("like.mq.lag", mqLagHolder,
                                    AtomicLong::doubleValue)
                            .description("点赞消费组积压消息数")
                            .register(meterRegistry);
                }
            }
        }
    }
}
