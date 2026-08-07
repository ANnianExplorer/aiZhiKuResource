package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理端违规日志详情请求
 * POST /admin/contentViolation/detail
 *
 * <p>按 logId 精确查询单条违规日志详情（抽屉打开时按需加载，不随列表全量填充）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationLogDetailRequest implements Serializable {

    /**
     * 违规日志主键（不能为空）
     */
    @NotNull(message = "logId 不能为空")
    private Long logId;

    private static final long serialVersionUID = 1L;
}
