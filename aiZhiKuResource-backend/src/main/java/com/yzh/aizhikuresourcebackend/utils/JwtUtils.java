package com.yzh.aizhikuresourcebackend.utils;

import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.Date;
import java.util.UUID;

/**
 * JWT 工具类
 * 设计思路：
 * 1. AccessToken（15 分钟短效，无状态）：
 *    - 负载（Claims）包含 userId、userRole、type=access 等信息，供业务使用
 *    - 不存 Redis，无法撤销，过期后自动失效
 * 2. RefreshToken（7 天长效，jti 存 Redis）：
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

    @Value("${jwt.access-token-expire-minutes:15}")
    private long accessTokenExpireMinutes;

    @Value("${jwt.refresh-token-expire-days:7}")
    private long refreshTokenExpireDays;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    private static final String REFRESH_KEY_PREFIX = "refresh:token:";

    // Lua 原子脚本：检查 jti 是否存在，存在则删除（防并发重放）
    private static final String CONSUME_JTI_SCRIPT =
            "local val = redis.call('GET', KEYS[1]) " +
                    "if not val then return 0 end " +
                    "redis.call('DEL', KEYS[1]) " +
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
     * 生成 AccessToken（15 分钟短效，无状态）
     * @param userId 用户 ID
     * @param userRole 用户角色（可选，写入 claim 供业务使用）
     * @return JWT Token 字符串
     */
    public String generateAccessToken(Long userId, String userRole) {
        Date now = new Date();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("role", userRole)
                .claim("type", "access")
                .id(UUID.randomUUID().toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + accessTokenExpireMinutes * 60 * 1000))
                .signWith(getSignKey())
                .compact();
    }

    /**
     * 生成 RefreshToken（7 天长效，jti 存 Redis）
     * @param userId 用户 ID
     * @return JWT Token 字符串
     */
    public String generateRefreshToken(Long userId) {
        String jti = UUID.randomUUID().toString();
        long expireSeconds = refreshTokenExpireDays * 24 * 3600;
        Date now = new Date();

        String token = Jwts.builder()
                .subject(String.valueOf(userId))
                .claim("type", "refresh")
                .id(jti)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expireSeconds * 1000))
                .signWith(getSignKey())
                .compact();

        // jti 写入 Redis，支持强制撤销
        stringRedisTemplate.opsForValue()
                .set(
                        buildRefreshKey(userId, jti),
                        "1",
                        Duration.ofSeconds(expireSeconds)
        );

        return token;
    }

    // ======================== Token 校验与消费 ========================

    /**
     * 校验 AccessToken（只验证签名和过期，不查 Redis）
     * @param token AccessToken
     * @return Claims 负载数据，包含 userId、userRole 等业务信息
     */
    public Claims parseAccessToken(String token) {
        Claims claims = parseToken(token);
        if (!"access".equals(claims.get("type"))) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "Token 类型错误");
        }
        return claims;
    }

    /**
     * 原子消费 RefreshToken（Lua 脚本：check + delete）
     * 返回 userId（成功）/ 抛异常（jti 不存在，可能是重放攻击）
     * @param token RefreshToken 字符串
     * @return userId 登录用户 ID
     */
    public Long consumeRefreshToken(String token) {
        Claims claims;
        try {
            claims = parseToken(token);
        } catch (ExpiredJwtException e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "RefreshToken 已过期，请重新登录");
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "RefreshToken 无效");
        }

        if (!"refresh".equals(claims.get("type"))) {
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "Token 类型错误");
        }

        Long userId = Long.parseLong(claims.getSubject());
        String jti = claims.getId();
        String key = buildRefreshKey(userId, jti);

        // Lua 原子操作：存在则删除返回 1，不存在返回 0
        Long result = stringRedisTemplate.execute(
                new DefaultRedisScript<>(CONSUME_JTI_SCRIPT, Long.class),
                Collections.singletonList(key)
        );

        if (!Long.valueOf(1L).equals(result)) {
            // jti 已被消费 → 重放攻击 → 吊销该用户所有 RefreshToken
            log.warn("检测到 RefreshToken 重放攻击，吊销用户所有 Token: userId={}", userId);
            revokeAllRefreshTokens(userId);
            throw new BusinessException(ErrorCode.NOT_LOGIN_ERROR, "检测到异常登录，已强制退出所有设备，请重新登录");
        }

        return userId;
    }

    /**
     * 吊销用户所有 RefreshToken（退出登录 / 账号异常时使用）
     * 使用 SCAN 代替 KEYS，避免阻塞 Redis
     */
    public void revokeAllRefreshTokens(Long userId) {
        ScanOptions options = ScanOptions.scanOptions()
                .match(REFRESH_KEY_PREFIX + userId + ":*")
                .count(100)
                .build();
        try (Cursor<String> cursor = stringRedisTemplate.scan(options)) {
            while (cursor.hasNext()) {
                stringRedisTemplate.delete(cursor.next());
            }
        } catch (Exception e) {
            log.error("吊销 RefreshToken 失败: userId={}", userId, e);
        }
    }

    // ======================== 内部工具 ========================

    /**
     * 解析 JWT Token，验证签名和过期，返回 Claims 负载数据
     * @param token JWT Token
     * @return Claims 负载数据，包含 userId、userRole、type 等信息
     */
    private Claims parseToken(String token) {
        return Jwts.parser()
                .verifyWith(getSignKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /**
     * 获取 JWT 签名密钥
     * @return 签名密钥
     */
    private SecretKey getSignKey() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 构建 RefreshToken 的 Redis Key
     * @param userId 用户 ID
     * @param jti RefreshToken 的 jti
     * @return Redis Key
     */
    private String buildRefreshKey(Long userId, String jti) {
        return REFRESH_KEY_PREFIX + userId + ":" + jti;
    }
}