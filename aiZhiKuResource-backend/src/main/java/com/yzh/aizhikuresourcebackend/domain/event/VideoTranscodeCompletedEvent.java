package com.yzh.aizhikuresourcebackend.domain.event;

import lombok.AllArgsConstructor;
import lombok.Getter;
import java.util.List;

/**
 * 视频转码完成事件：由 FfmpegVideoProcessingStrategy 在 transcodeStatus=COMPLETED 后
 * 通过 TransactionSynchronization.afterCommit 发布，供 AI 审核监听器触发内容安全审核。
 *
 * @author yzh
 * @since 2026/8/5
 */
@Getter
@AllArgsConstructor
public class VideoTranscodeCompletedEvent {

    private final Long videoId;

    private final String coverUrl;         // 封面截帧失败时为 null（非致命，监听器已做 null 过滤）

    private final String hlsUrl;

    private final List<String> keyFrameUrls;  // 关键帧 URL 列表（每 30s 一帧，最多 10 帧）
}