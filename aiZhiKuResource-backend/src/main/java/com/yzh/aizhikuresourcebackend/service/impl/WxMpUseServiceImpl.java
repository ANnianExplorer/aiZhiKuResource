package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.config.wx.WxChatConfig;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.enums.LoginOauthType;
import com.yzh.aizhikuresourcebackend.domain.enums.WechatLoginStatus;
import com.yzh.aizhikuresourcebackend.domain.vo.login.LoginResult;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.LoginService;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.WxMpUseService;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import com.yzh.aizhikuresourcebackend.utils.QrcodeUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import me.chanjar.weixin.common.error.WxErrorException;
import me.chanjar.weixin.mp.api.WxMpService;
import me.chanjar.weixin.mp.bean.result.WxMpQrCodeTicket;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 微信业务实现类
 * 基于 WxJava SDK 实现微信登录和绑定功能
 * <p>
 * 主要修改 getAccessToken() 和 createQrCodeImage() 方法
 * 使用 WxMapService 的 api 方法完成 access_token 获取和二维码生成，替换原有的 HttpUtil 调用微信接口的逻辑。
 * </p>
 *
 * @author yzh
 * @since 2026/6/21
 **/
@Service
@Slf4j
public class WxMpUseServiceImpl implements WxMpUseService {

    private static final Duration QR_EXPIRE = Duration.ofMinutes(1);
    private static final int QR_SIZE = 200;
    // Redis key 前缀
    private static final String LOGIN_KEY_PREFIX = "wechat:login:";
    private static final String BIND_KEY_PREFIX = "wechat:bind:";
    // 绑定场景 sceneId 前缀，用于区分登录和绑定
    private static final String BIND_SCENE_PREFIX = "bind:";
    // 锁池，内存有界（注册量有限，不会无限增长）
    private static final ConcurrentHashMap<String, Object> WX_LOCK_MAP = new ConcurrentHashMap<>();

    // ==================== 常量 ====================
    @Resource
    private WxMpService wxMpService;  // WxJava 核心服务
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

    // ==================== 登录二维码 ====================

    @Override
    public Map<String, String> createLoginQrCode() {
        String sceneId = generateSceneId();
        String redisKey = LOGIN_KEY_PREFIX + sceneId;

        // 写入 Redis（登录会话只有 status）
        writeRedisSession(redisKey, Map.of("status", WechatLoginStatus.WAITING.getValue()));

        // 生成二维码
        String qrcodeUrl = createQrCodeImage(sceneId, "登录");

        return Map.of("sceneId", sceneId, "qrcodeUrl", qrcodeUrl);
    }

    // ==================== 绑定二维码 ====================

    @Override
    public Map<String, String> createBindQrCode(Long userId) {
        String sceneId = BIND_SCENE_PREFIX + generateSceneId();
        String redisKey = BIND_KEY_PREFIX + sceneId;

        // 写入 Redis（绑定会话包含 userId）
        writeRedisSession(redisKey, Map.of(
                "status", WechatLoginStatus.WAITING.getValue(),
                "userId", userId
        ));

        // 生成二维码
        String qrcodeUrl = createQrCodeImage(sceneId, "绑定");

        return Map.of("sceneId", sceneId, "qrcodeUrl", qrcodeUrl);
    }

    // ==================== 扫码回调 ====================

    @Override
    public void onScan(String sceneId, String openId) {
        if (sceneId.startsWith(BIND_SCENE_PREFIX)) {
            onBindScan(sceneId, openId);
        } else {
            onLoginScan(sceneId, openId);
        }
    }

    /**
     * 登录扫码处理
     */
    private void onLoginScan(String sceneId, String openId) {
        UserLoginVO user = findOrCreateUser(openId);
        Boolean written = writeSessionIfPresent(LOGIN_KEY_PREFIX + sceneId, Map.of(
                "status", WechatLoginStatus.DONE.getValue(),
                "userId", user.getId()
        ));
        if (written) {
            log.info("微信登录扫码成功: sceneId={}, userId={}", sceneId, user.getId());
        }
    }

    /**
     * 绑定扫码处理
     */
    private void onBindScan(String sceneId, String openId) {
        String key = BIND_KEY_PREFIX + sceneId;

        // 1. 获取绑定会话
        String json = stringRedisTemplate.opsForValue().get(key);
        if (json == null) {
            log.warn("绑定会话已过期: sceneId={}", sceneId);
            return;
        }
        Map<String, Object> session = JsonUtils.parseMap(json);
        Long userId = Long.valueOf(session.get("userId").toString());

        // 2. 检查该微信是否已被其他用户绑定
        UserOauth existing = userOauthService.findByTypeAndIdentifier(LoginOauthType.WX.getValue(), openId);
        if (existing != null) {
            writeSessionIfPresent(key, Map.of(
                    "status", WechatLoginStatus.DONE.getValue(),
                    "success", false,
                    "errorMsg", "该微信已被绑定"
            ));
            log.warn("微信已被其他用户绑定: openId={}, existingUserId={}", openId, existing.getUserId());
            return;
        }

        // 3. 绑定到当前用户
        userOauthService.bindCredential(userId, LoginOauthType.WX.getValue(), openId);

        // 4. 写入绑定成功状态
        Boolean written = writeSessionIfPresent(key, Map.of(
                "status", WechatLoginStatus.DONE.getValue(),
                "success", true
        ));
        if (written) {
            log.info("微信绑定成功: sceneId={}, userId={}, openId={}", sceneId, userId, openId);
        }
    }

    // ==================== 状态轮询 ====================

    @Override
    public Map<String, Object> checkLoginStatus(String sceneId) {
        return pollStatus(LOGIN_KEY_PREFIX + sceneId, true);
    }

    @Override
    public Map<String, Object> checkBindStatus(String sceneId) {
        return pollStatus(BIND_KEY_PREFIX + sceneId, false);
    }

    /**
     * 通用轮询逻辑
     *
     * @param key     Redis key
     * @param isLogin true=登录模式（done 时签发 token），false=绑定模式（done 时返回 success/error）
     */
    private Map<String, Object> pollStatus(String key, boolean isLogin) {
        String json = stringRedisTemplate.opsForValue().get(key);
        if (json == null) {
            return Map.of("status", WechatLoginStatus.EXPIRED.getValue());
        }

        Map<String, Object> map = JsonUtils.parseMap(json);
        String status = (String) map.get("status");

        // 等待扫码
        if (WechatLoginStatus.WAITING.getValue().equals(status)) {
            return Map.of("status", WechatLoginStatus.WAITING.getValue());
        }

        // done：以 Redis delete 返回值作为一次性原子消费门禁，防止并发轮询重复消费同一二维码签发多组 Token
        if (!Boolean.TRUE.equals(stringRedisTemplate.delete(key))) {
            return Map.of("status", WechatLoginStatus.EXPIRED.getValue());
        }

        if (isLogin) {
            // 登录模式：签发双 Token（refreshToken 由 Controller 剥离写入 HttpOnly Cookie）
            Long userId = Long.valueOf(map.get("userId").toString());
            User user = userService.getById(userId);
            LoginResult loginResult = loginService.createSession(user);
            return Map.of(
                    "status", WechatLoginStatus.DONE.getValue(),
                    "accessToken", loginResult.getAccessToken(),
                    "refreshToken", loginResult.getRefreshToken(),
                    "user", loginResult.getUser()
            );
        } else {
            // 绑定模式：返回成功/失败
            Boolean success = (Boolean) map.get("success");
            if (Boolean.TRUE.equals(success)) {
                return Map.of("status", WechatLoginStatus.DONE.getValue());
            } else {
                String errorMsg = (String) map.getOrDefault("errorMsg", "绑定失败");
                Map<String, Object> result = new HashMap<>();
                result.put("status", WechatLoginStatus.DONE.getValue());
                result.put("success", false);
                result.put("errorMsg", errorMsg);
                return result;
            }
        }
    }

    // ==================== 用户相关 ====================

    @Override
    public UserLoginVO findOrCreateUser(String openId) {
//        synchronized (("wechat:" + openId).intern()) {
//            UserOauth existing = userOauthService.findByTypeAndIdentifier(LoginOauthType.WX.getValue(), openId);
//            if (existing != null) {
//                return userService.getById(existing.getUserId());
//            }
//            return userOauthService.registerByCredential(LoginOauthType.WX.getValue(), openId);
//        }
        Object lock = WX_LOCK_MAP.computeIfAbsent(openId, k -> new Object());
        synchronized (lock) {
            UserOauth existing = userOauthService.findByTypeAndIdentifier(
                    LoginOauthType.WX.getValue(), openId);
            if (existing != null) {
                return userService.getUserLoginVO(
                        userService.getById(existing.getUserId())
                );
            }
            User user = userOauthService.registerByCredential(
                    LoginOauthType.WX.getValue(), openId);
            WX_LOCK_MAP.remove(openId); // 注册完即时清理
            return userService.getUserLoginVO(user);
        }
    }

    // ==================== 改造核心：accessToken 和 二维码 ====================

    /**
     * 获取 accessToken（WxJava 内置缓存 + 自动刷新）
     * 无需手动管理 Redis 缓存
     */
    @Override
    public String getAccessToken() {
        if (wechatMpConfig.isMockEnabled()) {
            return "mock_access_token";
        }
        try {
            // WxJava 内置：自动缓存、自动刷新、线程安全
            // false = 走缓存（不强制刷新），true = 强制刷新
            return wxMpService.getAccessToken(false);
        } catch (WxErrorException e) {
            log.error("获取 access_token 失败: {}", e.getError().getErrorMsg());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "获取微信 access_token 失败");
        }
    }


    /**
     * 生成二维码图片（统一处理 Mock / 生产环境）
     * <p>
     * Mock 模式：ZXing 直接生成
     * 生产模式：调用微信 API → 下载 → 叠加 favicon 图标
     * </p>
     *
     * @param sceneId 场景ID
     * @param bizDesc 业务描述（用于日志）
     * @return 二维码图片的 Base64 Data URL 或微信 CDN URL
     */
    private String createQrCodeImage(String sceneId, String bizDesc) {
        if (wechatMpConfig.isMockEnabled()) {
            log.info("微信{} MOCK 模式，生成 sceneId: {}", bizDesc, sceneId);
            return QrcodeUtils.generateQrCodeBase64(sceneId, QR_SIZE, QR_SIZE);
        }

        try {
            // WxJava 创建临时二维码，返回 ticket 对象
            WxMpQrCodeTicket ticket = wxMpService.getQrcodeService()
                    .qrCodeCreateTmpTicket(sceneId, (int) QR_EXPIRE.getSeconds());

            // 获取二维码图片 URL（ticket 值 + 不需要短链）
            String qrCodeUrl = wxMpService.getQrcodeService()
                    .qrCodePictureUrl(ticket.getTicket());

            log.info("创建微信{}二维码成功: sceneId={}, ticket={}", bizDesc, sceneId, ticket.getTicket());

            // 下载二维码图片并叠加 favicon 图标
            File codePicture = null;
            try {
                codePicture = wxMpService.getQrcodeService().qrCodePicture(ticket);
                return QrcodeUtils.addIconToQrcode(Files.readAllBytes(codePicture.toPath()), QR_SIZE, QR_SIZE);
            } catch (Exception e) {
                log.warn("下载或处理微信{}二维码失败，使用原始URL: {}", bizDesc, e.getMessage());
                return qrCodeUrl;
            } finally {
                if (codePicture != null) {
                    Files.deleteIfExists(codePicture.toPath());
                    Files.deleteIfExists(codePicture.toPath().getParent()); // 删除临时目录
                }
            }
        } catch (WxErrorException e) {
            log.error("创建微信{}二维码失败: {}", bizDesc, e.getError().getErrorMsg());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "创建微信" + bizDesc + "二维码失败");
        } catch (IOException e) {
            log.error("处理微信{}二维码图片失败: {}", bizDesc, e.getMessage());
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "处理微信" + bizDesc + "二维码图片失败");
        }
    }

    // ==================== 私有工具方法 ====================

    /**
     * 生成无横杠的 UUID sceneId
     */
    private String generateSceneId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * 写入 Redis 会话（带过期时间）
     */
    private void writeRedisSession(String key, Map<String, Object> data) {
        stringRedisTemplate.opsForValue().set(key, JsonUtils.toJson(data), QR_EXPIRE);
    }

    /**
     * 仅在 key 存在时写入 Redis（避免 TOCTOU 竞态）
     *
     * @return true=写入成功，false=key 已过期
     */
    private Boolean writeSessionIfPresent(String key, Map<String, Object> data) {
        Boolean written = stringRedisTemplate.opsForValue().setIfPresent(key, JsonUtils.toJson(data), QR_EXPIRE);
        if (!Boolean.TRUE.equals(written)) {
            log.warn("会话已过期，无法写入: key={}", key);
        }
        return written;
    }

}
