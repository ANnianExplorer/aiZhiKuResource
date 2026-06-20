package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.EmailService;
import com.yzh.aizhikuresourcebackend.service.SmsService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;

@Service
@Slf4j
public class VerifyCodeServiceImpl implements VerifyCodeService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private SmsService smsService;

    @Resource
    private EmailService emailService;

    @Resource
    private RateLimitUtils rateLimitUtils;

    /**
     * 验证码有效期 5 分钟
     */
    private static final Duration CODE_EXPIRE = Duration.ofMinutes(5);

    /**
     * 发送间隔 1 分钟（同一手机号/邮箱 1 分钟内只能发送一次）
     */
    private static final Duration SEND_INTERVAL = Duration.ofMinutes(1);

    /**
     * 验证码缓存 key 前缀
     */
    private static final String CODE_KEY_PREFIX = "verify:code:";

    /**
     * 发送间隔缓存 key 前缀
     */
    private static final String INTERVAL_KEY_PREFIX = "verify:interval:";

    /**
     * 错误次数缓存 key 前缀
     */
    private static final String ERROR_KEY_PREFIX = "verify:error:";

    /**
     * 验证码最大错误次数（超出则强制重发）
     */
    private static final int MAX_ERROR_COUNT = 3;

    /**
     * 发送验证码
     *
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     * @param ip     客户端 IP（用于 IP 限流）
     */
    @Override
    public void send(String type, String target, String ip) {
        // 1. 参数校验
        validateTarget(type, target);

        // 2. 限流
        // IP + 账号的双维度限流：1小时内 IP 最多 10 次，同账号最多 5 次
        rateLimitUtils.checkDoubleLimit(ip, target, "verify:" + type, 10, 5, 3600);

        // 3. 发送间隔限制，同一手机号/邮箱 1 分钟内只能发送一次
        String intervalKey = INTERVAL_KEY_PREFIX + type + ":" + target;// verify:interval:phone:13800138000
        // 判断 key 是否存在，如果存在说明 1 分钟内已经发送过验证码了，抛出异常提示用户稍后再试
        if (stringRedisTemplate.hasKey(intervalKey)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请一分钟后再试");
        }

        // 4. 生成验证码（6位随机数字）
        // SecureRandom 生成 6 位随机数，可以提升安全性，避免验证码被猜测
        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));

        // 5. 存入redis（新验证码覆盖旧验证码，同时清除错误计数）
        String codeKey = CODE_KEY_PREFIX + type + ":" + target;// verify:code:phone:13800138000

        stringRedisTemplate.opsForValue().set(codeKey, code, CODE_EXPIRE);// 验证码有效期 5 分钟
        stringRedisTemplate.opsForValue().set(intervalKey, "1", SEND_INTERVAL); // 设置发送间隔 key，过期时间为 1 分钟
        stringRedisTemplate.delete(ERROR_KEY_PREFIX + type + ":" + target); // 清除错误计数

        // 6. 发送验证码
        switch (type) {
            case "phone" -> smsService.send(target, code);
            case "email" -> emailService.send(target, code);
        }
    }

    /**
     * 校验验证码（含错误次数限制）
     *
     * 超过 MAX_ERROR_COUNT 次错误，强制删除验证码，要求重新发送
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     * @param code   用户输入的验证码
     */
    @Override
    public void verify(String type, String target, String code) {

        // 1. 定义 key
        String codeKey = CODE_KEY_PREFIX + type + ":" + target; // verify:code:email:xxx
        String errorKey = ERROR_KEY_PREFIX + type + ":" + target; // verify:error:email:xxx

        // 2. 检查错误次数
        String redisErrorCount = stringRedisTemplate.opsForValue().get(errorKey);
        if (redisErrorCount != null && Integer.parseInt(redisErrorCount) >= MAX_ERROR_COUNT) {
            // 超过最大错误次数，删除验证码，要求重新发送
            stringRedisTemplate.delete(codeKey);
            stringRedisTemplate.delete(errorKey);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "错误次数过多，请重新获取验证码");
        }

        // 3. 验证码校验
        // 存活性校验
        String codeCached = stringRedisTemplate.opsForValue().get(codeKey);
        if (codeCached == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码不存在或已过期，请重新获取");
        }

        // 正确性校验
        if (!codeCached.equals(code)) {
            // ⚠️ 用 increment 的返回值直接计算，避免 increment 后再 get() 有 null 风险
            Long newErrorCount = stringRedisTemplate.opsForValue().increment(errorKey);// 错误计数 +1

            // 错误计数的过期时间与验证码一致，避免过期后错误计数仍然存在导致误判
            stringRedisTemplate.expire(errorKey, CODE_EXPIRE);
            // 错误次数的取值优化
            // 避免 null
            long count = newErrorCount == null ? 1L : newErrorCount;
            long remainCount = MAX_ERROR_COUNT - count; // 剩余错误次数
            if (remainCount <= 0) {
                stringRedisTemplate.delete(codeKey); // 超过最大错误次数，删除验证码
                stringRedisTemplate.delete(errorKey); // 删除错误计数
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "错误次数过多，请等待重新获取验证码");
            }
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误，剩余错误次数：" + remainCount);
        }

        // 4. 验证成功，删除验证码和错误计数
        stringRedisTemplate.delete(codeKey);
        stringRedisTemplate.delete(errorKey);
    }

    /**
     * 参数校验 类型 + 格式
     *
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     */
    private void validateTarget(String type, String target) {

        // java 17 switch 表达式，支持字符串类型 是语法糖，可以替换 if else 语句，增强代码可读性和简洁性
        switch (type) {
            case "phone" -> {
                if (!target.matches("^1[3-9]\\d{9}$")) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "手机号格式错误");
                }
            }
            case "email" -> {
                if (!target.matches("^[\\w.-]+@[\\w.-]+\\.[a-zA-Z]{2,}$")) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR, "邮箱格式错误");
                }
            }
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的验证码类型");
        }
    }

    /**
     * 预取验证码 只校验验证码正确性，不消耗（不从 Redis 删除）
     *
     * @param type   phone / email
     * @param target 手机号 / 邮箱
     * @param code   验证码
     */
    @Override
    public void peek(String type, String target, String code) {
        String codeKey  = CODE_KEY_PREFIX + type + ":" + target;
        String errorKey = ERROR_KEY_PREFIX + type + ":" + target;

        // 1. 错误次数检查（防暴力枚举，与 verify 保持一致）
        String errorCount = stringRedisTemplate.opsForValue().get(errorKey);
        if (errorCount != null && Integer.parseInt(errorCount) >= MAX_ERROR_COUNT) {
            stringRedisTemplate.delete(codeKey);
            stringRedisTemplate.delete(errorKey);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "错误次数过多，请重新获取验证码");
        }

        // 2. 验证码存在性检查
        String cached = stringRedisTemplate.opsForValue().get(codeKey);
        if (cached == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码不存在或已过期，请重新获取");
        }

        // 3. 正确性校验（错误时照样计数，防止靠 peek 暴力破解）
        if (!cached.equals(code)) {
            Long newCount = stringRedisTemplate.opsForValue().increment(errorKey);
            stringRedisTemplate.expire(errorKey, CODE_EXPIRE);
            long remain = MAX_ERROR_COUNT - (newCount == null ? 1L : newCount);
            if (remain <= 0) {
                stringRedisTemplate.delete(codeKey);
                stringRedisTemplate.delete(errorKey);
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "错误次数过多，请重新获取验证码");
            }
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误，剩余次数：" + remain);
        }

        // 4. 验证码正确 —— 不删除！留给第二次 verify() 消耗
        // 注意：这里不重置错误计数，避免攻击者通过"先 peek 成功、再暴力 verify"绕过限制
    }
}