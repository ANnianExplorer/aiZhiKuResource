package com.yzh.aizhikuresourcebackend.like;

import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 点赞命令载荷的格式契约测试。
 *
 * <p>只测纯函数：哈希稳定性、UUID 规范性、版本/类型边界。
 * 不启动 Spring 上下文，避免依赖 AI/COS 环境变量。
 *
 * @author yzh
 * @since 2026/11/17
 */
class LikeCommandTest {

    private static final String RID = "b7805c07-ed68-4b1f-a2ca-e04652d0009f";

    @Test
    void samePayloadHasSameHash() {
        LikeCommand a = new LikeCommand(1, RID, "10", "picture", "20001", true, "0");
        LikeCommand b = new LikeCommand(1, RID, "10", "picture", "20001", true, "0");
        assertEquals(a.hash(), b.hash());
    }

    @Test
    void differentPayloadHasDifferentHash() {
        LikeCommand a = new LikeCommand(1, RID, "10", "picture", "20001", true, "0");
        LikeCommand b = new LikeCommand(1, RID, "10", "picture", "20001", false, "0");
        assertNotEquals(a.hash(), b.hash());
    }

    @Test
    void rejectsNonCanonicalUuid() {
        // JDK 的 UUID.fromString 接受大写，但唯一键/哈希都按字符串比较，必须拒绝。
        LikeCommand command = new LikeCommand(1, RID.toUpperCase(), "10", "picture", "20001",
                true, "0");
        assertThrows(BusinessException.class, command::validate);
    }

    @Test
    void rejectsLeadingZeroVersion() {
        LikeCommand command = new LikeCommand(1, RID, "10", "picture", "20001", true, "00");
        BusinessException e = assertThrows(BusinessException.class, command::validate);
        assertEquals(ErrorCode.PARAMS_ERROR.getCode(), e.getCode());
    }

    @Test
    void rejectsUnknownTargetType() {
        LikeCommand command = new LikeCommand(1, RID, "10", "template", "20001", true, "0");
        BusinessException e = assertThrows(BusinessException.class, command::validate);
        assertEquals(ErrorCode.PARAMS_ERROR.getCode(), e.getCode());
    }

    @Test
    void rejectsVersionOverflow() {
        // 19 位但超过 Long.MAX_VALUE：正则先放行，parseLong 失败后必须转成参数错误。
        LikeCommand command = new LikeCommand(1, RID, "10", "picture", "20001", true,
                "9223372036854775808");
        BusinessException e = assertThrows(BusinessException.class, command::validate);
        assertEquals(ErrorCode.PARAMS_ERROR.getCode(), e.getCode());
    }
}
