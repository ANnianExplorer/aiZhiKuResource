package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.config.wx.WxChatConfig;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.AuditResultPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.CancelPushDTO;
import com.yzh.aizhikuresourcebackend.domain.dto.notification.PendingApprovalPushDTO;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.entity.WechatPushLog;
import com.yzh.aizhikuresourcebackend.domain.enums.LoginOauthType;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.WechatPushLogMapper;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.WechatPushLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateData;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateMessage;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 微信模板消息推送服务实现
 *
 * <h3>设计原则</h3>
 * <ul>
 *   <li><b>复用 WxMpService</b>：与登录模块（WxMpUseServiceImpl）
 *       共用一个 Bean，access_token 管理完全由 WxJava 内部处理</li>
 *   <li><b>异步 + 静默降级</b>：所有方法 @Async 执行，
 *       失败只记日志 + push_log 表，不抛异常到调用方</li>
 *   <li><b>幂等保护</b>：业务层 alreadyPushed() 快速路径 + DB 层 uk_biz_event 唯一约束兜底</li>
 *   <li><b>Mock 兼容</b>：mockEnabled=true 跳过真实调用，方便本地联调</li>
 * </ul>
 *
 * @author yzh
 * @see WxMpUseServiceImpl 登录模块（同套 WxMpService）
 * @see <a href="https://developers.weixin.qq.com/doc/offiaccount/Message_Management/Template_Message.html">微信官方文档</a>
 * @since 2026/7/30
 */
@Service
@Slf4j
public class WechatPushLogServiceImpl extends ServiceImpl<WechatPushLogMapper, WechatPushLog> implements WechatPushLogService {
    // ════ 重试延迟（指数退避） ════
    private static final int RETRY_FIRST_MIN = 5;
    private static final int RETRY_SECOND_MIN = 15;
    private static final int RETRY_THIRD_MIN = 30;

    // ════ 模板消息颜色 ════
    private static final String COLOR_FIRST = "#173177";
    private static final String COLOR_KEY = "#333333";
    private static final String COLOR_REMARK = "#576B95";

    private static final DateTimeFormatter TIME_FMT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @Resource
    private WxMpService wxMpService;

    @Resource
    private WxChatConfig wechatMpConfig;

    @Resource
    private UserOauthService userOauthService;


    /**
     * 审核结果推送
     *
     * @param dto 审核结果推送数据
     */
    @Override
    @Async("notificationExecutor")
    public void pushAuditResult(AuditResultPushDTO dto) {

        // 1. 构建 业务类型 和 业务ID
        String bizType = dto.isApproved() ? "workflow_approved" : "workflow_rejected";
        String bizId = String.valueOf(dto.getWorkflowInstanceId());

        // 2. 幂等保护，避免重复推送
        if (alreadyPushed(bizType, bizId, dto.getReceiverUserId())) return;

        // 3. 构建模板消息数据
        Map<String, String> data = new LinkedHashMap<>();
        data.put("first", dto.isApproved() ? "审核通过通知\n" : "审核未通过通知\n");
        data.put("keyword1", labelOf(dto.getResourceType()) + "《" + dto.getResourceTitle() + "》");
        data.put("keyword2", "审核" + (dto.isApproved() ? "已通过" : "未通过"));
        data.put("keyword3", LocalDateTime.now().format(TIME_FMT)); // 按照时间格式

        // 4. 如果拒绝原因不为空，则添加拒绝原因
        String reason = dto.getRejectReason();
        if (!dto.isApproved() && reason != null && !reason.isBlank()) {
            data.put("remark", "点击查看详情\n拒绝原因：" + reason);
        } else {
            data.put("remark", dto.isApproved() ? "点击查看资源详情" : "点击查看原因并重新提交");
        }

        String jumpUrl = wechatMpConfig.getPushUrlBase()
                + "/" + dto.getResourceType() + "/" + dto.getResourceId();

        execute(dto.getReceiverUserId(), bizType, bizId, data, jumpUrl);
    }

    /**
     * 待审核推送
     *
     * @param dto 待审核推送数据
     */
    @Async("notificationExecutor")
    public void pushPendingApproval(PendingApprovalPushDTO dto) {
        String bizType = "workflow_pending_approval";
        String bizId = String.valueOf(dto.getWorkflowInstanceId());

        if (alreadyPushed(bizType, bizId, dto.getReceiverUserId())) return;

        Map<String, String> data = new LinkedHashMap<>();
        data.put("first",    "待审批提醒\n");
        data.put("keyword1", dto.getApplicantName() + " 的" + labelOf(dto.getResourceType())
                + "《" + dto.getResourceTitle() + "》");
        data.put("keyword2", "待你审批（" + dto.getStepName() + "）");
        data.put("keyword3", LocalDateTime.now().format(TIME_FMT));
        data.put("remark",   "请尽快前往审批中心处理");

        String jumpUrl = wechatMpConfig.getPushUrlBase()
                + "/space/approval?instanceId=" + dto.getWorkflowInstanceId();

        execute(dto.getReceiverUserId(), bizType, bizId, data, jumpUrl);
    }

    /**
     * 取消推送
     *
     * @param dto 取消推送数据
     */
    @Override
    @Async("notificationExecutor")
    public void pushCancelNotification(CancelPushDTO dto) {
        String bizType = "workflow_cancelled";
        String bizId = String.valueOf(dto.getWorkflowInstanceId());

        if (alreadyPushed(bizType, bizId, dto.getReceiverUserId())) return;

        Map<String, String> data = new LinkedHashMap<>();
        data.put("first",    "申请已撤回\n");
        data.put("keyword1", labelOf(dto.getResourceType()) + "《" + dto.getResourceTitle() + "》");
        data.put("keyword2", "共享申请已撤回");
        data.put("keyword3", LocalDateTime.now().format(TIME_FMT));
        data.put("remark",   "如需重新申请，请在资源详情页操作");

        String jumpUrl = wechatMpConfig.getPushUrlBase()
                + "/" + dto.getResourceType() + "/" + dto.getResourceId();

        execute(dto.getReceiverUserId(), bizType, bizId, data, jumpUrl);
    }
    // ════════════════════════ 核心推送 ════════════════════════

    /**
     * 执行一次推送：写记录 → 查 openId → 调微信 API → 更新状态
     */
    private void execute(Long receiverUserId, String bizType, String bizId,
                         Map<String, String> data, String jumpUrl) {

        // 1. 插入记录 — uk_biz_event 唯一约束兜底并发去重
        WechatPushLog pushLog = new WechatPushLog();
        pushLog.setBizType(bizType);
        pushLog.setBizId(bizId);
        pushLog.setReceiverUserId(receiverUserId);
        pushLog.setTemplateId(wechatMpConfig.getTemplateNotifyId());
        pushLog.setPushContent(JSONUtil.toJsonStr(data));
        pushLog.setStatus(0);
        pushLog.setRetryCount(0);
        pushLog.setMaxRetryCount(3);
        try {
            boolean save = save(pushLog);
            ThrowUtils.throwIf(!save, ErrorCode.SYSTEM_ERROR, "推送记录添加失败");
        } catch (DuplicateKeyException e) {
            log.debug("推送记录已存在（并发去重命中）: bizType={}, bizId={}, userId={}",
                    bizType, bizId, receiverUserId);
            return;
        }

        // 2. 查 openId
        UserOauth oauth = userOauthService.getOne(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getUserId, receiverUserId)
                .eq(UserOauth::getOauthType, LoginOauthType.WX.getValue()));

        if (oauth == null || oauth.getOpenId() == null) {
            markFinal(pushLog, 3, null, "用户未绑定微信公众号", null);
            return;
        }
        pushLog.setOpenId(oauth.getOpenId());

        // 3. Mock 模式
        if (wechatMpConfig.isMockEnabled()) {
            log.info("[MOCK] 微信模板消息: openId={}, bizType={}, title={}",
                    oauth.getOpenId(), bizType,
                    data.getOrDefault("first", "").replace("\n", ""));
            markFinal(pushLog, 1, null, null, new Date());
            return;
        }

        // 4. 构建并发送
        try {
            WxMpTemplateMessage msg = WxMpTemplateMessage.builder()
                    .toUser(oauth.getOpenId())
                    .templateId(wechatMpConfig.getTemplateNotifyId())
                    .url(jumpUrl)
                    .build();

            data.forEach((k, v) -> msg.addData(new WxMpTemplateData(
                    k, v,
                    "remark".equals(k) ? COLOR_REMARK :
                            "first".equals(k)  ? COLOR_FIRST : COLOR_KEY
            )));

            String msgId = wxMpService.getTemplateMsgService().sendTemplateMsg(msg);
            markFinal(pushLog, 1, null, null, new Date());
            log.info("微信推送成功: userId={}, openId={}, msgId={}, bizType={}",
                    receiverUserId, oauth.getOpenId(), msgId, bizType);

        } catch (WxErrorException e) {
            int errcode = e.getError().getErrorCode();
            String errmsg = e.getError().getErrorMsg();
            int retry = pushLog.getRetryCount() + 1;

            pushLog.setStatus(2);
            pushLog.setErrorCode(String.valueOf(errcode));
            pushLog.setErrorMsg(errmsg);
            pushLog.setRetryCount(retry);
            pushLog.setNextRetryTime(nextRetry(retry));
            boolean b = updateById(pushLog);
            log.warn("微信推送失败: userId={}, errcode={}, errmsg={}, retry={}/{}",
                    receiverUserId, errcode, errmsg, retry, pushLog.getMaxRetryCount());
        } catch (Exception e) {
            int retry = pushLog.getRetryCount() + 1;
            pushLog.setStatus(2);
            pushLog.setErrorMsg(e.getMessage());
            pushLog.setRetryCount(retry);
            pushLog.setNextRetryTime(nextRetry(retry));
            boolean b = updateById(pushLog);
            log.error("微信推送异常: userId={}, error={}", receiverUserId, e.getMessage(), e);
        }
    }

    // ════════════════════════ 内部工具 ════════════════════════

    /**
     * 快速路径幂等检查（DB 唯一约束为最终兜底）: 是否存在
     *
     * @param bizType        业务类型
     * @param bizId          业务 ID
     * @param receiverUserId 接收用户 ID
     * @return 是否已存在
     */
    private boolean alreadyPushed(String bizType, String bizId, Long receiverUserId) {
        boolean exists = this.baseMapper.countByBizEvent(bizType, bizId, receiverUserId) > 0;
        if (exists) {
            log.debug("推送已存在，跳过: bizType={}, bizId={}, userId={}",
                    bizType, bizId, receiverUserId);
        }
        return exists;
    }

    /**
     * 获取资源类型标签
     *
     * @param type 资源类型
     * @return 标签
     */
    private String labelOf(String type) {
        ResourceTypeEnum typeEnum = ResourceTypeEnum.getByValue(type);
        if (typeEnum == null) {
            log.warn("未知的资源类型: {}", type);
            return null;
        }
        return switch (typeEnum) {
            case PICTURE -> ResourceTypeEnum.PICTURE.getText();
            case DOCUMENT -> ResourceTypeEnum.DOCUMENT.getText();
            case VIDEO -> ResourceTypeEnum.VIDEO.getText();
        };
    }

    /**
     * 记录最终状态（成功/失败）到 DB
     *
     * @param log      推送日志
     * @param status   推送状态
     * @param errCode  错误码
     * @param errMsg   错误信息
     * @param pushTime 推送时间
     */
    private void markFinal(WechatPushLog log, int status, String errCode,
                           String errMsg, Date pushTime) {
        log.setStatus(status);
        if (errCode != null) log.setErrorCode(errCode);
        if (errMsg != null) log.setErrorMsg(errMsg);
        if (pushTime != null) log.setPushTime(pushTime);
        boolean b = updateById(log);
        ThrowUtils.throwIf(!b, ErrorCode.SYSTEM_ERROR, "更新推送日志失败");
    }

    /**
     * 计算下一次重试时间
     *
     * @param retryCount 重试次数
     * @return 下一次重试时间
     */
    private Date nextRetry(int retryCount) {
        int min = switch (retryCount) {
            case 1 -> RETRY_FIRST_MIN;
            case 2 -> RETRY_SECOND_MIN;
            case 3 -> RETRY_THIRD_MIN;
            default -> 60;
        };
        return Date.from(LocalDateTime.now().plusMinutes(min).atZone(ZoneId.systemDefault()).toInstant());
    }
}




