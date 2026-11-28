package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.EmailService;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.Resource;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

/**
 * Spring Mail 邮件实现（SMTP，支持 163/QQ/Gmail）
 * 依赖：spring-boot-starter-mail（见 Maven 依赖章节）
 *
 * @author yzh
 * @since 2026/6/9
 */
@Service
@Slf4j
public class SpringMailEmailServiceImpl implements EmailService {
    /**
     * 注入 JavaMailSender Bean（由 Spring 容器管理）
     */
    @Resource
    private JavaMailSender mailSender;

    /**
     * 发件人地址，与 spring.mail.username 保持一致
     *   - 有 from 配置：使用 spring.mail.from
     *   - 没有 from 配置：使用 spring.mail.username
     */
    @Value("${spring.mail.from:${spring.mail.username}}")
    private String from;

    /**
     * 邮件主题
     */
    private static final String SUBJECT = "【aiZhiKu】邮箱登录验证码";

    /**
     * 发送邮件
     *
     * @param to      收件人
     * @param code    验证码
     */
    @Override
    @CircuitBreaker(name = "email")
    public void send(String to, String code) {
        try {
            // 创建邮件对象
            MimeMessage mimeMessage = mailSender.createMimeMessage();

            // 创建邮件内容
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(from); // 发件人
            helper.setTo(to); // 收件人
            helper.setSubject(SUBJECT);
            // 邮件内容，支持 HTML 格式
            helper.setText(buildHTML(code), true);

            // 发送邮件
            mailSender.send(mimeMessage);
            log.info("发送验证码邮件成功，to={}", to);
        } catch (Exception e) {
            log.error("发送验证码邮件失败，to={}", to, e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "发送验证码邮件失败，请检查相关地址和网络配置");
        }
    }

    /**
     * 构建 HTML 内容
     *
     * @param code 验证码
     * @return HTML 内容
     */
    private String buildHTML(String code) {
        return "<div style='font-family:Arial,sans-serif;max-width:500px;margin:0 auto;padding:20px'>" +
                "<h2 style='color:#4f46e5'>aiZhiKu — 登录验证码</h2>" +
                "<p>您好！您正在进行登录操作，验证码为：</p>" +
                "<div style='font-size:36px;font-weight:bold;color:#4f46e5;letter-spacing:8px;" +
                "background:#f5f5ff;padding:16px;border-radius:8px;text-align:center'>" + code + "</div>" +
                "<p style='color:#888;margin-top:16px'>验证码 <strong>5 分钟</strong>内有效，请勿泄露给他人。</p>" +
                "<p style='color:#aaa;font-size:12px'>如非本人操作，请忽略此邮件。</p>" +
                "</div>";
    }
}
/**
 * ┌─────────┬────────────────────┬──────┬──────────┐
 *   │  邮箱   │    SMTP 服务器     │ 端口 │ 加密方式 │
 *   ├─────────┼────────────────────┼──────┼──────────┤
 *   │ QQ 邮箱 │ smtp.qq.com        │ 587  │ STARTTLS │
 *   ├─────────┼────────────────────┼──────┼──────────┤
 *   │ 163     │ smtp.163.com       │ 465  │ SSL/TLS  │
 *   │ 邮箱    │                    │      │          │
 *   ├─────────┼────────────────────┼──────┼──────────┤
 *   │ Gmail   │ smtp.gmail.com     │ 587  │ STARTTLS │
 *   ├─────────┼────────────────────┼──────┼──────────┤
 *   │ Outlook │ smtp.office365.com │ 587  │ STARTTLS │
 *   └─────────┴────────────────────┴──────┴──────────┘
 */