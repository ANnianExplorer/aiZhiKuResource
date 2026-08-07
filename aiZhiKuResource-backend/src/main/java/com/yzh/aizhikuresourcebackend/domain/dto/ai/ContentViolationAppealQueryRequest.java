package com.yzh.aizhikuresourcebackend.domain.dto.ai;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 违规复核申请分页查询请求
 * POST /admin/contentViolation/appealPage（管理端）/ POST /contentViolation/myAppealPage（用户端）
 *
 * <p>用户端 myAppealPage 的 userId 参数被强制覆盖为当前登录用户（防越权查看他人申请）。
 * 状态过滤值域：pending / approved / rejected（对齐 ContentViolationAppealStatusEnum）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ContentViolationAppealQueryRequest extends PageRequest implements Serializable {

    /**
     * 申请主键（精确匹配）
     */
    private Long id;

    /**
     * 申请人用户 ID 过滤（管理端用；用户端强制覆盖为当前用户）
     */
    private Long userId;

    /**
     * 资源类型过滤（null = 全部）：picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID 过滤（null = 全部）
     */
    private Long targetId;

    /**
     * 申请状态过滤（null = 全部）：pending / approved / rejected
     */
    private String status;

    /**
     * 创建时间起点（含）
     */
    private Date startTime;

    /**
     * 创建时间终点（不含）
     */
    private Date endTime;

    private static final long serialVersionUID = 1L;
}
