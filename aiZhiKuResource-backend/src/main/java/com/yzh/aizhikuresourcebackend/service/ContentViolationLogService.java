package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationLogQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationLogVO;

import java.util.List;

/**
 * Layer 0 内容安全违规日志服务
 *
 * <p>职责划分：
 * <ul>
 *     <li>写入侧：scanAsync（IMS 轻扫触发，薄壳 → ContentSafetyScanExecutor 统一门控/熔断）</li>
 *     <li>管理侧：getQueryWrapper / listByPage（分页查询）/ restore（违规误判恢复）</li>
 * </ul>
 *
 * @author yzh
 * @since 2026-08-05
 */
public interface ContentViolationLogService extends IService<ContentViolationLog> {
    /**
     * 异步扫描资源内容安全（Layer 0）
     *
     * @param targetType 资源类型：picture / video
     * @param targetId   资源 ID
     * @param mediaUrls  待扫描的媒体 URL 列表（图片 URL 或视频封面/关键帧 URL）
     * @param scanType   扫描类型：image / video_cover / video_frame
     */
    void scanAsync(String targetType, Long targetId, List<String> mediaUrls, String scanType);

    /**
     * 构建分页查询条件（管理端列表多条件过滤）
     *
     * @param request 查询请求（字段均可选）
     * @return MyBatis-Plus 查询包装器
     */
    LambdaQueryWrapper<ContentViolationLog> getQueryWrapper(ContentViolationLogQueryRequest request);

    /**
     * 管理端分页查询违规日志（新→旧，VO 的 riskLabels 已反序列化为数组 + userName 批量填充）
     *
     * @param request 查询请求
     * @return 分页 VO
     */
    Page<ContentViolationLogVO> listByPage(ContentViolationLogQueryRequest request);

    /**
     * 恢复违规软删资源（误判恢复闭环）：
     * 校验记录可恢复（handledAction=soft_delete 且未恢复过）→ 资源 isDelete 1→0 → 回填日志 restoredBy/restoredAt
     *
     * @param logId       违规日志主键
     * @param adminUserId 操作管理员用户 ID（写入 restoredBy）
     */
    void restore(Long logId, Long adminUserId);

    /**
     * 违规日志详情（按 logId 精确查询——抽屉打开时按需加载，不随列表全量填充）
     *
     * @param logId 违规日志主键
     * @return VO（riskLabels 已反序列化 + 资源标题/缩略图已填充）
     */
    ContentViolationLogVO getDetail(Long logId);

}
