package com.yzh.aizhikuresourcebackend.service.impl;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.SmsService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;


/**
 * 阿里云短信实现
 * 依赖：aliyun-sdk-dysms（见 Maven 依赖章节）
 *
 * @author yzh
 * @since 2026/6/9
 */
@Service
@Slf4j
public class AliyunSmsServiceImpl implements SmsService {

    /**
     * 注入阿里云短信客户端 Bean（由 AliyunSmsConfig 配置类管理）
     */
    @Resource
    private Client smsClient;

    /**
     * 短信签名（在阿里云控制台申请，如"aiZhiKu"）
     */
    @Value("${sms.aliyun.sign-name}")
    private String signName;

    /**
     * 短信模板 CODE（在阿里云控制台申请，如"SMS_123456789"）
     */
    @Value("${sms.aliyun.template-code}")
    private String templateCode;

    /**
     * 发送短信
     *
     * @param phone 手机号
     * @param code  验证码
     */
    @Override
    @CircuitBreaker(name = "sms")
    public void send(String phone, String code) {
        try {
            SendSmsRequest sendSmsRequest = new SendSmsRequest()
                    .setPhoneNumbers(phone)
                    .setSignName(signName)
                    .setTemplateCode(templateCode)
                    .setTemplateParam("{\"code\":\"" + code + "\"}");

            SendSmsResponse sendSmsResponse = smsClient.sendSms(sendSmsRequest);

            if (!"OK".equals(sendSmsResponse.getBody().getCode())) {
                log.error("短信发送失败：phone={}, bizId={}, code={}, message={}",
                        phone, sendSmsResponse.getBody().getBizId(), sendSmsResponse.getBody().getCode(), sendSmsResponse.getBody().getMessage());
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "短信发送失败" + sendSmsResponse.getBody().getMessage());
            }
            log.info("发送短信验证码成功，手机号：{}", phone);
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("短信发送异常，手机号：{}", phone, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "短信服务暂时不可用，请稍后重试");
        }
    }
}