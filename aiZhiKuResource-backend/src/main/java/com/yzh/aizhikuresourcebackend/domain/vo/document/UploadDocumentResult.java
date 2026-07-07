package com.yzh.aizhikuresourcebackend.domain.vo.document;

import lombok.Builder;
import lombok.Data;

/**
 * 文档上传结果
 * 文档上传模板层 → Service 层的中间结果（对应图片的 UploadPictureResultParsing）
 * 包含 COS 上传后可以确定的所有元信息
 *
 * @author yzh
 * @since 2026/7/7
 */
@Data
@Builder
public class UploadDocumentResult {
    /**
     * COS 完整访问 URL（含域名，存入 document.url）
     */
    private String url;

    /**
     * COS 对象路径（不含域名，用于删除 / 预签名，存入内部字段供 Service 使用）
     */
    private String cosKey;

    /**
     * 首页缩略图 URL（P0 阶段传 null，P1 再开启 COS CI 生成）
     */
    private String thumbnailUrl;

    /**
     * 文件大小（字节）
     */
    private Long fileSize;

    /**
     * 文件格式后缀：pdf / docx / xlsx / pptx / txt / md
     */
    private String fileFormat;

    /**
     * 总页数（PDF/PPT 可提取；P0 阶段传 null）
     */
    private Integer pageCount;

    /**
     * 字数统计（docx 可提取；P0 阶段传 null）
     */
    private Integer wordCount;

    /**
     * 文件 SHA-256（用于秒传去重，必须填充，见 §15.1）
     */
    private String sha256;
}
