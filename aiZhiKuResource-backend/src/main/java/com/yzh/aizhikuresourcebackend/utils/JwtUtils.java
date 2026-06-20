package com.yzh.aizhikuresourcebackend.utils;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.service.UserService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * JWT 工具类
 * 设计思路：
 * 1. AccessToken（15 分钟短效，无状态）：
 *    - 负载（Claims）包含 userId、userRole、type=access 等信息，供业务使用
 *    - 不存 Redis，无法撤销，过期后自动失效
 * 2. RefreshToken（7 天长效，jti 存 Redis）：jti全称是 JWT ID 的简称，用于标识 JWT，防止重复使用
 *    - 负载（Claims）包含 userId、type=refresh 等信息，供业务使用
 *    - 存 Redis，支持撤销（jti 存 Redis，支持强制撤销）
 *    - 撤销方式：消费时原子检查 jti 是否存在，存在则删除（防并发重放），不存在则拒绝（可能是重放攻击）
 *    - 强制撤销方式：删除 Redis 中该用户的所有 jti（退出登录 / 账号异常时使用）
 * 工具类是通过 jjwt  实现的，使用 HMAC SHA-256 签名算法，密钥长度至少 256 bit（32 字节），可以在 @PostConstruct 中校验。
 * @author yzh
 * @since 2026/6/1
 **/

@Component
@Slf4j
public class JwtUtils {

    @Value("${jwt.secret}")
    private String secret;

    @Value("${jwt.access-token-expire-minutes}")
    private long accessTokenExpireMinutes;

    @Value("${jwt.refresh-token-expire-days}")
    private long refreshTokenExpireDays;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    /**
     * 注入 UserService 用于 parseAccessToken 中的 tokenVersion 校验
     * 注意：UserService 不得反向依赖 JwtUtils，避免循环注入
     */
    @Resource
    private UserService userService;

    // Redis Hash Key 前缀：refresh:tokens:{userId}
    private static final String REFRESH_HASH_PREFIX = "refresh:tokens:";

    // Lua 脚本对象，预编译提高性能，避免重复编译
    //Spring Bean 默认是单例的: Spring 单例 = 类只实例化一次 = final 字段只初始化一次 = 可以复用。
    private final DefaultRedisScript<Long> consumeJtiScript =
            new DefaultRedisScript<>(CONSUME_JTI_SCRIPT,
                    Long.class);

    /**
     * tokenVersion 本地缓存（Caffeine）
     *
     * 避免每次 API 请求都触发 SELECT user WHERE id=? 查 tokenVersion。
     * 缓存 5 分钟：AT 本身只有 15 分钟，5 分钟延迟在安全性上可接受。
     * ⚠️ 修改 tokenVersion（改密码/强制退出）后必须调用 evictTokenVersionCache() 主动失效，
     *    否则旧缓存在窗口期内仍会放行已废弃的 AT。
     */
    private final Cache<Long, Integer> tokenVersionCache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(5, TimeUnit.MINUTES)
            .build();

    /**
     * Lua 原子脚本（Hash 版本）
     * 检查 field 是否存在，存在则删除返回 1，不存在返回 0
     * 保证并发安全：EXISTS + DEL 是原子操作，防止重放攻击窗口期
     */
    private static final String CONSUME_JTI_SCRIPT =
            "local val = redis.call('HGET', KEYS[1], ARGV[1]) " +
                    "if not val then return 0 end " +
                    "redis.call('HDEL', KEYS[1], ARGV[1]) " +
                    "return 1";

    // HS256 至少需要 256 bit (32 字节) 的密钥
    // 可以在 @PostConstruct 中校验
    @PostConstruct
    public void init() {
        if (secret.getBytes(StandardCharsets.UTF_8).length
                < 32) {
            throw new IllegalArgumentException("jwt.secret 长度不足 32 字节");
        }
    }

    // ======================== Token 生成 ========================
    /**
     * 生成 AccessToken（15 分钟，无状态）
     *
     * 载荷：{ sub: userId, role, type:"access", tokenVersion, deviceId, jti, iat, exp }
     *
     * @param tokenVersion 用户当前令牌版本号（来自 user.tokenVersion），用于修改密码后使旧 Token 失效
     * @param deviceId     设备标识（Phase 6.3 前默认传 "default"）
     */
    public String generateAccessToken(Long userId, String userRole, int tokenVersion, String deviceId) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", userRole)
                .claim("type", "access")
                .claim("tokenVersion", tokenVersion)
                .claim("deviceId", deviceId)
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTokenExpireMinutes * 60 * 1000))
                .signWith(getSignKey())
                .compact();
    }

    /**
     * 生成 RefreshToken（7 天，有状态，jti 写入 Redis Hash）
     *
     * 载荷：{ sub: userId, type:"refresh", tokenVersion, deviceId, jti, iat, exp }
     * Redis：HSET refresh:tokens:{userId} {deviceId}:{jti} loginTimestamp  +  EXPIRE 7d
     *
     * ⚠️ 必须先 HSET 再 EXPIRE，不可用 opsForValue().set() 设置 TTL（类型冲突）
     */
    public String generateRefreshToken(Long userId, int tokenVersion, String deviceId) {
        String jti = UUID.randomUUID().toString();
        long expireSeconds = refreshTokenExpireDays * 24 * 3600;
        Date now = new Date();

        String token = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", "refresh")
                .claim("tokenVersion", tokenVersion)
                .claim("deviceId", deviceId)
                .id(jti)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireSeconds * 1000))
                .signWith(getSignKey())
                .compact();

        String redisKey = buildRefreshHashKey(userId);
        String field = deviceId + ":" + jti;
        stringRedisTemplate.opsForHash().put(redisKey, field, String.valueOf(now.getTime()));
        stringRedisTemplate.expire(redisKey, Duration.ofSeconds(expireSeconds));

        return token;
    }

    // ======================== Token 校验与消费 ========================

    /**
     * 校验 AccessToken：验证签名 + 过期 + tokenVersion
     *
     * tokenVersion 校验：从 DB 查用户当前版本号，若与 JWT 载荷不一致则说明已踢号/改密码
     * 性能建议：为 userService.getById() 加 Caffeine 缓存，避免每次 API 请求查 DB
     */
    public Claims parseAccessToken(String token) {
        Claims claims = parseToken(token);
        if (!"access".equals(claims.get("type"))) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "类型错误");
        }

        // ← tokenVersion 校验（带 Caffeine 缓存，避免每次请求查 DB）
        Long userId = Long.parseLong(claims.getSubject());
        int jwtVersion = claims.get("tokenVersion", Integer.class);
        // 缓存加载器：命中则直接返回，未命中才查 DB
        // ⚠️ DB 字段有 DEFAULT 0，但旧数据可能为 null，需防御处理
        int currentVersion = tokenVersionCache.get(userId, id -> {
            User u = userService.getById(id);
            return (u != null && u.getTokenVersion() != null) ? u.getTokenVersion() : 0;
        });
        if (currentVersion != jwtVersion) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "登录失效，请重新登录");
        }

        return claims;
    }

    /**
     * 原子消费 RefreshToken（Refresh Token Rotation 核心）
     *
     * 流程：解析 JWT → 提取 userId/jti/deviceId → Lua 原子 HGET+HDEL
     *       → 存在(返回1)：正常消费，返回 userId
     *       → 不存在(返回0)：重放攻击，吊销该用户所有 Token
     *
     * @return userId（消费成功后用于生成新 Token）
     */
    public Long consumeRefreshToken(String token) {
        Claims claims;
        try {
            // 1. 解析 JWT，验证签名和过期（不做业务校验）
            claims = parseToken(token);
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "登录失效，请重新登录");
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "登录失效");
        }

        // 2. 验证类型，确保是 RefreshToken
        if (!"refresh".equals(claims.get("type"))) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "类型错误");
        }

        // 3. 提取 userId/jti/deviceId，构建 Redis Hash Key 和 Field
        Long userId = Long.parseLong(claims.getSubject());
        String jti = claims.getId();
        String deviceId = claims.get("deviceId", String.class);
        if (deviceId == null) deviceId = "default"; // 兼容无 deviceId 的旧 Token

        String redisKey = buildRefreshHashKey(userId);
        String field = deviceId + ":" + jti;

        // 4. Lua 原子操作：存在则删除返回 1，不存在返回 0
        Long result = stringRedisTemplate.execute(
//                new DefaultRedisScript<>(CONSUME_JTI_SCRIPT, Long.class), // 脚本路径，返回值类型是 Long
                consumeJtiScript, // 预编译的 Lua 脚本对象
                Collections.singletonList(redisKey),// .singletonList(redisKey) 将 redisKey 包装成 List 传递给 Lua 脚本
                field // field 作为 ARGV[1] 传递给 Lua 脚本
        );

        // 5. 根据结果判断是否重放攻击
        // 当 result = 0 时，说明该 RefreshToken 已被消费，返回 0，表示redis中不存在该 RefreshToken，说明是可能是重放攻击
        if (!Long.valueOf(1L).equals(result)) {
            log.warn("检测到 RefreshToken 重放攻击，吊销用户所有 Token: userId={}", userId);
            // 吊销用户所有 RefreshToken（强制退出所有设备），同时主动清除 tokenVersion 本地缓存，确保安全生效
            revokeAllRefreshTokens(userId);
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "检测到异常登录，已强制退出所有设备，请重新登录");
        }

        // 6. 成功消费，返回 userId 供后续生成新 Token 使用
        return userId;
    }

    /**
     * 吊销用户所有 RefreshToken（退出所有设备 / 密码修改 / 账号封禁）
     * Hash 结构直接删整个 Key，O(1)，取代旧版 SCAN O(N)
     *
     * 同时主动清除 tokenVersion 本地缓存：
     * 强制退出通常伴随 tokenVersion 自增，若不清缓存，
     * 旧缓存仍会在 5 分钟窗口内放行已废弃的 AT。
     */
    public void revokeAllRefreshTokens(Long userId) {
        stringRedisTemplate.delete(buildRefreshHashKey(userId));
        // 主动失效本地缓存，确保下次请求立即从 DB 加载最新 tokenVersion
        evictTokenVersionCache(userId);
        log.info("已吊销用户所有 RefreshToken: userId={}", userId);
    }

    /**
     * 主动失效指定用户的 tokenVersion 缓存
     *
     * 调用时机：
     *   1. 修改密码（tokenVersion + 1）
     *   2. 强制退出所有设备（tokenVersion + 1）
     * 不调用则需等 5 分钟缓存自然过期才能生效，存在安全窗口期。
     */
    public void evictTokenVersionCache(Long userId) {
        tokenVersionCache.invalidate(userId);
        log.debug("tokenVersion 缓存已失效: userId={}", userId);
    }

    /**
     * 吊销指定设备的 RefreshToken（精准踢出单台设备）
     */
    public void revokeDeviceRefreshTokens(Long userId, String deviceId) {
        String redisKey = buildRefreshHashKey(userId);
        Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(redisKey);
        entries.keySet().stream()
                .filter(f -> f.toString().startsWith(deviceId + ":"))
                .forEach(f -> stringRedisTemplate.opsForHash().delete(redisKey, f));
        log.info("已吊销设备 RefreshToken: userId={}, deviceId={}", userId, deviceId);
    }

    /**
     * 查询用户当前在线设备列表（用于"我的设备"管理页）
     */
    public List<String> getUserOnlineDevices(Long userId) {
        Map<Object, Object> entries = stringRedisTemplate.opsForHash().entries(buildRefreshHashKey(userId));
        return entries.keySet().stream()
                .map(f -> f.toString().split(":")[0])
                .distinct()
                .collect(Collectors.toList());
    }

    // ======================== 内部工具 ========================

    /**
     * 解析 JWT（仅验证签名和过期时间，不做业务校验）
     * 使用 JJWT 0.12.x API：parser().verifyWith().build().parseSignedClaims().getPayload()
     */
    public Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(getSignKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 获取签名密钥
     */
    private SecretKey getSignKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 构建 RefreshToken Hash Key
     */
    private String buildRefreshHashKey(Long userId) {
        return REFRESH_HASH_PREFIX + userId;
    }

//    /**
//     * 生成 AccessToken（15 分钟短效，无状态）
//     * @param userId 用户 ID
//     * @param userRole 用户角色（可选，写入 claim 供业务使用）
//     * @return JWT Token 字符串
//     */
//    public String generateAccessToken(Long userId, String userRole) {
//        Date now = new Date();
//        return Jwts.builder()
//                .subject(String.valueOf(userId))
//                .claim("role", userRole)
//                .claim("type", "access")
//                .id(UUID.randomUUID().toString())
//                .issuedAt(now)
//                .expiration(new Date(now.getTime() + accessTokenExpireMinutes * 60 * 1000))
//                .signWith(getSignKey())
//                .compact();
//    }
//
//    /**
//     * 生成 RefreshToken（7 天长效，jti 存 Redis）
//     * @param userId 用户 ID
//     * @return JWT Token 字符串
//     */
//    public String generateRefreshToken(Long userId) {
//        String jti = UUID.randomUUID().toString();
//        long expireSeconds = refreshTokenExpireDays * 24 * 3600;
//        Date now = new Date();
//
//        String token = Jwts.builder()
//                .subject(String.valueOf(userId))
//                .claim("type", "refresh")
//                .id(jti)
//                .issuedAt(now)
//                .expiration(new Date(now.getTime() + expireSeconds * 1000))
//                .signWith(getSignKey())
//                .compact();
//
//        // jti 写入 Redis，支持强制撤销
//        stringRedisTemplate.opsForValue()
//                .set(
//                        buildRefreshKey(userId, jti),
//                        "1",
//                        Duration.ofSeconds(expireSeconds)
//        );
//
//        return token;
//    }
//
//    // ======================== Token 校验与消费 ========================
//
//    /**
//     * 校验 AccessToken（只验证签名和过期，不查 Redis）
//     * @param token AccessToken
//     * @return Claims 负载数据，包含 userId、userRole 等业务信息
//     */
//    public Claims parseAccessToken(String token) {
//        Claims claims = parseToken(token);
//        if (!"access".equals(claims.get("type"))) {
//            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "Token 类型错误");
//        }
//        return claims;
//    }
//
//    /**
//     * 原子消费 RefreshToken（Lua 脚本：check + delete）
//     * 返回 userId（成功）/ 抛异常（jti 不存在，可能是重放攻击）
//     * @param token RefreshToken 字符串
//     * @return userId 登录用户 ID
//     */
//    public Long consumeRefreshToken(String token) {
//        Claims claims;
//        try {
//            claims = parseToken(token);
//        } catch (ExpiredJwtException e) {
//            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "RefreshToken 已过期，请重新登录");
//        } catch (Exception e) {
//            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "RefreshToken 无效");
//        }
//
//        if (!"refresh".equals(claims.get("type"))) {
//            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "Token 类型错误");
//        }
//
//        Long userId = Long.parseLong(claims.getSubject());
//        String jti = claims.getId();
//        String key = buildRefreshKey(userId, jti);
//
//        // Lua 原子操作：存在则删除返回 1，不存在返回 0
//        Long result = stringRedisTemplate.execute(
//                new DefaultRedisScript<>(CONSUME_JTI_SCRIPT, Long.class),
//                Collections.singletonList(key)
//        );
//
//        if (!Long.valueOf(1L).equals(result)) {
//            // jti 已被消费 → 重放攻击 → 吊销该用户所有 RefreshToken
//            log.warn("检测到 RefreshToken 重放攻击，吊销用户所有 Token: userId={}", userId);
//            revokeAllRefreshTokens(userId);
//            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "检测到异常登录，已强制退出所有设备，请重新登录");
//        }
//
//        return userId;
//    }
//
//    /**
//     * 吊销用户所有 RefreshToken（退出登录 / 账号异常时使用）
//     * 使用 SCAN 代替 KEYS，避免阻塞 Redis
//     */
//    public void revokeAllRefreshTokens(Long userId) {
//        ScanOptions options = ScanOptions.scanOptions()
//                .match(REFRESH_KEY_PREFIX + userId + ":*")
//                .count(100)
//                .build();
//        try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
//            while (cursor.hasNext()) {
//                stringRedisTemplate.delete(cursor.next());
//            }
//        } catch (Exception e) {
//            log.error("吊销 RefreshToken 失败: userId={}", userId, e);
//        }
//    }
//
//    // ======================== 内部工具 ========================
//
//    /**
//     * 解析 JWT Token，验证签名和过期，返回 Claims 负载数据
//     * @param token JWT Token
//     * @return Claims 负载数据，包含 userId、userRole、type 等信息
//     */
//    private Claims parseToken(String token) {
//        return Jwts.parser()
//                .verifyWith(getSignKey())
//                .build()
//                .parseSignedClaims(token)
//                .getPayload();
//    }
//
//    /**
//     * 获取 JWT 签名密钥
//     * @return 签名密钥
//     */
//    private SecretKey getSignKey() {
//        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
//    }
//
//    /**
//     * 构建 RefreshToken 的 Redis Key
//     * @param userId 用户 ID
//     * @param jti RefreshToken 的 jti
//     * @return Redis Key
//     */
//    private String buildRefreshKey(Long userId, String jti) {
//        return REFRESH_KEY_PREFIX + userId + ":" + jti;
//    }
}