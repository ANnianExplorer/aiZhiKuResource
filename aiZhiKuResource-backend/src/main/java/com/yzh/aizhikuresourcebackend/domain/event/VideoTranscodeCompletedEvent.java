package com.yzh.aizhikuresourcebackend.domain.event;

import lombok.AllArgsConstructor;
import lombok.Getter;
import java.util.List;

/**
 * 视频转码完成事件。在写入完成状态的事务中发布，审核监听器在事务提交后消费。
 *
 * @author yzh
 * @since 2026/8/5
 */
@Getter
@AllArgsConstructor
public class VideoTranscodeCompletedEvent {

    private final Long videoId;

    private final String coverUrl;         // 首张采样帧

    private final String hlsUrl;

    private final List<String> keyFrameUrls;  // 按时间排列的去重采样帧 COS Key，含封面
}
