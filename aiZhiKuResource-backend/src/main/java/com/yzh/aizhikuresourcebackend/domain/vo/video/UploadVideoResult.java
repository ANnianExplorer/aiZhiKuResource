package com.yzh.aizhikuresourcebackend.domain.vo.video;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

/**
 * 视频上传结果 — COS 上传层 → Service 层的中间结果。
 * 对齐 {@link com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult} 的设计模式。
 *
 * @author yzh
 * @see com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult
 * @since 2026/7/21
 */
@Data
@Builder
public class UploadVideoResult implements Serializable {

    /**
     * COS 完整访问 URL（含域名，存入 video.url）
     */
    private String url;

    /**
     * COS 对象路径（不含域名，用于删除 / 预签名）
     */
    private String cosKey;

    /**
     * 封面图 URL（P0 阶段为 null，转码完成后通过 strategy 填充）
     */
    private String thumbnailUrl;

    /**
     * 文件大小（字节）
     */
    private Long fileSize;

    /**
     * 文件格式后缀：mp4 / avi / mov / mkv / wmv / flv
     */
    private String fileFormat;

    /**
     * 视频元数据（MD5 + 可选的时长/宽高/码率）
     */
    private VideoMetadata metadata;

    private static final long serialVersionUID = 1L;

    /**
     * 从 UploadVideoResult 中获取 MD5 的便捷方法
     * */
    public String getFileMd5() {
        return metadata != null ? metadata.getFileMd5() : null;
    }
}