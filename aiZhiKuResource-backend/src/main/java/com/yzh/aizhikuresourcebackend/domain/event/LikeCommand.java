package com.yzh.aizhikuresourcebackend.domain.event;

import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.utils.LikeCommandValidator;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 不可变点赞命令。
 *
 * <p>同步路径、MQ 消息体和回执哈希共用同一份载荷。命令只描述“用户想把
 * 目标状态设置成什么”，不描述“翻转”，因此可以安全重试、重投和乱序判断。
 *
 * <p>字段全部用字符串承载 ID/版本：HTTP JSON 的 BIGINT 在 JS 侧会丢精度，
 * 字符串契约让前后端和 MQ 消息保持一致；进入持久化层前再调用
 * {@link #userIdLong()} / {@link #targetIdLong()} 转换。
 *
 * @param schemaVersion  载荷版本；新增字段时必须升版本，避免旧消费者误读
 * @param requestId      客户端生成的规范 UUID，幂等键
 * @param userId         操作用户 ID（十进制字符串）
 * @param targetType     资源类型（picture/document/video）
 * @param targetId       资源 ID（十进制字符串）
 * @param liked          目标状态：true=点赞，false=取消
 * @param expectedVersion 客户端读到的关系版本；0 表示从未有过状态行
 * @author yzh
 * @since 2026/11/17
 */
public record LikeCommand(int schemaVersion, String requestId, String userId,
                          String targetType, String targetId, Boolean liked,
                          String expectedVersion) {

    /**
     * 校验命令格式与取值范围。
     *
     * <p>该方法只做本地校验，不访问数据库；事务服务在加锁前调用一次，
     * 避免非法请求占用行锁。
     *
     * @throws com.yzh.aizhikuresourcebackend.exception.BusinessException 参数不合法时抛 40000
     */
    public void validate() {
        ThrowUtils.throwIf(schemaVersion != 1 || liked == null,
                ErrorCode.PARAMS_ERROR, "无效的点赞命令");
        LikeCommandValidator.validateRequestId(requestId);
        LikeCommandValidator.table(targetType);
        LikeCommandValidator.positive(userId);
        LikeCommandValidator.positive(targetId);
        // Long.MAX_VALUE 作为版本哨兵：后续 +1 会溢出，直接拒绝而不是让它变成负数。
        ThrowUtils.throwIf(LikeCommandValidator.nonnegative(expectedVersion) == Long.MAX_VALUE,
                ErrorCode.PARAMS_ERROR, "版本已达上限");
    }

    /**
     * 计算载荷哈希，用于判断同一 requestId 是否被复用于不同命令。
     *
     * <p>⚠️ 哈希故意不包含 requestId：它描述“业务载荷”，回执表用
     * {@code (userId, requestId)} 做唯一键，再用本哈希判断载荷是否一致。
     * 字段顺序和分隔符一旦上线就不能改，否则历史回执全部变成 KEY_REUSED。
     *
     * @return 64 位小写十六进制 SHA-256
     */
    public String hash() {
        validate();
        String canonical = schemaVersion + "|" + userId + "|" + targetType + "|"
                + targetId + "|" + liked + "|" + expectedVersion;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            // JDK 必然提供 SHA-256；走到这里说明运行环境被裁剪，属于不可恢复错误。
            throw new IllegalStateException(e);
        }
    }

    /**
     * 用户 ID 转为 long。
     *
     * @return 用户 ID
     */
    public long userIdLong() {
        return Long.parseLong(userId);
    }

    /**
     * 资源 ID 转为 long。
     *
     * @return 资源 ID
     */
    public long targetIdLong() {
        return Long.parseLong(targetId);
    }

    /**
     * 期望版本转为 long。
     *
     * @return 期望版本
     */
    public long expectedVersionLong() {
        return Long.parseLong(expectedVersion);
    }
}
