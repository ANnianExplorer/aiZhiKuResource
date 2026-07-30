package com.yzh.aizhikuresourcebackend.config;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.yzh.aizhikuresourcebackend.annotation.DistributedScheduledLock;
import com.yzh.aizhikuresourcebackend.config.wx.WxChatConfig;
import com.yzh.aizhikuresourcebackend.domain.entity.WechatPushLog;
import com.yzh.aizhikuresourcebackend.mapper.WechatPushLogMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateData;
import me.chanjar.weixin.mp.bean.template.WxMpTemplateMessage;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Date;
import java.util.List;
import java.util.Map;

/**
 * 微信推送定时任务
 *
 * @author yzh
 */
@Component
@Slf4j
public class WechatPushScheduledTask {

    @Resource
    private WechatPushLogMapper pushLogMapper;

    @Resource
    private WxMpService wxMpService;

    @Resource
    private WxChatConfig wechatMpConfig;

    /**
     * 每 10 分钟：重试失败的推送（单次最多 50 条）
     */
    @Scheduled(fixedRate = 600_000)
    @DistributedScheduledLock(key = "wechatPush:retry", leaseSeconds = 600)
    public void retryFailedPush() {
        if (wechatMpConfig.isMockEnabled()) {
            return; // Mock 模式没有真实失败记录需要重试
        }

        List<WechatPushLog> retryable = pushLogMapper.selectRetryable(50);
        if (retryable.isEmpty()) return;

        log.info("微信推送重试开始: 待重试 {} 条", retryable.size());
        for (WechatPushLog pushLog : retryable) {
            try {
                retryOne(pushLog);
            } catch (Exception e) {
                log.error("重试推送异常: pushLogId={}", pushLog.getId(), e);
            }
        }
    }

    /** 单条重试 */
    private void retryOne(WechatPushLog pushLog) {
        @SuppressWarnings("unchecked")
        Map<String, String> data = JSONUtil.toBean((String) pushLog.getPushContent(), Map.class);

        try {
            WxMpTemplateMessage msg = WxMpTemplateMessage.builder()
                    .toUser(pushLog.getOpenId())
                    .templateId(pushLog.getTemplateId())
                    .build();
            data.forEach((k, v) -> msg.addData(new WxMpTemplateData(k, v, "#333333")));

            wxMpService.getTemplateMsgService().sendTemplateMsg(msg);

            pushLog.setStatus(1);
            pushLog.setPushTime(new Date());
            pushLogMapper.updateById(pushLog);
            log.info("微信推送重试成功: pushLogId={}", pushLog.getId());

        } catch (WxErrorException e) {
            int retry = pushLog.getRetryCount() + 1;
            pushLog.setRetryCount(retry);
            pushLog.setErrorCode(String.valueOf(e.getError().getErrorCode()));
            pushLog.setErrorMsg(e.getError().getErrorMsg());
            pushLog.setNextRetryTime(nextRetry(retry));
            pushLogMapper.updateById(pushLog);
            log.warn("微信推送重试失败: pushLogId={}, retry={}/{}",
                    pushLog.getId(), retry, pushLog.getMaxRetryCount());
        }
    }

    /**
     * 每天凌晨 3 点：清理 30 天前的成功记录
     */
    @Scheduled(cron = "0 0 3 * * ?")
    @DistributedScheduledLock(key = "wechatPush:clean", leaseSeconds = 600)
    public void cleanOldRecords() {
        int deleted = pushLogMapper.delete(new LambdaQueryWrapper<WechatPushLog>()
                .eq(WechatPushLog::getStatus, 1)
                .lt(WechatPushLog::getCreateTime, LocalDateTime.now().minusDays(30)));
        if (deleted > 0) {
            log.info("清理微信推送旧记录: {} 条", deleted);
        }
    }

    private Date nextRetry(int retryCount) {
        int min = switch (retryCount) {
            case 1 -> 5;
            case 2 -> 15;
            case 3 -> 30;
            default -> 60;
        };
        return Date.from(LocalDateTime.now().plusMinutes(min).atZone(ZoneId.systemDefault()).toInstant());
    }
}