package com.yzh.aizhikuresourcebackend.service.impl;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.SmsService;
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
    public void send(String phone, String code) {
        try {
            // 已经注入短信客户端 Bean，此处不再创建请求对象，直接调用客户端发送短信
            SendSmsRequest sendSmsRequest = new SendSmsRequest()
                    .setPhoneNumbers(phone)
                    .setSignName(signName)
                    .setTemplateCode(templateCode)
                    // 模板参数，阿里云短信模板中定义了一个变量 ${code}，这里将验证码传入
                    // {"code":"123456"} 对应模板中的 ${code} 变量
                    .setTemplateParam("{\"code\":\"" + code + "\"}");
            log.info("发送短信验证码成功，手机号：{}", phone);

            // 发送短信，并获取响应结果（可选，根据需要处理响应结果）
            SendSmsResponse sendSmsResponse = smsClient.sendSms(sendSmsRequest);

            if (!sendSmsResponse.getBody().getCode().equals("OK")) {
                log.error("短信发送失败：phone={}, bizId={}, code={}, message={}",
                        phone, sendSmsResponse.getBody().getBizId(), sendSmsResponse.getBody().getCode(), sendSmsResponse.getBody().getMessage());
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "短信发送失败" + sendSmsResponse.getBody().getMessage());
            }
        } catch (Exception e) {
            log.error("短信发送异常，手机号：{}", phone, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "短信服务暂时不可用，请稍后重试");
        }
    }
}