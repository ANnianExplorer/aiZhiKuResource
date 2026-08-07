package com.yzh.aizhikuresourcebackend.domain.vo.ai;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.enums.ai.ImsLabelEnum;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * Layer 0 内容安全违规日志视图对象（管理端列表/详情用）
 *
 * <p>与实体的差异：
 * <ul>
 *     <li>riskLabels：JSON 字符串（["porn","polity"]）→ 反序列化为数组，前端可直接渲染标签</li>
 *     <li>restored：便捷布尔（restoredAt 非空 = 已恢复），前端据此显示"已恢复"状态与恢复按钮可用性</li>
 *     <li>userName：资源属主用户名（列表批量 IN 查询填充，见 ContentViolationLogServiceImpl.fillUserNames）</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/8/7
 */
@Data
public class ContentViolationLogVO implements Serializable {

    /**
     * 日志主键
     */
    private Long id;

    /**
     * 资源类型：picture / document / video
     */
    private String targetType;

    /**
     * 资源 ID
     */
    private Long targetId;

    /**
     * 资源属主用户 ID
     */
    private Long userId;

    /**
     * 资源所属空间 ID（null = 公共库；管理端资源列跳转切私有空间 tab 用）
     */
    private Long spaceId;

    /**
     * 资源属主用户名（列表批量填充；查询失败时为 null）
     */
    private String userName;

    /**
     * 资源标题（违规内容识别：用户端"我的违规"页展示；列表批量填充，查不到时为 null）
     */
    private String resourceTitle;

    /**
     * 资源缩略图访问 URL（预签名；违规内容识别，查不到时为 null）
     */
    private String resourceThumbnail;

    /**
     * IMS 扫描类型：image / video_cover / video_frame
     */
    private String scanType;

    /**
     * 风险等级：review / block
     */
    private String riskLevel;

    /**
     * 违规标签数组（实体为 JSON 字符串，此处反序列化）：["porn", "polity"]
     */
    private List<String> riskLabels;

    /**
     * IMS 子标签明细（如 WomenSexyLeg）——判定原因细节
     */
    private String subLabel;

    /**
     * IMS 置信度 0~1（如 0.9）——判定原因细节
     */
    private Double score;

    /**
     * IMS 调用 request_id（对账用）
     */
    private String imsRequestId;

    /**
     * 处置动作：soft_delete / quarantine / notify_only
     */
    private String handledAction;

    /**
     * 处置时间
     */
    private Date handledAt;

    /**
     * 恢复操作人 ID（管理员；null = 未恢复）
     */
    private Long restoredBy;

    /**
     * 恢复时间（null = 未恢复）
     */
    private Date restoredAt;

    /**
     * 便捷恢复状态：restoredAt 非空 = 已恢复
     */
    private Boolean restored;

    /**
     * Layer 2 复核状态（review 级专用）：pending / processing / done；null = 非 review 级
     */
    private String recheckStatus;

    /**
     * ⚠️ 2026-08-07 用户端"我的违规"页复核申请状态（null = 从未申请）：
     * pending 复核中 / approved 已同意恢复 / rejected 已驳回（取该资源最新一条申请）
     */
    private String appealStatus;

    /**
     * 最新复核申请的处理备注（驳回原因回显用户端；无申请时为 null）
     */
    private String appealRemark;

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
     *
     * <p>riskLabels 实体类型为 Object（实际存 JSON 字符串），BeanUtils 按属性名拷贝时类型不匹配会跳过，
     * 因此手动反序列化为数组；restored 依据 restoredAt 推导。
     *
     * @param log 违规日志实体
     * @return VO（riskLabels 空时返回空数组而非 null，前端渲染友好）
     */
    public static ContentViolationLogVO objToVo(ContentViolationLog log) {
        if (log == null) {
            return null;
        }
        ContentViolationLogVO vo = new ContentViolationLogVO();
        BeanUtils.copyProperties(log, vo);
        // riskLabels：JSON 字符串 → 数组（容错：空/非法 JSON 返回空数组），并翻译为中文展示
        // ⚠️ 仅展示层翻译——库内仍存 IMS 英文原值（ImsLabelEnum.translateAll，未知标签原样返回）
        if (log.getRiskLabels() == null || StrUtil.isBlank(log.getRiskLabels().toString())) {
            vo.setRiskLabels(new ArrayList<>());
        } else {
            try {
                vo.setRiskLabels(ImsLabelEnum.translateAll(
                        JSONUtil.toList(log.getRiskLabels().toString(), String.class)));
            } catch (Exception e) {
                vo.setRiskLabels(new ArrayList<>());
            }
        }
        vo.setRestored(log.getRestoredAt() != null);
        return vo;
    }

    private static final long serialVersionUID = 1L;
}
