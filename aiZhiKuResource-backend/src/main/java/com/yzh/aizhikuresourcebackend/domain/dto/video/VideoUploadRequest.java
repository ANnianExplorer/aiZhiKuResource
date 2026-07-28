package com.yzh.aizhikuresourcebackend.domain.dto.video;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 视频上传请求（对齐 DocumentUploadRequest）
 * Controller 用 @RequestPart("file") + @ModelAttribute 接收 multipart 表单
 *
 * @author yzh
 * @since 2026/7/21
 */
@Data
public class VideoUploadRequest implements Serializable {

    /**
     * 视频 id（用于修改）
     */
    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不超过100字")
    private String title;

    private Long spaceId;

    /**
     * 可见性：private / team / shared
     */
    private String visibility;

    private static final long serialVersionUID = 1L;
}