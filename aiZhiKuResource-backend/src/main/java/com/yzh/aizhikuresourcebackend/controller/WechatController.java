package com.yzh.aizhikuresourcebackend.controller;

import com.yzh.aizhikuresourcebackend.utils.CookieUtils;

import jakarta.servlet.http.HttpServletResponse;

import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.wx.WxChatConfig;
import com.yzh.aizhikuresourcebackend.service.WxMpUseService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 微信公众号相关接口
 *
 * @author yzh
 * @since 2026/6/20
 **/
@RestController
@RequestMapping("/wechat")
@Slf4j
public class WechatController {
    @Resource
//    private WechatMpService wechatMpService;
    private WxMpUseService wechatMpService; // WxJava

    @Resource
    private WxChatConfig wechatMpConfig;

    @Value("${wechat.mp.token}")
    private String wechatToken;

    /**
     * 获取扫码登录二维码
     */
    @GetMapping("/qrcode")
    public BaseResponse<Map<String, String>> getLoginQrcode() {
        return ResultUtils.success(wechatMpService.createLoginQrCode());
    }

    @Value("${cookie.secure:false}")
    private boolean cookieSecure;

    /**
     * 轮询扫码登录状态
     * 扫码成功时将 refreshToken 从响应体剥离并写入 HttpOnly Cookie，仅在 Body 返回 accessToken 与用户信息
     */
    @GetMapping("/login-status")
    public BaseResponse<Map<String, Object>> checkLoginStatus(@RequestParam String sceneId, HttpServletResponse response) {
        var result = new HashMap<>(wechatMpService.checkLoginStatus(sceneId));
        String refreshToken = (String) result.remove("refreshToken");
        if (refreshToken != null) {
            CookieUtils.setRefreshTokenCookie(response, refreshToken, 7, cookieSecure);
        }
        return ResultUtils.success(result);
    }

    /**
     * 微信服务器验证（GET 请求）
     *
     * @param signature 签名
     * @param timestamp 时间戳
     * @param nonce     随机数
     * @param echostr   随机字符串
     */
    @GetMapping("/callback")
    public String verify(@RequestParam String signature,
                         @RequestParam String timestamp,
                         @RequestParam String nonce,
                         @RequestParam String echostr) {
        // 验证签名
        String[] arr = {wechatToken, timestamp, nonce};
        Arrays.sort(arr);
        String content = String.join("", arr);
        String hash = DigestUtils.sha1Hex(content);

        if (hash.equals(signature)) {
            return echostr; // 验证成功，返回 echostr 给微信服务器，作用是确认服务器地址的有效性
        }
        return "fail";
    }

    /**
     * 微信事件回调（POST 请求）
     * 接收关注/扫码事件
     */
    @PostMapping(value = "/callback", produces = "application/xml;charset=UTF-8")
    public String handleCallback(@RequestBody String xmlBody) {

        try {
            // 1. 解析 XML，提取 MsgType、Event、FromUserName 等字段
            Map<String, String> event = parseXml(xmlBody);
            String msgType = event.get("MsgType");// MsgType 消息类型，分别是 text（文本）、event（事件）、image（图片）、voice（语音）、video（视频）、location（地理位置）、link（链接）、file（文件）
            String eventType = event.get("Event");// Event 事件类型，subscribe（关注事件）/SCAN（已关注扫码事件）
            String fromUserName = event.get("FromUserName");// 微信用户 openId

            // 2. 处理事件
            // 关注事件 或 已关注扫码事件（SCAN）
            if ("event".equals(msgType) && ("subscribe".equals(eventType) || "SCAN".equals(eventType))) {
                String eventKey = event.getOrDefault("EventKey", "");// EventKey 事件KEY值，qrscene_为前缀，后面为二维码的参数值（场景值），用户扫码关注会带上场景值，已关注扫码则不带
            // 3. 关注带参二维码时，EventKey 的值格式为 qrscene_{sceneId}，扫码事件则直接是 sceneId
                String sceneId = eventKey;
                if (eventKey.startsWith("qrscene_")) {
                    sceneId = eventKey.substring("qrscene_".length());
                }

                // 4. 处理扫码事件，关联登录会话
                wechatMpService.onScan(sceneId, fromUserName);

                // 5. 响应用户（根据场景区分提示）
                String replyMsg = sceneId.startsWith("bind:") ? "绑定成功！" : "欢迎关注！登录成功";
                return buildTextResponse(fromUserName, replyMsg);
            }
            return "success";
        } catch (Exception e) {
            log.error("处理微信事件回调异常", e);
            return "success"; // 微信服务器要求即使处理失败也要返回 success，避免重试
        }

    }

    /**
     * 解析 XML
     * 微信回调的 XML 中，部分字段使用 CDATA 包裹，部分（如 CreateTime）是纯文本：
     *   <CreateTime>1234567890</CreateTime>
     *   <Event><![CDATA[subscribe]]></Event>
     * 因此需要同时匹配 CDATA 和纯文本两种格式。
     */
    private Map<String, String> parseXml(String xml) {
        Map<String, String> result = new HashMap<>();
        // 1. 匹配 CDATA 格式：<Tag><![CDATA[value]]></Tag>
        Pattern cdataPattern = Pattern.compile("<(\\w+)><!\\[CDATA\\[(.*?)\\]\\]></\\1>");
        Matcher cdataMatcher = cdataPattern.matcher(xml);
        while (cdataMatcher.find()) {
            result.put(cdataMatcher.group(1), cdataMatcher.group(2));
        }
        // 2. 兜底匹配纯文本格式：<Tag>value</Tag>（不覆盖已匹配的 CDATA 值）
        Pattern plainPattern = Pattern.compile("<(\\w+)>([^<]+)</\\1>");
        Matcher plainMatcher = plainPattern.matcher(xml);
        while (plainMatcher.find()) {
            result.putIfAbsent(plainMatcher.group(1), plainMatcher.group(2));
        }
        return result;
    }

    /**
     * 构建文本响应
     * @param toUser 接收方账号（微信用户 openId）
     * @param content 回复内容
     * @return XML 响应字符串
     */
    private String buildTextResponse(String toUser, String content) {
        return String.format("""
                <xml>
                <ToUserName><![CDATA[%s]]></ToUserName>
                <FromUserName><![CDATA[%s]]></FromUserName>
                <CreateTime>%d</CreateTime>
                <MsgType><![CDATA[text]]></MsgType>
                <Content><![CDATA[%s]]></Content>
                </xml>
                """, toUser, wechatMpConfig.getRawId(), System.currentTimeMillis() / 1000, content);
    }
}