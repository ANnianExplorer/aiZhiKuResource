package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.entity.User;

import java.util.Map;

/**
 * 微信业务接口
 *
 * @author yzh
 * @since 2026/6/20
 **/
public interface WechatMpService {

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
    User findOrCreateUser(String openId);

    /**
     * 获取微信access_token
     *
     * @return access_token
     */
    String getAccessToken();
}
