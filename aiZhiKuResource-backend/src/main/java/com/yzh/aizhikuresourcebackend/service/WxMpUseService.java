package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.vo.user.UserLoginVO;

import java.util.Map;

/**
 * 微信业务接口
 * 基于 WxJava SDK 实现
 *
 * @author yzh
 * @since 2026/6/21
 **/
public interface WxMpUseService {

    /**
     * 创建微信登录二维码
     *
     * @return 二维码信息
     */
    Map<String, String> createLoginQrCode();

    /**
     * 微信扫码登录回调
     *
     * @param sceneId 场景ID
     * @param openId  用户ID
     */
    void onScan(String sceneId, String openId);

    /**
     * 检查微信登录状态 （轮询）
     *
     * @param sceneId 登录场景ID
     * @return 登录状态信息
     */
    Map<String, Object> checkLoginStatus(String sceneId);

    /**
     * 根据微信openId查询用户信息 或 创建用户
     *
     * @param openId 微信openId
     * @return 用户信息
     */
    UserLoginVO findOrCreateUser(String openId);

    /**
     * 创建绑定微信二维码
     * <p>
     *     与登录二维码的区别：sceneId 带 "bind:" 前缀，回调时走绑定逻辑而非登录逻辑
     * </p>
     *
     * @param userId 当前登录用户ID
     * @return 二维码信息（sceneId + qrcodeUrl）
     */
    Map<String, String> createBindQrCode(Long userId);

    /**
     * 检查绑定微信状态（轮询）
     *
     * @param sceneId 绑定场景ID
     * @return 绑定状态信息
     */
    Map<String, Object> checkBindStatus(String sceneId);

    /**
     * 获取微信access_token
     *
     * @return access_token
     */
    String getAccessToken();
}
