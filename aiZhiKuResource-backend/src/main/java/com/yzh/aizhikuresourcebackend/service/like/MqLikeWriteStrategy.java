package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 异步写入策略（Stage 4）。
 *
 * <p>本策略只负责“受理”：Broker 返回 SEND_OK 后返回 ACCEPTED，
 * 真正的终态由 {@code LikeConsumer} 批量调用 {@link LikeApplyService} 后写入回执。
 *
 * <p>结果语义：
 * <ul>
 *   <li>{@link LikeCommandStatusEnum#ACCEPTED}：Broker 已确认，HTTP 202；</li>
 *   <li>{@link LikeCommandStatusEnum#UNKNOWN}：发送结果未知，HTTP 200，客户端轮询；</li>
 *   <li>{@link LikeMqUnavailableException}：Broker 不可用，HTTP 503。</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class MqLikeWriteStrategy implements LikeWriteStrategy {

    @Resource
    private LikeCommandProducer producer;

    @Override
    public LikeWriteMode supportMode() {
        return LikeWriteMode.MQ;
    }

    @Override
    public LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent) {
        // 生产端在发送前完成开关检查、序列化和 SEND_OK 判定；本方法只做状态映射。
        LikeCommandProducer.SendOutcome outcome = producer.send(command);
        LikeCommandStatusEnum status = outcome == LikeCommandProducer.SendOutcome.ACCEPTED
                ? LikeCommandStatusEnum.ACCEPTED
                : LikeCommandStatusEnum.UNKNOWN;
        // ACCEPTED/UNKNOWN 都尚未落库：resultVersion/resultLiked 为 null，changed=false。
        // 客户端拿到 ACCEPTED 后必须轮询回执，不能把 202 当成已生效。
        return LikeCommandResultVO.pending(command.requestId(), status);
    }
}
