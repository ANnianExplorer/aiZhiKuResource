package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserOauthVO;

import java.util.List;

/**
* @author yzh
* @description 针对表【user_oauth(第三方登录关联表（支持一个用户绑定多个平台）)】的数据库操作Service
* @createDate 2026-06-01 19:01:33
*/
public interface UserOauthService extends IService<UserOauth> {

    /**
     * 根据类型和凭证值查找绑定记录（登录时使用）
     * @param oauthType 登录类型（如：github、phone、qq等）
     * @param identifier 第三方平台唯一标识（如：github的id、gitee的id、qq的openid等）
     * @return UserOauth 绑定记录，如果未找到则返回null
     */
    UserOauth findByTypeAndIdentifier(String oauthType, String identifier);

    /**
     * 原子注册：创建用户 + 写入凭证，两步操作在同一事务内保证原子性。
     * 此方法为 public，确保 @Transactional Spring AOP 能正确代理生效。
     * （@Transactional 加在 private 方法上不生效，是常见陷阱）
     */
    User registerByCredential(String oauthType, String identifier, String defaultPassword);

    /**
     * 绑定新凭证到已有用户（设置页使用）
     * @param userId 用户ID
     * @param oauthType 登录类型（如：github、phone、qq等）
     * @param identifier 第三方平台唯一标识（如：github的id、gitee的id、qq的openid等）
     */
    void bindCredential(Long userId, String oauthType, String identifier);

    /**
     * 解绑凭证（至少保留一个凭证时才允许解绑）
     * @param userId 用户ID
     * @param oauthType 登录类型（如：github、phone、qq等）
     */
    void unbindCredential(Long userId, String oauthType);

    /**
     * 查询用户的所有凭证（按创建时间升序）
     * @param userId 用户ID
     * @return List<UserOauth> 用户的所有绑定记录
     */
    List<UserOauthVO> listByUserId(Long userId);


}
