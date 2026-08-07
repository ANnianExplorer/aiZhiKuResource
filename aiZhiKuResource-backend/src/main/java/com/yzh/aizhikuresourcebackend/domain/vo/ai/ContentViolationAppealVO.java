package com.yzh.aizhikuresourcebackend.domain.vo.ai;

import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.Date;

/**
 * 违规复核申请视图对象（用户端"我的违规"申请记录 + 管理端复核申请页）
 *
 * <p>与实体的差异：
 * <ul>
 *     <li>userName：申请人用户名（列表批量 IN 查询填充）</li>
 *     <li>resourceTitle / resourceThumbnail：资源信息（复用 ResourceRouter.getResourceInfo 填充）</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationAppealVO implements Serializable {

    /**
     * 申请主键
     */
    private Long id;

    /**
     * 申请人（资源属主）用户 ID
     */
    private Long userId;

    /**
     * 申请人用户名（列表批量填充；查询失败时为 null）
     */
    private String userName;

    /**
     * 资源类型：picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 关联违规日志 ID（content_violation_log.id，精确到判定记录）
     */
    private Long violationLogId;

    /**
     * 资源所属空间 ID（null = 公共库）
     */
    private Long spaceId;

    /**
     * 资源标题（复用 ResourceRouter.getResourceInfo 填充）
     */
    private String resourceTitle;

    /**
     * 资源缩略图访问 URL（复用 ResourceRouter.getResourceInfo 填充）
     */
    private String resourceThumbnail;

    /**
     * 申请理由（用户填写）
     */
    private String reason;

    /**
     * 申请状态：pending 复核中 / approved 已同意恢复 / rejected 已驳回
     */
    private String status;

    /**
     * 处理管理员 ID
     */
    private Long handledBy;

    /**
     * 处理时间
     */
    private Date handledAt;

    /**
     * 处理备注（驳回原因回显用户端）
     */
    private String remark;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    /**
     * 实体 → VO 转换
     */
    public static ContentViolationAppealVO objToVo(ContentViolationAppeal appeal) {
        if (appeal == null) {
            return null;
        }
        ContentViolationAppealVO vo = new ContentViolationAppealVO();
        BeanUtils.copyProperties(appeal, vo);
        return vo;
    }

    private static final long serialVersionUID = 1L;
}
