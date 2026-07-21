package com.yzh.aizhikuresourcebackend.manager.upload.video.model;

import lombok.Builder;
import lombok.Data;

/**
 * 通用视频上传凭证
 *
 * @author yzh
 * @since 2026/7/21
 */
@Data
@Builder
public class VideoUploadCredential {

    /**
     * VOD：HMAC-SHA1 Base64 签名；
     * FFmpeg/CI：null
     */
    private String signature;

    /**
     * FFmpeg/CI：后端上传接口地址 "/api/video/upload/file"；
     * VOD：null
     */
    private String uploadUrl;

    /**
     * 过期时间戳（Unix 秒），三种策略共用
     */
    private Long expireTime;
}