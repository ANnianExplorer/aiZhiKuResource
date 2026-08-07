package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealAddRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationLogQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationAppealVO;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.ContentViolationLogVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.ContentViolationAppealService;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 用户端：Layer 0 内容安全违规记录（"我的违规内容"页）
 *
 * <p>闭环能力：用户查看自己上传资源的违规记录（IMS 判定明细 + 资源标题/缩略图识别内容）。
 * ⚠️ 只能查自己的记录——userId 由 UserContext 强制覆盖，不信任前端参数。
 *
 * @author yzh
 * @since 2026/8/7
 */
@RestController
@RequestMapping("/contentViolation")
public class ContentViolationLogController {

    @Resource
    private ContentViolationLogService contentViolationLogService;

    @Resource
    private ContentViolationAppealService contentViolationAppealService;

    /**
     * 用户端：我的违规内容分页列表（强制只看当前登录用户的记录）
     *
     * <p>筛选条件与管理端一致（targetType / riskLevel / scanType / restored 等），
     * 但 userId 参数被覆盖为当前登录用户——防止越权查看他人违规记录。
     *
     * @param request 筛选条件（userId 忽略，强制当前用户）
     * @return 分页 VO（riskLabels 反序列化 + 资源标题/缩略图填充，用户可直接识别违规内容）
     */
    @PostMapping("/myPage")
    @AuthCheck(mustRole = UserConstant.DEFAULT_ROLE)
    public BaseResponse<Page<ContentViolationLogVO>> myPage(@RequestBody @Valid ContentViolationLogQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        // ⚠️ 强制只看自己的：不信任前端传入的 userId
        request.setUserId(UserContext.getUserId());
        return ResultUtils.success(contentViolationLogService.listByPage(request));
    }

    /**
     * 用户端：提交违规复核申请（IMS/AI 误判 → 申请人工复核）
     *
     * <p>校验链在 Service：违规记录存在（reject_mark 未恢复）→ 申请人 = 资源属主 →
     * 同资源无 pending 申请。userId 强制当前登录用户，不信任前端。
     *
     * @param request targetType / targetId / reason
     * @return true = 申请已提交（等待管理员处理）
     */
    @PostMapping("/appeal")
    @AuthCheck(mustRole = UserConstant.DEFAULT_ROLE)
    public BaseResponse<Boolean> appeal(@RequestBody @Valid ContentViolationAppealAddRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        contentViolationAppealService.addAppeal(request, UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 用户端：我的复核申请分页（强制只看当前登录用户）
     *
     * <p>用户对每笔申请跟踪处理结果（复核中 / 已同意恢复 / 已驳回 + 备注）。
     * 与"我的违规"页（myPage）为互补视角：myPage 看资源，myAppealPage 看申请。
     *
     * @param request 筛选条件（userId 忽略，强制当前用户）
     * @return 分页 VO（userName / resourceTitle / resourceThumbnail 已填充）
     */
    @PostMapping("/myAppealPage")
    @AuthCheck(mustRole = UserConstant.DEFAULT_ROLE)
    public BaseResponse<Page<ContentViolationAppealVO>> myAppealPage(@RequestBody @Valid ContentViolationAppealQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(contentViolationAppealService.myPage(request, UserContext.getUserId()));
    }
}
