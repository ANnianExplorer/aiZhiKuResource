package com.yzh.aizhikuresourcebackend.manager.websocket;

import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 团队空间图片协同编辑 WebSocket 一次性票据服务
 * <p>
 * 浏览器原生 WebSocket 无法自定义 Authorization 请求头，因此拆分为两步：
 * 1. 客户端通过受 JWT 保护的 HTTP 接口申请 30s 短命一次性票据，服务端在签发阶段完成团队空间与编辑权限校验；
 * 2. 客户端在 WS 升级握手时仅携带票据，服务端通过 Redis Lua 原子 GET+DEL 消费并还原绑定的 userId 与 pictureId，
 * 避免长期 AccessToken 暴露在 URL 与网关访问日志中，同时杜绝票据重放与客户端篡改房间号。
 *
 * @author yzh
 * @since 2026/12/2
 */
@Service
public class PictureEditTicketService {

    /**
     * Redis 票据键前缀（沿用项目统一 aiZhiKu: 命名空间）
     */
    private static final String KEY_PREFIX = "aiZhiKu:ws:picture-edit:ticket:";

    /**
     * 票据有效期（30 秒，仅用于完成紧随其后的 WebSocket 握手升级）
     */
    private static final Duration TICKET_TTL = Duration.ofSeconds(30);

    /**
     * 密码学安全随机数生成器（生成 32 字节 = 256 bit 高熵票据）
     */
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * 合法票据格式校验（32 字节经无填充 Base64URL 编码后固定为 43 个字符，前置拦截畸形参数避免打 Redis）
     */
    private static final Pattern TICKET_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");

    /**
     * 原子消费票据 Lua 脚本：读取并立即删除，确保每张票据最多只能完成一次 WebSocket 握手
     */
    private static final DefaultRedisScript<String> CONSUME_TICKET = new DefaultRedisScript<>("""
            local value = redis.call('GET', KEYS[1])
            if value then redis.call('DEL', KEYS[1]) end
            return value
            """, String.class);

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private PictureService pictureService;

    @Resource
    private SpaceService spaceService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    @Resource
    private UserService userService;

    /**
     * 为当前登录用户签发指定图片的一次性协同编辑票据
     *
     * @param pictureId 图片 ID
     * @param userId    当前登录用户 ID（来自 JWT 解析后的 UserContext）
     * @return 43 位 Base64URL 一次性票据
     */
    public String issue(Long pictureId, Long userId) {
        // 1. 基础参数与用户状态校验
        ThrowUtils.throwIf(pictureId == null || pictureId <= 0, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.NOT_LOGIN_ERROR);
        User user = userService.getById(userId);
        ThrowUtils.throwIf(user == null || UserEnums.BAN.getValue().equals(user.getUserRole()),
                ErrorCode.NOT_LOGIN_ERROR);

        // 2. 校验图片存在且归属团队空间
        Picture picture = pictureService.getById(pictureId);
        ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");
        Long spaceId = picture.getSpaceId();
        ThrowUtils.throwIf(spaceId == null, ErrorCode.NO_AUTH_ERROR, "只有团队空间图片支持协同编辑");
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        ThrowUtils.throwIf(!Objects.equals(space.getSpaceType(), SpaceTypeEnum.TEAM.getValue()),
                ErrorCode.NO_AUTH_ERROR, "只有团队空间图片支持协同编辑");

        // 3. 校验用户在该团队空间下具备资源编辑权限
        ThrowUtils.throwIf(!spaceUserAuthManager.getPermissionList(space, user)
                .contains(SpaceUserPermissionConstant.RESOURCE_EDIT), ErrorCode.NO_AUTH_ERROR);

        // 4. 生成高熵票据并写入 Redis（绑定 userId:pictureId，SET NX 防极小概率碰撞）
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        try {
            Boolean stored = stringRedisTemplate.opsForValue()
                    .setIfAbsent(KEY_PREFIX + ticket, userId + ":" + pictureId, TICKET_TTL);
            ThrowUtils.throwIf(!Boolean.TRUE.equals(stored), ErrorCode.SERVICE_UNAVAILABLE);
        } catch (DataAccessException e) {
            throw new BusinessException(ErrorCode.SERVICE_UNAVAILABLE, "协同编辑票据服务暂不可用");
        }
        return ticket;
    }

    /**
     * 原子消费协同编辑票据并解析绑定的用户与图片 ID
     *
     * @param ticket 握手请求携带的票据字符串
     * @return 解析成功的票据声明；票据缺失、格式非法、不存在或已消费时返回 null
     */
    public TicketClaims consume(String ticket) {
        if (ticket == null || !TICKET_FORMAT.matcher(ticket).matches()) {
            return null;
        }
        String binding = stringRedisTemplate.execute(CONSUME_TICKET, List.of(KEY_PREFIX + ticket));
        if (binding == null) {
            return null;
        }
        String[] ids = binding.split(":", -1);
        if (ids.length != 2) {
            return null;
        }
        try {
            long userId = Long.parseLong(ids[0]);
            long pictureId = Long.parseLong(ids[1]);
            return userId > 0 && pictureId > 0 ? new TicketClaims(userId, pictureId) : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 票据绑定的身份与房间声明
     *
     * @param userId    签票用户 ID
     * @param pictureId 绑定的图片房间 ID
     */
    public record TicketClaims(long userId, long pictureId) {
    }
}
