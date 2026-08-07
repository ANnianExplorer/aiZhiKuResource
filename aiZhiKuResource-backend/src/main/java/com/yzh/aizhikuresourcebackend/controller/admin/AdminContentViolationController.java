package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealHandleRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationAppealQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationLogDetailRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationLogQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.ai.ContentViolationRestoreRequest;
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
 * 管理端：Layer 0 内容安全违规日志
 *
 * <p>闭环能力：分页查询（多条件过滤）→ 查看违规明细（风险标签 / IMS requestId）→
 * 误判恢复（restore：资源 isDelete 1→0 + 日志回填 restoredBy/restoredAt）。
 * 消费侧：Block 级已在 Layer 0 自动软删 + 微信推送；review 级待 review-queue 消费端（计划内）。
 *
 * @author yzh
 * @since 2026/8/7
 */
@RestController
@RequestMapping("/admin/contentViolation")
public class AdminContentViolationController {

    @Resource
    private ContentViolationLogService contentViolationLogService;

    @Resource
    private ContentViolationAppealService contentViolationAppealService;

    /**
     * 管理端：违规日志分页列表（多条件过滤，对齐 AdminAiAuditController 分页模式）
     *
     * @param request 筛选条件：targetType / targetId / userId / scanType / riskLevel /
     *                handledAction / restored（未恢复过滤）/ 时间范围；排序白名单 createTime/updateTime
     * @return 分页 VO（riskLabels 已反序列化 + userName 已填充）
     */
    @PostMapping("/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<ContentViolationLogVO>> page(@RequestBody @Valid ContentViolationLogQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(contentViolationLogService.listByPage(request));
    }

    /**
     * 管理端：恢复违规软删资源（误判恢复闭环）
     *
     * <p>校验：记录存在、handledAction=soft_delete、未恢复过（restoredAt 为空）。
     * 操作人取当前登录管理员（UserContext），写入日志 restoredBy。
     *
     * @param request logId：违规日志主键
     * @return true = 恢复成功
     */
    /**
     * 管理端：违规日志详情（按 logId 精确查询——复核申请抽屉打开时按需加载）
     *
     * <p>列表接口不携带违规明细（避免全量填充），详情走此端点单查。
     * ⚠️ 方法名不能叫 detail——与 AdminAiAuditController.detail 重名会让 openapi 生成器
     * 把后出现的函数改成 detail1，导致前端旧引用全部失效（2026-08-07 联调报错实锤）。
     *
     * @param request logId：违规日志主键
     * @return VO（riskLabels 已反序列化 + 资源标题/缩略图已填充）
     */
    @PostMapping("/detail")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<ContentViolationLogVO> getViolationDetail(@RequestBody @Valid ContentViolationLogDetailRequest request) {
        ThrowUtils.throwIf(request == null || request.getLogId() == null,
                ErrorCode.PARAMS_ERROR, "logId 不能为空");
        return ResultUtils.success(contentViolationLogService.getDetail(request.getLogId()));
    }

    @PostMapping("/restore")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> restore(@RequestBody @Valid ContentViolationRestoreRequest request) {
        ThrowUtils.throwIf(request == null || request.getLogId() == null,
                ErrorCode.PARAMS_ERROR, "logId 不能为空");
        contentViolationLogService.restore(request.getLogId(), UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 管理端：复核申请分页（接收用户对 IMS/AI 误判的复核申请）
     *
     * @param request 筛选条件：id / userId / targetType / targetId / status（pending/approved/rejected）/ 时间范围
     * @return 分页 VO（申请人用户名 + 资源标题/缩略图已填充）
     */
    @PostMapping("/appealPage")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<ContentViolationAppealVO>> appealPage(@RequestBody @Valid ContentViolationAppealQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        return ResultUtils.success(contentViolationAppealService.adminPage(request));
    }

    /**
     * 管理端：处理复核申请（approve 同意恢复 / reject 驳回）
     *
     * <p>approve：事务内复用违规日志恢复链路（restore：REJECT→PASS + 回填），
     * 与管理员手动恢复（/restore）同一条链路，不重复实现恢复逻辑。
     * reject：维持违规判定，remark 作为原因回显用户端。
     *
     * @param request appealId + action（approve/reject）+ remark（可选）
     * @return true = 处理成功
     */
    @PostMapping("/appealHandle")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> appealHandle(@RequestBody @Valid ContentViolationAppealHandleRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR, "请求参数不能为空");
        contentViolationAppealService.handle(
                request.getAppealId(), request.getAction(), request.getRemark(), UserContext.getUserId());
        return ResultUtils.success(true);
    }
}
