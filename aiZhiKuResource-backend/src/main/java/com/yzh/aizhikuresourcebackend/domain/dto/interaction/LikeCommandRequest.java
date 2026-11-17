package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;

/**
 * 点赞命令 HTTP 请求体。
 *
 * <p>字段使用字符串承载 ID/版本，避免前端 JavaScript 对大整数丢精度。
 * 该 record 不直接落库，只负责转换为不可变的 {@link LikeCommand}。
 *
 * @param requestId      客户端生成的规范 UUID，幂等键
 * @param targetType     资源类型（picture/document/video）
 * @param targetId       资源 ID（十进制字符串）
 * @param liked          目标状态：true=点赞，false=取消
 * @param expectedVersion 客户端读到的关系版本（十进制字符串）
 * @author yzh
 * @since 2026/11/17
 */
public record LikeCommandRequest(String requestId, String targetType, String targetId,
                                 Boolean liked, String expectedVersion) {

    /**
     * 构造并校验不可变命令。
     *
     * @param userId 当前登录用户
     * @return 已通过格式校验的命令
     * @throws com.yzh.aizhikuresourcebackend.exception.BusinessException 参数不合法时抛 40000
     */
    public LikeCommand command(long userId) {
        LikeCommand command = new LikeCommand(1, requestId, Long.toString(userId),
                targetType, targetId, liked, expectedVersion);
        command.validate();
        return command;
    }
}
