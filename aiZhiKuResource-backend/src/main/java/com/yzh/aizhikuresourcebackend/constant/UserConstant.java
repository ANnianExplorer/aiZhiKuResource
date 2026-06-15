package com.yzh.aizhikuresourcebackend.constant;

/**
 * 用户常量
 */
public interface UserConstant {

    /**
     * 用户登录态键
     */
    String USER_LOGIN_STATE = "user_login";

    //  region 权限

    /**
     * 默认角色
     */
    String DEFAULT_ROLE = "user";

    /**
     * 管理员角色
     */
    String ADMIN_ROLE = "admin";
    
    // endregion

    /**
     * 手机号/邮箱自动注册时的默认密码
     *
     * 说明：此为初始密码，用户首次登录后会通过 needResetPassword=1 标记引导修改。
     * 若有更高安全要求（如生产环境禁止明文常量），可改为从 application.yml 读取并注入环境变量：
     *   @Value("${app.default-password}") private String defaultPassword;
     */
    String DEFAULT_REGISTER_PASSWORD = "aiZhiKu@2026";

    String DEFAULT_USER_AVATAR = "https://ts2.tc.mm.bing.net/th/id/OIP-C.fiLyKek4xXYekA1L88itwQHaEj?rs=1&pid=ImgDetMain&o=7&rm=3";
}