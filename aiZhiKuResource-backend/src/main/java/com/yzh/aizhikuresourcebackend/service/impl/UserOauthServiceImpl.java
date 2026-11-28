package com.yzh.aizhikuresourcebackend.service.impl;

import com.yzh.aizhikuresourcebackend.service.SpaceService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.enums.LoginOauthType;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserOauthVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.mapper.UserOauthMapper;
import com.yzh.aizhikuresourcebackend.service.UserOauthService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Service实现
 * @createDate 2026-06-01 19:01:33
 */
@Service
@Slf4j
public class UserOauthServiceImpl extends ServiceImpl<UserOauthMapper, UserOauth> implements UserOauthService {

    @Resource
    private UserService userService;

    @Resource
    private SpaceService spaceService;

    // ── 查询 ─────────────────────────────────────────────────────────────
    @Override
    @Transactional(readOnly = true)  // 只读事务：告知 DB 驱动此查询不会做写操作，可走只读副本 / 关闭锁等优化
    public UserOauth findByTypeAndIdentifier(String oauthType, String identifier) {
        ThrowUtils.throwIf(oauthType == null || identifier == null, ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(LoginOauthType.getByValue(oauthType) == null, ErrorCode.PARAMS_ERROR, "登录凭证类型错误");
        return this.getOne(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getOauthType, oauthType)
                .eq(UserOauth::getOpenId, identifier)
        );
    }
    // ── 原子注册（供 PhoneLoginStrategy / EmailLoginStrategy 调用）─────────

    /**
     * 创建用户 + 写入凭证表，两步操作在同一事务内保证原子性。
     * <p>
     * 设计要点：
     * 1. 方法为 public，Spring @Transactional AOP 代理能正确拦截（private 方法不行）
     * 2. 调用方 PhoneLoginStrategy 在 synchronized 块内调用本方法，
     * 由于 registerByCredential 在返回前 Spring 已提交事务，
     * 锁释放时 DB 数据已可见，保证双重检查正确性
     * 3. 极端并发（多 JVM）由 DB 唯一约束 + DuplicateKeyException 兜底
     * propagation = Propagation.REQUIRES_NEW：无论外部事务如何，本方法都开启新事务，确保注册流程的原子性和独立性
     *
     * @param oauthType       登录凭证类型（如：phone、email）
     * @param identifier      第三方平台唯一标识（如：手机号、邮箱等）
     * @return 注册成功的 User 对象
     */
    @Override
    @Transactional(rollbackFor = Exception.class, propagation = Propagation.REQUIRES_NEW)
    public User registerByCredential(String oauthType, String identifier) {
        // 1. 事务内外双重检查（防止 synchronized 外的跨 JVM 并发）
        UserOauth existing = this.findByTypeAndIdentifier(oauthType, identifier);
        if (existing != null) return userService.getById(existing.getUserId());

        // 2. 用户不存在，创建新用户
        User user = new User();
        // 判断类型
        boolean isPhone = LoginOauthType.PHONE.getValue().equals(oauthType);

        boolean isWechatMp = LoginOauthType.WX.getValue().equals(oauthType);

        // account 生成
        if (isWechatMp) {
            user.setUserAccount("wxU-" + identifier.substring(0, Math.min(12, identifier.length())));
        } else {
            user.setUserAccount((isPhone ? "phoneU-" : "emailU-") + identifier);
        }

        user.setUserAvatar(UserConstant.DEFAULT_USER_AVATAR);
        // 用户名 + 特有字段
        if (isWechatMp) {
            user.setUserName("微信用户" + identifier.substring(identifier.length() - 6));
            // 微信用户不需要设置 phone/email
        } else if (isPhone) {
            user.setPhone(identifier);
            user.setUserName("手机用户" + identifier.substring(identifier.length() - 4));
        } else {
            user.setEmail(identifier);
            String prefix = identifier.substring(0, identifier.indexOf("@"));
            user.setUserName(prefix.length() > 10 ? prefix.substring(0, 10) : prefix);// 截取前 10 个字符, 防止用户名过长
        }

        user.setUserRole(UserEnums.USER.getValue());
        // 不设默认弱密码，写入不可登录占位符；由 PasswordLoginStrategy 拦阻账密登录，引导用户在新鲜凭证登录后首次设密
        user.setUserPassword("PASSWORD_UNSET");
        user.setNeedResetPassword(1);
        // 若 save 抛出异常，当前方法上的 @Transactional 会将整个事务回滚，
        // 已写入的数据（包括后续凭证）会一并撤销，不会产生孤儿数据。
        userService.save(user);

        // 3. 写入凭证表（与创建用户在 DB 中是同一事务，可以在任意一步失败同时回滚）
        UserOauth credential = new UserOauth();
        credential.setUserId(user.getId());
        credential.setOauthType(oauthType);
        credential.setOpenId(identifier);
        try {
            this.save(credential);
        } catch (DuplicateKeyException e) {
            // 跨 JVM 极端并发：凭证已被其他节点写入，显式回滚本次新插入的孤儿 user 后返回已存在的用户
            UserOauth dup = findByTypeAndIdentifier(oauthType, identifier);
            if (dup == null) {
                throw new BusinessException(ErrorCode.SYSTEM_ERROR, "注册异常，请稍后重试");
            }
            org.springframework.transaction.interceptor.TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
            return userService.getById(dup.getUserId());
        }
        log.info("自动注册成功: userId={}, type={}, identifier={}", user.getId(), oauthType, identifier);
        // 4. 自动初始化默认私人空间（与账密注册保持一致）
        spaceService.createDefaultPrivateSpace(user);
        return user;
    }

    // ── 绑定（先插入，捕获唯一约束异常，消除先查后写竞态）────────────────

    /**
     * 绑定第三方登录凭证到用户账号
     *
     * @param userId     用户ID
     * @param oauthType  登录类型（如：email、phone、qq等）
     * @param identifier 第三方平台唯一标识
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindCredential(Long userId, String oauthType, String identifier) {
        // 1. 参数校验
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.PARAMS_ERROR, "用户ID无效");
        ThrowUtils.throwIf(LoginOauthType.getByValue(oauthType) == null, ErrorCode.PARAMS_ERROR, "不支持的凭证类型");
        ThrowUtils.throwIf(!StringUtils.hasText(identifier), ErrorCode.PARAMS_ERROR, "凭证值不能为空");

        // 获取凭证 中文 名称（日志使用）
        String typeName = typeToName(oauthType);

        // 2. 插入凭证表，直接插入，不做先查后写，避免 TOCTOU 竞态
        // 什么是TOCTOU 竞态：读-写-读之间的时间窗口，数据可能被其他线程修改，导致第一次读取的数据过时，最终写入了错误的数据。
        UserOauth credential = new UserOauth();
        credential.setUserId(userId);
        credential.setOauthType(oauthType);
        credential.setOpenId(identifier);
        try {
            this.save(credential);
            log.info("凭证绑定成功: userId={}, type={}", userId, oauthType);
        } catch (DuplicateKeyException e) {
            // 唯一约束冲突：先查活跃记录
            UserOauth existing = findByTypeAndIdentifier(oauthType, identifier);
            if (existing != null) {
                if (!existing.getUserId().equals(userId)) {
                    throw new BusinessException(ErrorCode.PARAMS_ERROR,
                            "该" + typeName + "已被其他账号绑定，无法重复绑定");
                }
                log.info("凭证已绑定（幂等）: userId={}, type={}", userId, oauthType);
                return;
            }
            // 极端情况：插入失败且查不到任何记录
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "绑定操作异常，请稍后重试");
        }

    }

    // ── 解绑 ─────────────────────────────────────────────────────────────

    /**
     * 解绑用户的第三方登录凭证
     *
     * @param userId    用户ID
     * @param oauthType 登录类型（如：phone、email等）
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindCredential(Long userId, String oauthType) {
        // 1. 参数校验
        ThrowUtils.throwIf(userId == null || userId <= 0, ErrorCode.PARAMS_ERROR, "用户ID无效");
        ThrowUtils.throwIf(LoginOauthType.getByValue(oauthType) == null, ErrorCode.PARAMS_ERROR, "不支持的凭证类型");

        // 获取凭证 中文 名称（日志使用）
        String typeName = typeToName(oauthType);

        // 2. 删除凭证记录
        long count = count(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getUserId, userId));

        // 仅剩一种凭证，无法解绑
        if (count <= 1) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "至少需要保留一种登录方式，无法解绑");
        }

        boolean removed = this.remove(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getUserId, userId)
                .eq(UserOauth::getOauthType, oauthType));
        ThrowUtils.throwIf(!removed, ErrorCode.SYSTEM_ERROR, "解绑失败，请稍后重试");
        log.info("{} 凭证解绑成功: userId={}, type={}", typeName, userId, oauthType);
    }

    // ── 查询列表 ──────────────────────────────────────────────────────────

    /**
     * 查询用户的所有登录凭证（如：手机号、邮箱、微信等），用于账号设置页展示。
     *
     * @param userId 用户ID
     * @return List<UserOauth> 用户的凭证列表
     */
    @Override
    public List<UserOauthVO> listByUserId(Long userId) {
        List<UserOauth> userOauthList = this.list(new LambdaQueryWrapper<UserOauth>()
                .eq(UserOauth::getUserId, userId)
                .orderByAsc(UserOauth::getCreateTime));

        return userOauthList
                .stream()
                .map(UserOauthVO::userOauthToVO)
                .toList();
    }

    // ── 工具方法 ──────────────────────────────────────────────────────────

    /**
     * oauthType 转用户可读的中文名，用于友好的错误提示
     */
    private String typeToName(String oauthType) {
        return switch (oauthType) {
            case "phone" -> "手机号";
            case "email" -> "邮箱";
            case "wechat_mp" -> "微信";
            default -> oauthType;
        };
    }
}




