package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 异步写入策略（Stage 4 实现）。
 *
 * <p>Stage 1 只保留入口，返回 50001；Stage 4 在这里生成消息并返回 ACCEPTED，
 * 真正的终态由消费者调用 {@link LikeApplyService} 后写入回执。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class MqLikeWriteStrategy implements LikeWriteStrategy {

    @Override
    public LikeWriteMode supportMode() {
        return LikeWriteMode.MQ;
    }

    @Override
    public LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent) {
        throw new BusinessException(ErrorCode.OPERATION_ERROR, "MQ 异步模式将在 Stage 4 启用");
    }
}
