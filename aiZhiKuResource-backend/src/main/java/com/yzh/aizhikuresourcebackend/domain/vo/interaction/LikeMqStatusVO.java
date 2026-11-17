package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

/**
 * 点赞 MQ 消费组健康快照。
 *
 * <p>{@code lag}/{@code retryLag} 来自每个应用实例自己的只读采样；
 * 采样失败时 {@code healthy=false}，但不会阻断业务入口。
 *
 * @param enabled          MQ 入口开关
 * @param consumerEnabled  消费者开关
 * @param monitorEnabled   健康采样开关
 * @param topic            命令 Topic
 * @param consumerGroup    消费组
 * @param online           是否有在线消费者连接
 * @param healthy          在线且积压未超过阈值，且快照未过期
 * @param lag              主队列积压
 * @param retryLag         重试队列积压
 * @param maxLag           积压阈值
 * @param sampledAt        最近一次成功采样时间（epoch 毫秒）；0=尚未采样
 * @author yzh
 * @since 2026/11/17
 */
public record LikeMqStatusVO(boolean enabled, boolean consumerEnabled, boolean monitorEnabled,
                             String topic, String consumerGroup, boolean online, boolean healthy,
                             long lag, long retryLag, long maxLag, long sampledAt) {
}
