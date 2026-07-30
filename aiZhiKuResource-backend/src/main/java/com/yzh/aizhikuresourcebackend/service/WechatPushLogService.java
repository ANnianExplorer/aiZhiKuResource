package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.CancelPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.PendingApprovalPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.WechatPushLog;

/**
 * 微信模板消息推送服务
 * <p>
 * 所有方法均为异步执行（@Async），调用后立即返回，不阻塞主流程。
 * 推送失败静默降级——记 push_log 表，定时任务兜底重试。
 *
 * @author yzh
 * @description 针对表【wechat_push_log(微信模板消息推送记录)】的数据库操作Service
 * @createDate 2026-07-30 16:24:04
 */
public interface WechatPushLogService extends IService<WechatPushLog> {
    /**
     * 推送审核结果通知（终审通过/拒绝）
     */
    void pushAuditResult(AuditResultPushDTO dto);

    /**
     * 推送待审批提醒（发给审批人）
     */
    void pushPendingApproval(PendingApprovalPushDTO dto);

    /**
     * 推送撤回/取消通知
     */
    void pushCancelNotification(CancelPushDTO dto);
}
