package com.yzh.aizhikuresourcebackend.utils;

import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;

import java.util.UUID;

/**
 * 点赞命令参数校验工具。
 *
 * <p>只做无状态格式校验：UUID 规范性、BIGINT 范围、资源类型白名单。
 * 业务裁决（版本、状态、权限）不在这里，避免工具类依赖数据库。
 *
 * @author yzh
 * @since 2026/11/17
 */
public final class LikeCommandValidator {

    private LikeCommandValidator() {
    }

    /**
     * 校验 requestId 是规范的 UUID 字符串。
     *
     * <p>⚠️ 必须比较 {@code UUID.fromString} 的规范化结果：JDK 会接受
     * 大写、缺省前导零等非规范写法，如果直接放行，同一个 requestId
     * 会因大小写不同绕过唯一键。
     *
     * @param requestId 客户端生成的请求号
     * @throws BusinessException 为空或非规范 UUID 时抛 40000
     */
    public static void validateRequestId(String requestId) {
        ThrowUtils.throwIf(requestId == null, ErrorCode.PARAMS_ERROR, "请求号不能为空");
        try {
            ThrowUtils.throwIf(!UUID.fromString(requestId).toString().equals(requestId),
                    ErrorCode.PARAMS_ERROR, "请求号必须是规范 UUID");
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求号必须是规范 UUID");
        }
    }

    /**
     * 校验字符串是正整数（不含 0）。
     *
     * @param value 字符串形式的 ID 或版本
     * @return 解析后的 long
     * @throws BusinessException 非数字、越界或为 0 时抛 40000
     */
    public static long positive(String value) {
        long number = nonnegative(value);
        ThrowUtils.throwIf(number == 0, ErrorCode.PARAMS_ERROR, "ID 必须是正整数");
        return number;
    }

    /**
     * 校验字符串是非负整数，并解析为 long。
     *
     * <p>用正则限制“无符号、无前导零、最多 19 位”，既拒绝 {@code +1}/{@code 01}
     * 这类会破坏幂等哈希的写法，也把越界值转成明确的参数错误。
     *
     * @param value 字符串形式的数值
     * @return 解析后的 long
     * @throws BusinessException 格式不合法或超出 BIGINT 范围时抛 40000
     */
    public static long nonnegative(String value) {
        ThrowUtils.throwIf(value == null || !value.matches("0|[1-9][0-9]{0,18}"),
                ErrorCode.PARAMS_ERROR, "数值格式错误");
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "数值超出 BIGINT 范围");
        }
    }

    /**
     * 校验资源类型属于 {@link ResourceTypeEnum} 白名单。
     *
     * <p>返回枚举里的规范值，调用方应使用返回值而不是原始入参，
     * 避免大小写/空格差异进入 SQL 表名拼接。
     *
     * @param type 资源类型
     * @return 规范化的资源类型值
     * @throws BusinessException 类型为空或不在白名单时抛 40000
     */
    public static String table(String type) {
        ResourceTypeEnum resourceType = ResourceTypeEnum.getByValue(type);
        ThrowUtils.throwIf(resourceType == null, ErrorCode.PARAMS_ERROR, "不支持的资源类型");
        return resourceType.getValue();
    }
}
