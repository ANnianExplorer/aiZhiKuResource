package com.yzh.aizhikuresourcebackend.domain.dto.workflow;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 管理端工作流列表查询请求
 * POST /admin/workflow/list/page
 *
 * <p>管理员可查询所有状态，支持多状态 IN 查询：
 * <pre>
 *   待审批列表（默认视图） → statusList = ["pending"]
 *   审批历史（全部）       → statusList = null 或空
 *   指定多状态             → statusList = ["approved", "rejected"]
 * </pre>
 *
 * <p>注意：spaceId 字段在空间管理员调用时由后端强制注入，前端不可传入。
 *
 * @author yzh
 * @since 2026/7/27
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkflowInstanceQueryRequest extends PageRequest implements Serializable {

    private Long id;

    /**
     * 资源类型过滤（null = 全部）
     * picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID 过滤（null = 全部）
     */
    private Long targetId;

//    /**
//     * 状态多值过滤（null 或空 = 全部状态）
//     * 支持传多个值做 IN 查询，例：["pending"] / ["approved","rejected"]
//     * 值域：pending / approved / rejected / canceled
//     */
//    private List<String> statusList;
    private String status;

    /**
     * 申请人 ID 过滤（null = 全部）
     * 系统管理员可用此项筛选特定用户的申请
     */
    private Long applicantId;

    /**
     * 工作流定义ID
     */
    private Long definitionId;

    /**
     * 所属空间 ID 过滤（null = 全部）
     * 空间管理员审批时后端自动注入当前用户所管理的空间 ID，前端不可传入
     */
    private Long spaceId;

    /**
     * 空间范围过滤（仅系统管理员场景有意义，空间管理员始终被强制收敛到自己管理的空间，不受此字段影响）
     * <p>
     * 允许值：null/空（不限制） / "public"（仅公共库，spaceId IS NULL） / "space"（仅空间内资源，spaceId IS NOT NULL）
     */
    private String spaceScope;

    private String searchText;

    private Date startTime;

    private Date endTime;

    private static final long serialVersionUID = 1L;
}
