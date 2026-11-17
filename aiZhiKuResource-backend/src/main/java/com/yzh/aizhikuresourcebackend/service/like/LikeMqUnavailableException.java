package com.yzh.aizhikuresourcebackend.service.like;

/**
 * RocketMQ 不可用（未初始化、连接失败、Topic 不存在）。
 *
 * <p>该异常由 Controller 映射为 HTTP 503，表示“Broker 没有确认受理”。
 * 与“发送结果未知”严格区分：未知时消息可能已经到达 Broker，不能返回 202，
 * 也不能当作失败；调用方保留 requestId 轮询回执即可。
 *
 * <p>故意不继承 {@code BusinessException}：项目约定业务异常返回 HTTP 200 +
 * body.code，而入口不可用必须是 503，压测脚本才能区分“被拒绝”和“未受理”。
 *
 * @author yzh
 * @since 2026/11/17
 */
public class LikeMqUnavailableException extends RuntimeException {

    /**
     * 构造不可用异常。
     *
     * @param message 诊断信息（不包含凭证）
     */
    public LikeMqUnavailableException(String message) {
        super(message);
    }

    /**
     * 构造不可用异常并保留原因。
     *
     * @param message 诊断信息（不包含凭证）
     * @param cause   底层异常
     */
    public LikeMqUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
