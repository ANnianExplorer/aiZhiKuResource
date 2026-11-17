package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * MySQL 同步写入策略（Stage 1 正确性基线）。
 *
 * <p>关系、状态、回执、计数在同一事务完成；这是 Redis/MQ 对照的基准，
 * 不允许为了性能削掉回执或版本语义。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class MysqlLikeWriteStrategy implements LikeWriteStrategy {

    @Resource
    private LikeApplyService likeApplyService;

    @Override
    public LikeWriteMode supportMode() {
        return LikeWriteMode.MYSQL;
    }

    @Override
    public LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent) {
        return likeApplyService.apply(command, ip, userAgent);
    }
}
