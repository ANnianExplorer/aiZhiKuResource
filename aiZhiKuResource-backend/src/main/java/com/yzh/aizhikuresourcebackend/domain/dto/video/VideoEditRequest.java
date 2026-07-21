package com.yzh.aizhikuresourcebackend.domain.dto.video;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 视频编辑请求（对齐 DocumentEditRequest）
 * 用户在上传成功后填写附加信息，不可修改文件本身
 *
 * @author yzh
 * @since 2026/7/21
 */
@Data
public class VideoEditRequest implements Serializable {
    @NotNull(message = "id 不能为空")
    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 100)
    private String title;

    @Size(max = 500)
    private String description;

    private Long categoryId;

    @Size(max = 5, message = "标签最多5个")
    private List<String> tags;

    private String visibility;     // private / shared / team

    private static final long serialVersionUID = 1L;
}