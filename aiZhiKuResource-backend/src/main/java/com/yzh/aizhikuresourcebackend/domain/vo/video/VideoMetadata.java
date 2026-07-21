package com.yzh.aizhikuresourcebackend.domain.vo.video;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

/**
 * 视频文件元数据提取结果，对齐 DocumentMetadata 的设计模式。
 *
 * P0 实现：fileMd5 通过 DigestUtils.md5Hex(InputStream) 计算，duration/width/height/bitrate 暂为 null。
 * P1 实现：通过 FFprobe（FFmpeg 策略）或 MediaInfoRequest（CI 策略）提取完整元数据。
 *
 * @author yzh
 * @see com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentMetadata
 * @since 2026/7/21
 */
@Data
@Builder
public class VideoMetadata implements Serializable {

    /** 时长（秒），无法提取时为 null */
    private Integer duration;

    /** 视频宽度（px），无法提取时为 null */
    private Integer width;

    /** 视频高度（px），无法提取时为 null */
    private Integer height;

    /** 视频码率（kbps），无法提取时为 null */
    private Integer bitrate;

    /** 编码格式（如 h264 / hevc），无法提取时为 null（P1） */
    private String codecName;

    /** 帧率（fps），无法提取时为 null（P1） */
    private Double frameRate;

    /** 文件 MD5 十六进制字符串，必填，不能为 null */
    private String fileMd5;

    private static final long serialVersionUID = 1L;
}