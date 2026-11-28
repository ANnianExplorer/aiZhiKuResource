package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.EmailService;
import com.yzh.aizhikuresourcebackend.service.SmsService;
import com.yzh.aizhikuresourcebackend.service.VerifyCodeService;
import com.yzh.aizhikuresourcebackend.utils.RateLimitUtils;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * 短信 / 邮箱验证码服务实现（原子冷却抢占 + 发信失败释放 + 原子 Lua 校验防并发爆破）
 */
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

    /** 复用线程安全的强随机数生成器，避免每次调用重新初始化熵源 */
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /** 验证码有效期 5 分钟 */
    private static final Duration CODE_EXPIRE = Duration.ofMinutes(5);

    /** 发送间隔 1 分钟（同一手机号/邮箱 1 分钟内只能发送一次） */
    private static final Duration SEND_INTERVAL = Duration.ofMinutes(1);

    private static final String CODE_KEY_PREFIX = "verify:code:";
    private static final String INTERVAL_KEY_PREFIX = "verify:interval:";
    private static final String ERROR_KEY_PREFIX = "verify:error:";

    /** 验证码最大允许连续错误次数（达到上限立即销毁验证码，强制重发） */
    private static final int MAX_ERROR_COUNT = 3;

    /**
     * 仅释放当前请求自己持有的 60s 冷却锁，防止并发或超时场景误删他人刚加的锁
     */
    private static final DefaultRedisScript<Long> RELEASE_IF_OWNER_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('GET', KEYS[1]) == ARGV[1] then return redis.call('DEL', KEYS[1]) else return 0 end",
            Long.class);

    /**
     * 验证码原子校验 / 预取（peek）合并 Lua 脚本：
     * KEYS[1] = codeKey, KEYS[2] = errorKey
     * ARGV[1] = 用户输入的 code, ARGV[2] = 最大错误次数, ARGV[3] = 错误计数 TTL(秒), ARGV[4] = consume("1"=verify销毁, "0"=peek保留)
     *
     * 返回值约定：
     *   0   -> 校验通过（consume="1" 时已原子删除 codeKey 与 errorKey）
     *  -1   -> 验证码不存在或已过期
     *  -2   -> 错误次数已达上限（已原子销毁 codeKey 与 errorKey）
     *  >0   -> 本次输入错误后的剩余可尝试次数（MAX_ERROR_COUNT - newErrorCount）
     */
    private static final DefaultRedisScript<Long> VERIFY_OR_PEEK_SCRIPT = new DefaultRedisScript<>(
            """
            local maxErr = tonumber(ARGV[2])
            local err = tonumber(redis.call('GET', KEYS[2]) or '0')
            if err >= maxErr then
                redis.call('DEL', KEYS[1], KEYS[2])
                return -2
            end
            local cached = redis.call('GET', KEYS[1])
            if not cached then
                return -1
            end
            if cached == ARGV[1] then
                if ARGV[4] == '1' then
                    redis.call('DEL', KEYS[1], KEYS[2])
                end
                return 0
            end
            err = redis.call('INCR', KEYS[2])
            redis.call('EXPIRE', KEYS[2], tonumber(ARGV[3]))
            if err >= maxErr then
                redis.call('DEL', KEYS[1], KEYS[2])
                return -2
            end
            return maxErr - err
            """,
            Long.class);

    /**
     * 发送验证码
     *
     * <p>顺序设计：
     * <ol>
     *   <li>先以 {@code SET NX EX} 原子抢占 60s 冷却锁：并发连点只有一个请求能进入，且冷却期内拦截不白扣小时配额；</li>
     *   <li>再校验并扣减 IP（10次/h）与账号（5次/h）双维度限流；</li>
     *   <li>先调用第三方短信/邮件通道发送，发送成功后再落库新验证码与清理旧错误数（发送失败时用户手中未过期的旧码不被覆盖作废）；</li>
     *   <li>若限流拒绝、熔断拦截或第三方发信异常，释放本次持有的 60s 冷却锁（不退小时额度防恶意重试打爆通道），允许用户排除问题后立即重试。</li>
     * </ol>
     */
    @Override
    public void send(String type, String target, String ip) {
        // 1. 参数与格式校验
        validateTarget(type, target);

        // 2. 原子抢占 60 秒发送冷却锁（替代非原子的 hasKey + set）
        String intervalKey = INTERVAL_KEY_PREFIX + type + ":" + target;
        String lockOwner = UUID.randomUUID().toString();
        Boolean locked = stringRedisTemplate.opsForValue().setIfAbsent(intervalKey, lockOwner, SEND_INTERVAL);
        if (!Boolean.TRUE.equals(locked)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请一分钟后再试");
        }

        try {
            // 3. IP + 账号双维度原子限流：1 小时内 IP 最多 10 次，同账号最多 5 次
            rateLimitUtils.checkDoubleLimit(ip, target, "verify:" + type, 10, 5, 3600);

            // 4. 生成 6 位安全随机数字验证码
            String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));

            // 5. 调用第三方通道发送（受超时与 Resilience4j 熔断保护）
            switch (type) {
                case "phone" -> smsService.send(target, code);
                case "email" -> emailService.send(target, code);
            }

            // 6. 发信成功后才写入新验证码并清除旧错误计数
            String codeKey = CODE_KEY_PREFIX + type + ":" + target;
            stringRedisTemplate.opsForValue().set(codeKey, code, CODE_EXPIRE);
            stringRedisTemplate.delete(ERROR_KEY_PREFIX + type + ":" + target);
        } catch (CallNotPermittedException e) {
            releaseIntervalLock(intervalKey, lockOwner);
            log.warn("验证码发送通道处于熔断保护状态: type={}, target={}", type, target);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "验证码发送服务繁忙，请稍后再试");
        } catch (RuntimeException e) {
            releaseIntervalLock(intervalKey, lockOwner);
            throw e;
        }
    }

    /**
     * 校验并消耗验证码（成功即原子删除）
     */
    @Override
    public void verify(String type, String target, String code) {
        checkCode(type, target, code, true);
    }

    /**
     * 预取校验验证码（验证正确性并正常计错，但成功时不删除验证码，留给 confirmRegister=true 时二次消费）
     */
    @Override
    public void peek(String type, String target, String code) {
        checkCode(type, target, code, false);
    }

    private void checkCode(String type, String target, String code, boolean consume) {
        if (code == null || code.isBlank()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码不能为空");
        }
        String codeKey = CODE_KEY_PREFIX + type + ":" + target;
        String errorKey = ERROR_KEY_PREFIX + type + ":" + target;

        Long outcome = stringRedisTemplate.execute(
                VERIFY_OR_PEEK_SCRIPT,
                List.of(codeKey, errorKey),
                code.trim(),
                String.valueOf(MAX_ERROR_COUNT),
                String.valueOf(CODE_EXPIRE.toSeconds()),
                consume ? "1" : "0");

        if (outcome == null || outcome == -1L) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码不存在或已过期，请重新获取");
        }
        if (outcome == -2L) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "错误次数过多，请重新获取验证码");
        }
        if (outcome > 0L) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误，剩余错误次数：" + outcome);
        }
    }

    private void releaseIntervalLock(String intervalKey, String lockOwner) {
        try {
            stringRedisTemplate.execute(
                    RELEASE_IF_OWNER_SCRIPT,
                    Collections.singletonList(intervalKey),
                    lockOwner);
        } catch (Exception ex) {
            log.warn("释放验证码发送冷却锁异常: key={}", intervalKey, ex);
        }
    }

    /**
     * 参数校验：类型 + 格式
     */
    private void validateTarget(String type, String target) {
        if (target == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "目标账号不能为空");
        }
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
}
