package com.yzh.aizhikuresourcebackend.domain.vo.document;

import lombok.Builder;
import lombok.Data;

import java.io.Serializable;

/**
 * extractMetadata 的返回结构，将文件解析结果与 UploadDocumentResult 解耦
 *
 * P0 实现策略（不引入任何解析库）：
 *   - pageCount / wordCount 返回 null
 *   - sha256 用 commons-codec 的 DigestUtils.sha256Hex(InputStream) 计算
 *
 * P1 可扩展：
 *   - PDF 页数：引入 apache pdfbox（约 3MB）
 *   - 全文提取：引入 tika-core（仅用于全文搜索，P3 阶段）
 */
@Data
@Builder
public class DocumentMetadata implements Serializable {
    /** 总页数，无法提取时为 null */
    private Integer pageCount;
    /** 字数，无法提取时为 null */
    private Integer wordCount;
    /** SHA-256 十六进制字符串，必填，不能为 null */
    private String sha256;

    private final static long serialVersionUID = 1L;
}