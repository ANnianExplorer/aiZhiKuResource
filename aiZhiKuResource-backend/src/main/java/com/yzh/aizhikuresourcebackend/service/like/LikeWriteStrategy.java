package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;

/**
 * 点赞写入策略。
 *
 * <p>三条压测对照入口的唯一切换点：策略只决定“命令如何进入写路径”，
 * 幂等、版本和回执规则仍在 {@link LikeApplyService}，禁止在策略里复制业务裁决。
 *
 * <p>新增模式时只加一个实现 Bean；{@code LikeCommandServiceImpl} 通过
 * {@code List<LikeWriteStrategy>} 查找，不需要改路由代码。
 *
 * @author yzh
 * @since 2026/11/17
 */
public interface LikeWriteStrategy {

    /**
     * 本策略支持的写入模式。
     *
     * @return 写入模式
     */
    LikeWriteMode supportMode();

    /**
     * 提交一条已校验的点赞命令。
     *
     * @param command   不可变命令
     * @param ip        客户端 IP，仅审计
     * @param userAgent 客户端 UA，仅审计
     * @return 命令结果；同步策略返回终态，MQ 策略返回 ACCEPTED
     */
    LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent);
}
