package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationAppealVO;

/**
 * 违规复核申请服务（用户对 IMS/AI 误判申请人工复核）
 *
 * <p>职责划分：
 * <ul>
 *     <li>用户侧：addAppeal（提交申请，校验违规未恢复 + 防重复 pending）/ myPage（我的申请，强制本人）</li>
 *     <li>管理侧：adminPage（分页接收）/ handle（approve 复用违规日志恢复链路 / reject 驳回留痕）</li>
 * </ul>
 *
 * @author yzh
 * @since 2026-08-07
 */
public interface ContentViolationAppealService extends IService<ContentViolationAppeal> {

    /**
     * 提交复核申请
     *
     * <p>校验链：违规日志存在（reject_mark 且未恢复）→ 申请人 = 资源属主 → 同资源无 pending 申请。
     *
     * @param request 申请内容（targetType / targetId / reason）
     * @param userId  当前登录用户（强制，不信任前端）
     */
    void addAppeal(ContentViolationAppealAddRequest request, Long userId);

    /**
     * 用户端：我的复核申请分页（强制只看当前登录用户）
     *
     * @param request 筛选条件（userId 忽略，强制当前用户）
     * @param userId  当前登录用户
     * @return 分页 VO（userName / resourceTitle / resourceThumbnail 已填充）
     */
    Page<ContentViolationAppealVO> myPage(ContentViolationAppealQueryRequest request, Long userId);

    /**
     * 管理端：复核申请分页（多条件过滤：id / userId / targetType / targetId / status / 时间范围）
     *
     * @param request 筛选条件
     * @return 分页 VO
     */
    Page<ContentViolationAppealVO> adminPage(ContentViolationAppealQueryRequest request);

    /**
     * 管理端处理复核申请（事务）
     *
     * <p>approve：复用违规日志恢复链路（restore，含校验回填）；日志缺失时兜底直接恢复资源（条件更新幂等）。
     * reject：仅更新申请状态 + 备注（remark 回显用户端）。
     *
     * @param appealId    申请主键
     * @param action      approve / reject
     * @param remark      处理备注（驳回原因，≤500）
     * @param adminUserId 操作管理员（写入 handledBy）
     */
    void handle(Long appealId, String action, String remark, Long adminUserId);

}
