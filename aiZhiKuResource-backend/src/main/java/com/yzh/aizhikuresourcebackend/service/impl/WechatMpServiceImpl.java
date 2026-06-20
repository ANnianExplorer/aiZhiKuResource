package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.http.HttpUtil;
import com.yzh.aizhikuresourcebackend.config.wx.WxChatConfig;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.enums.LoginOauthType;
import com.yzh.aizhikuresourcebackend.domain.enums.WechatLoginStatus;
import com.yzh.aizhikuresourcebackend.domain.vo.login.LoginResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.LoginService;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WechatMpService;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import com.yzh.aizhikuresourcebackend.utils.QrcodeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 微信业务实现类
 *
 * @author yzh
 * @since 2026/6/20
 **/
@Service
@Slf4j
public class WechatMpServiceImpl implements WechatMpService {

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private WxChatConfig wechatMpConfig;

    @Resource
    private UserOauthService userOauthService;

    @Resource
    private UserService userService;

    @Resource
    private LoginService loginService;

    private static final Duration QR_EXPIRE = Duration.ofMinutes(1); // 微信登录二维码过期时间（1分钟）
    private static final String LOGIN_KEY_PREFIX = "wechat:login:"; // 微信登录 key 前缀，用于存储微信登录二维码信息
    private static final String ACCESS_TOKEN_CACHED_KEY = "wechat:mp:access_token";

    /**
     * 创建微信登录二维码
     * <p>
     *     生产环境使用 微信 API 创建二维码，并保存到 Redis 中，然后返回二维码信息给前端，前端扫码登录后，通过回调接口获取微信登录信息
     *     测试环境使用 mock 数据，直接返回 mock 数据（模拟sceneId）给前端，前端扫码登录后，通过回调接口获取微信登录信息
     * </p>
     *
     * @return 微信登录二维码信息
     */
    @Override
    public Map<String, String> createLoginQrCode() {
        // 1. mock 得到 sceneId
        String sceneId = UUID.randomUUID().toString().replace("-", "");

        // 2. 判断是否是 MOCK
        if (wechatMpConfig.isMockEnabled()) {
            log.info("微信扫码登录 MOCK 模式，生成 sceneId: {}", sceneId);
            // 3. 将 sceneId 存储到 Redis 中，设置过期时间
            stringRedisTemplate.opsForValue()
                        .set(
                                LOGIN_KEY_PREFIX + sceneId,
                                JsonUtils.toJson(Map.of("status", WechatLoginStatus.WAITING.getValue())),
                                QR_EXPIRE
                        );
            // 4. 使用 ZXing 生成真实二维码（包含 sceneId）
            String qrcodeUrl = QrcodeUtils.generateQrCodeBase64(sceneId, 200, 200);

            return Map.of(
                    "sceneId", sceneId,
                    "qrcodeUrl", qrcodeUrl
            );
        }
        // ----------------------------------------------------------------------------------------------
        // 生产环境：调用微信 API 生成带参二维码
        String accessToken = getAccessToken();

        // 1. 先写入 Redis（状态为 waiting）
        stringRedisTemplate.opsForValue()
                .set(
                        LOGIN_KEY_PREFIX + sceneId,
                        JsonUtils.toJson(Map.of("status", WechatLoginStatus.WAITING.getValue())),
                        QR_EXPIRE
                );

        // 2. 调用微信 API 创建带参二维码
        String createUrl = "https://api.weixin.qq.com/cgi-bin/qrcode/create?access_token=" + accessToken;
        String body = JsonUtils.toJson(Map.of(
                "expire_seconds", 60,
                "action_name", "QR_STR_SCENE",
                "action_info", Map.of("scene", Map.of("scene_str", sceneId))
        ));

        String response = cn.hutool.http.HttpUtil.post(createUrl, body);
        Map<String, Object> result = JsonUtils.parseMap(response);

        if (result.containsKey("errcode") && !Integer.valueOf(0).equals(result.get("errcode"))) {
            log.error("创建带参二维码失败: {}", response);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "创建微信二维码失败");
        }

        String ticket = (String) result.get("ticket");
        String wechatQrcodeUrl = "https://mp.weixin.qq.com/cgi-bin/showqrcode?ticket=" + cn.hutool.core.util.URLUtil.encodeAll(ticket);

        log.info("创建带参二维码成功: sceneId={}, ticket={}", sceneId, ticket);

        // 下载微信二维码图片并叠加 favicon 图标
        String qrcodeUrl;
        try {
            byte[] qrcodeBytes = cn.hutool.http.HttpUtil.downloadBytes(wechatQrcodeUrl);
            qrcodeUrl = QrcodeUtils.addIconToQrcode(qrcodeBytes, 200, 200);
        } catch (Exception e) {
            log.warn("下载或处理微信二维码失败，使用原始URL: {}", e.getMessage());
            qrcodeUrl = wechatQrcodeUrl;
        }

        return Map.of(
                "sceneId", sceneId,
                "qrcodeUrl", qrcodeUrl
        );
    }

    /**
     * 微信扫码登录回调处理
     * 用户扫码关注 / 已关注事件处理
     *
     * @param sceneId 微信扫码登录场景 ID
     * @param openId 微信扫码登录用户 openId
     */
    @Override
    public void onScan(String sceneId, String openId) {
        String key = LOGIN_KEY_PREFIX + sceneId; // 微信登录 key

        // 1. 登录成功，获得 用户信息
        User user = findOrCreateUser(openId);

        // 2. 写入登录操作（只有key存在才写入，避免 TOCTOU 竞态）
        HashMap<String, Object> map = new HashMap<>();
        map.put("status", WechatLoginStatus.DONE.getValue());
        map.put("userId", user.getId());
        Boolean written = stringRedisTemplate.opsForValue().setIfPresent(key, JsonUtils.toJson(map), QR_EXPIRE);
        if (!Boolean.TRUE.equals(written)) {
            log.warn("登录会话已过期，无法写入: sceneId={}", sceneId);
            return;
        }
        log.info("微信扫码成功: sceneId={}, userId={}", sceneId, user.getId());
    }

    /**
     * 检查微信扫码登录状态
     * @param sceneId 扫码登录场景 ID
     * @return 微信扫码登录状态信息
     */
    @Override
    public Map<String, Object> checkLoginStatus(String sceneId) {
        String key = LOGIN_KEY_PREFIX + sceneId;
        String json = stringRedisTemplate.opsForValue().get(key);

        if (json == null) return Map.of("status", WechatLoginStatus.EXPIRED.getValue()); // 登录会话已过期

        // 登录会话存在
        Map<String, Object> map = JsonUtils.parseMap(json);
        String status = (String) map.get("status");// 获取登录状态

        // 是否是 waiting 状态
        if (WechatLoginStatus.WAITING.getValue().equals(status)) {
            return Map.of("status", WechatLoginStatus.WAITING.getValue()); // 等待扫码登录
        }

        // done: 签发 token
        Long userId = Long.valueOf(map.get("userId").toString());
        User user = userService.getById(userId);// 确保用户存在
        LoginResult loginResult = loginService.createSession(user);// 创建登录会话

        // 删除登录会话，避免重复使用
        stringRedisTemplate.delete(key);

        return Map.of(
                "status", WechatLoginStatus.DONE.getValue(),
                "accessToken", loginResult.getAccessToken(),
                "user", loginResult.getUser()
        );
    }

    /**
     * 根据 openId 查询用户信息
     * @param openId 微信 openId
     * @return 用户信息
     */
    // ********************
    //     * 查或创建用户
    //     *
    //     * ⚠️ 注意：当前 UserOauthServiceImpl.registerByCredential 只支持 phone/email 类型，
    //     * 直接传入 "wechat_mp" 会因为 openId 中没有 "@" 导致 indexOf("@") 返回 -1 而崩溃。
    //     * 因此这里不能直接调用 registerByCredential，需要单独处理微信用户的注册逻辑。
    //     * 下文 2.3.5 节提供了 registerByCredential 兼容 wechat_mp 的改造方案。
    // ********************
    @Override
    public User findOrCreateUser(String openId) {
        synchronized (("wechat:" + openId).intern()) {
            // 快速双重检查（避免不必要的事务开销）
            UserOauth existing = userOauthService.findByTypeAndIdentifier(LoginOauthType.WX.getValue(), openId);
            if (existing != null) {
                return userService.getById(existing.getUserId());
            }
            // 不存在，委托给 userOauthService 的public方法，确保事务正确提交
            return userOauthService.registerByCredential(LoginOauthType.WX.getValue(), openId, UserConstant.DEFAULT_REGISTER_PASSWORD);
        }
    }

    /**
     * 获取微信 access_token（带 Redis 缓存）
     *
     * @return 微信 access_token
     */
    @Override
    public String getAccessToken() {
        if (wechatMpConfig.isMockEnabled()) {
            return "mock_access_token";
        }

        // 1. 先查 Redis 缓存

        String cached = stringRedisTemplate.opsForValue().get(ACCESS_TOKEN_CACHED_KEY);
        if (cached != null) return cached;

        // 2. 调用微信 API 获取 access_token
        String url = String.format(
                "https://api.weixin.qq.com/cgi-bin/token?grant_type=client_credential&appid=%s&secret=%s",
                wechatMpConfig.getAppId(),
                wechatMpConfig.getAppSecret()
        );

        // 3. 解析结果
        String response = HttpUtil.get(url);
        Map<String, Object> result = JsonUtils.parseMap(response);

        if (result.containsKey("errcode")) {
            log.error("获取 access_token 失败: {}", response);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "获取微信 access_token 失败");
        }

        // 4. 获取缓存参数
        String accessToken = (String) result.get("access_token");
        Integer expiresIn = (Integer) result.get("expires_in");

        // 5. 缓存到 Redis（提前 5 分钟过期）
        stringRedisTemplate.opsForValue().set(ACCESS_TOKEN_CACHED_KEY, accessToken, Duration.ofSeconds(expiresIn - 300));

        log.info("获取 access_token 成功，有效期 {} 秒", expiresIn);
        return accessToken;
    }
}
