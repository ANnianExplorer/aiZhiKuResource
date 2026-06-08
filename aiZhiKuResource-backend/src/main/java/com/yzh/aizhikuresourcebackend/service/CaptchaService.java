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
import org.springframework.stereotype.Service;

import java.time.Duration;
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
        String cached = stringRedisTemplate.opsForValue().get(CAPTCHA_KEY_PREFIX + captchaKey);
        if (StrUtil.isBlank(cached)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码已过期");
        }
        // 3. 校验完成删除验证码，保证一次性校验
        stringRedisTemplate.delete(CAPTCHA_KEY_PREFIX + captchaKey);
        // 4. 校验验证码
        if (!cached.equalsIgnoreCase(captchaCode.trim())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "验证码错误");
        }
    }
}