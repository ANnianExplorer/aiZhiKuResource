package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理端按资源查 AI 审核记录列表请求
 * POST /admin/ai-audit/list
 *
 * <p>必填：targetType + targetId（@Valid 生效）。枚举合法性（targetType 值域）由
 * Service 层校验（ResourceTypeEnum），与分页查询 getQueryWrapper 的校验规则一致。
 * 参数命名对齐 WorkflowInstanceQueryRequest（targetType/targetId），对应表列 bizType/bizId。
 *
 * @author yzh
 * @since 2026/8/6
 */
@Data
public class AiAuditRecordListRequest implements Serializable {

    /**
     * 资源类型（picture / document / video）
     */
    @NotBlank(message = "targetType 不能为空")
    private String targetType;

    /**
     * 资源 ID
     */
    @NotNull(message = "targetId 不能为空")
    private Long targetId;

    private static final long serialVersionUID = 1L;
}
