package com.yzh.aizhikuresourcebackend.service;

import cn.hutool.captcha.CaptchaUtil;
import cn.hutool.captcha.LineCaptcha;
import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.domain.vo.captcha.CaptchaVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collections;
import java.util.UUID;

/**
 * 图形验证码服务
 * 作用是密码登录的时候防止机器人攻击，暴力破解密码
 *
 * @author yzh
 * @since 2026/6/8
 **/
@Service
@Slf4j
public class CaptchaService {

    @Resource
    private StringRedisTemplate stringRedisTemplate; // 存入Redis

    private static final Duration CAPTCHA_EXPIRE = Duration.ofMinutes(3); // 验证码过期时间为3分钟

    private static final String CAPTCHA_KEY_PREFIX = "captcha:"; // Redis Key 前缀

    // Lua 脚本对象，预编译提高性能
    private final DefaultRedisScript<String> consumeScript =
            new DefaultRedisScript<>(CONSUME_SCRIPT, String.class);

    /**
     * Lua 原子脚本：GET + DEL 原子化，防止并发重放
     * 返回验证码值（不存在返回 nil），Java 侧用 String 接收
     */
    private static final String CONSUME_SCRIPT =
            "local val = redis.call('GET', KEYS[1]) " +
                    "if not val then return nil end " +
                    "redis.call('DEL', KEYS[1]) " +
                    "return val";

    /**
     * 生成验证码
     * @return CaptchaVO 包含验证码 key 和验证码图片的 Base64 编码
     * captchaKey → 前端回传用于校验; base64Image → 图片展示
     */
    public CaptchaVO generateCaptcha() {
        // 生成 4 位数字的混合验证码
        LineCaptcha captcha = CaptchaUtil.createLineCaptcha(200, 80, 4, 50);// 创建验证码为4位，干扰线50，宽200，高80
        // 获得验证码的 文本内容
        String code = captcha.getCode();
        String captchaKey = UUID.randomUUID().toString(); // 生成唯一的验证码 key

        // 存入 Redis
        stringRedisTemplate.opsForValue()
                .set(CAPTCHA_KEY_PREFIX + captchaKey, code.toLowerCase(), CAPTCHA_EXPIRE); // 存储验证码，设置过期时间
        // 封装成 CaptchaVO
        CaptchaVO captchaVO = new CaptchaVO();
        captchaVO.setCaptchaKey(captchaKey);
        captchaVO.setBase64Image(captcha.getImageBase64()); // 获取验证码图片的 Base64 编码
        return captchaVO;
    }

    /**
     * 主动丢弃旧图形验证码（用户点击刷新切换新图时调用，及时释放 Redis 内存）
     *
     * @param captchaKey 旧验证码 key
     */
    public void discardCaptcha(String captchaKey) {
        if (StrUtil.isNotBlank(captchaKey) && captchaKey.length() <= 64) {
            stringRedisTemplate.delete(CAPTCHA_KEY_PREFIX + captchaKey);
        }
    }

    /**
     * 校验验证码
     * @param captchaKey 验证码 key
     * @param captchaCode 用户输入的验证码
     *
     * 一次性校验，验证成功后，删除验证码
     */
    public void verifyCaptcha(String captchaKey, String captchaCode) {
        // 1. 校验参数
        if (StrUtil.isBlank(captchaCode) || StrUtil.isBlank(captchaKey)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码不能为空");
        }
        // 2. 取出验证码
        // 增加 Lua 脚本，保证并发安全，防止验证码被重复使用（重放攻击）
        String cached = stringRedisTemplate.execute(
                consumeScript,  // 复用，不用每次 new
                Collections.singletonList(CAPTCHA_KEY_PREFIX + captchaKey)
        );
        //不管用户输入的对不对，都是先删 Redis 里的验证码，再去对比是否正确。
        //为什么这是高级写法？ 如果你写成了“如果验证成功了才去删除”，那黑客就可以通过截获这个验证码，用自动脚本死盯着这一个未过期的验证码疯狂重试破解或者撞库利用。“撕掉重来” 的思路彻底杜绝了验证码被重放的可能。
        //此外，它加上了 equalsIgnoreCase 和 trim() 防御了大小写和用户不小心键入空格带来的糟糕体验。
        // String cached = stringRedisTemplate.opsForValue().get(CAPTCHA_KEY_PREFIX + captchaKey);
        if (StrUtil.isBlank(cached)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码已过期");
        }
        // 3. 校验完成删除验证码，保证一次性校验
        // stringRedisTemplate.delete(CAPTCHA_KEY_PREFIX + captchaKey);
        // 4. 校验验证码
        if (!cached.equalsIgnoreCase(captchaCode.trim())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误");
        }
    }
}