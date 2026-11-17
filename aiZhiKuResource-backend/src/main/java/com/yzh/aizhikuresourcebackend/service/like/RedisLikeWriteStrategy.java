package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import org.springframework.stereotype.Component;

/**
 * Redis 计数写入策略（Stage 3 实现）。
 *
 * <p>Stage 1 只保留入口：JMeter 可以提前固定路径和请求体，命中时返回 50001，
 * 明确区分“路径不存在”和“阶段未启用”。Stage 3 替换 submit 实现，复用
 * {@link LikeApplyService} 的关系/状态/回执事务，只把计数改成提交后 HINCRBY。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class RedisLikeWriteStrategy implements LikeWriteStrategy {

    @Override
    public LikeWriteMode supportMode() {
        return LikeWriteMode.REDIS;
    }

    @Override
    public LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent) {
        throw new BusinessException(ErrorCode.OPERATION_ERROR, "Redis 计数模式将在 Stage 3 启用");
    }
}
