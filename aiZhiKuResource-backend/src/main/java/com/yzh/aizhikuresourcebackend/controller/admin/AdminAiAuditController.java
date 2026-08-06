package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditRecordVO;
import com.yzh.aizhikuresourcebackend.domain.vo.ai.AiAuditStatsVO;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.AiAuditRecordListRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.AiAuditRecordQueryRequest;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.AiAuditRecordService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * 管理端：AI 审核记录
 *
 * @author yzh
 * @since 2026/8/6
 */
@RestController
@RequestMapping("/admin/ai-audit")
public class AdminAiAuditController {

    @Resource
    private AiAuditRecordService aiAuditRecordService;

    /**
     * 管理端：AI 审核记录分页列表（多条件过滤，对齐敏感词分页模式）
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<AiAuditRecordVO>> listByPage(@RequestBody @Valid AiAuditRecordQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(aiAuditRecordService.listByPage(request));
    }

    /**
     * 管理端：按资源查 AI 审核记录列表（DTO 参数，VO 的 riskPoints 已反序列化为数组）
     */
    @PostMapping("/list")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<AiAuditRecordVO>> list(@RequestBody @Valid AiAuditRecordListRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(aiAuditRecordService.listByResource(request.getTargetType(), request.getTargetId()));
    }

    /**
     * 管理端：审核记录详情（含 Agent 明细）
     */
    @GetMapping("/{recordId}")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<AiAuditRecordVO> detail(@PathVariable Long recordId) {
        ThrowUtils.throwIf(recordId == null, ErrorCode.PARAMS_ERROR, "recordId 不能为空");
        return ResultUtils.success(aiAuditRecordService.getDetail(recordId));
    }

    /**
     * 管理端：统计（Task 17 追加）
     */
    @GetMapping("/stats")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<AiAuditStatsVO> stats(@RequestParam(defaultValue = "7") int days) {
        ThrowUtils.throwIf(days < 1 || days > 90, ErrorCode.PARAMS_ERROR, "days 需在 1~90 之间");
        return ResultUtils.success(aiAuditRecordService.getStats(days));
    }
}