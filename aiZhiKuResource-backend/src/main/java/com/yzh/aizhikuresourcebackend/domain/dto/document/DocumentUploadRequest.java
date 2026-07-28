package com.yzh.aizhikuresourcebackend.domain.dto.document;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 上传文档（文件 + 元信息一步提交，避免孤儿 COS 文件）
 * 通过 @RequestParam 接收 multipart 表单，文件和元信息同时提交
 *
 * @author yzh
 * @since 2026/7/7
 */
@Data
public class DocumentUploadRequest implements Serializable {

    /**
     * 文档 id（用于修改）
     */
    private Long id;

    @NotBlank
    @Size(max = 100, message = "标题不超过100字")
    private String title;

//    @Size(max = 500, message = "描述不超过500字")
//    private String description;

    private Long spaceId;

    /**
     * 可见性：private / team / shared
     */
    private String visibility;

//    private Long categoryId;
//
//    @Size(max = 5, message = "标签最多5个")
//    private List<String> tags;

    private final static long serialVersionUID = 1L;
}