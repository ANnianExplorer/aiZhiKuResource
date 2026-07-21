package com.yzh.aizhikuresourcebackend.manager.upload.video;

import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.manager.upload.video.model.VideoUploadCredential;

/**
 * 视频处理策略接口
 *
 * 设计原则：
 *   1. 所有方法签名跨策略统一，不存在"本策略不支持返回null"的语义
 *   2. 调用方（VideoService/Controller）不感知当前策略类型
 *   3. 新增策略 = 新增实现类 + 改一行 yaml，业务代码零改动
 *   4. 策略实现类必须实现 @Service
 * @author yzh
 * @since 2026/7/21
 */
public interface VideoProcessingStrategy {

    /**
     * 生成上传凭证。
     * VOD：返回 HMAC-SHA1 签名字符串（signature 字段有值）
     * FFmpeg/CI：返回服务端上传 URL（uploadUrl 字段有值）
     */
    VideoUploadCredential generateUploadCredential(Long userId);

    /**
     * 触发转码（异步）。
     * VOD：空操作，转码由任务流自动触发
     * FFmpeg：提交到 @Async 线程池，ProcessBuilder 调 ffmpeg
     * CI：调 CI API 提交媒体处理任务
     */
    void triggerTranscode(Video video);

    /**
     * 生成播放 URL/凭证。
     * VOD：返回 PSign 播放凭证（前端 TCPlayer 用）
     * FFmpeg/CI：公开→CDN直链，私有→CDN时间戳鉴权URL
     * 转码未完成返回 null
     */
    String generatePlayUrl(Video video);

    /**
     * 异步删除媒体资源。
     * VOD：调 DeleteMedia API
     * FFmpeg/CI：删 COS 上的原始文件 + HLS 分片目录
     */
    void deleteMediaAsync(Video video);

    /**
     *   ┌──────────────────────────┬─────────────────────────────────┬──────────────────────────┬─────────────────────────────────┐
     *   │           方法            │           FFmpeg 策略           │     VOD 策略（预留）      │         CI 策略（预留）          │
     *   ├──────────────────────────┼─────────────────────────────────┼──────────────────────────┼─────────────────────────────────┤
     *   │ generateUploadCredential │ uploadUrl = "/api/video/upload" │ signature = HMAC-SHA1    │ uploadUrl = "/api/video/upload" │
     *   ├──────────────────────────┼─────────────────────────────────┼──────────────────────────┼─────────────────────────────────┤
     *   │ triggerTranscode         │ @Async ProcessBuilder ffmpeg    │ 空操作（任务流自动触发）   │ 提交 CI 媒体处理任务              │
     *   ├──────────────────────────┼─────────────────────────────────┼──────────────────────────┼─────────────────────────────────┤
     *   │ generatePlayUrl          │ 公开→CDN / 私有→时间戳鉴权        │ PSign 播放凭证            │ 同 FFmpeg                       │
     *   ├──────────────────────────┼─────────────────────────────────┼──────────────────────────┼─────────────────────────────────┤
     *   │ deleteMediaAsync         │ 删 COS 原始文件 + HLS 目录       │ DeleteMedia API          │ 同 FFmpeg                       │
     *   └──────────────────────────┴─────────────────────────────────┴──────────────────────────┴─────────────────────────────────┘
     */
}