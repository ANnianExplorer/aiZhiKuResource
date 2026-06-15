package com.yzh.aizhikuresourcebackend.domain.vo.user;

import com.yzh.aizhikuresourcebackend.domain.entity.UserOauth;
import lombok.Data;
import org.springframework.beans.BeanUtils;

import java.io.Serializable;
import java.util.Date;

/**
 * 用户凭证返回类
 *
 * @author yzh
 * @since 2026/6/15
 **/
@Data
public class UserOauthVO implements Serializable {

    /**
     * id
     */
    private Long id;

    /**
     * 用户ID
     */
    private Long userId;

    /**
     * 登录类型: wechat_mp / github 等
     */
    private String oauthType;

    /**
     * 第三方开放ID
     */
    private String openId;

    /**
     * 跨应用联合ID
     */
    private String unionId;

    /**
     * 创建时间
     */
    private Date createTime;

    /**
     * 更新时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;

    /**
     * VO 转换工具：UserOauth -> UserOauthVO
     * @param userOauth UserOauth 实体对象
     * @return UserOauthVO 视图对象
     */
    public static UserOauthVO userOauthToVO(UserOauth userOauth) {
        if (userOauth == null) return null;
        UserOauthVO userOauthVO = new UserOauthVO();
        BeanUtils.copyProperties(userOauth, userOauthVO);
        return userOauthVO;
    }
    /**
     * VO 转换工具：UserOauthVO -> UserOauth
     * @param userOauthVO UserOauthVO 视图对象
     * @return UserOauth 实体对象
     */
    public static UserOauth voToUserOauth(UserOauthVO userOauthVO) {
        if (userOauthVO == null) return null;
        UserOauth userOauth = new UserOauth();
        BeanUtils.copyProperties(userOauthVO, userOauth);
        return userOauth;}
}
