package com.yzh.aizhikuresourcebackend.domain.dto.video;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 管理员更新视频（可额外修改审核状态、可见性）
 * 对齐 PictureUpdateRequest 的职责分层
 *
 * @author yzh
 * @since 2026/7/21
 */
@Data
public class VideoUpdateRequest implements Serializable {
    @NotNull(message = "id 不能为空")
    private Long id;

    @Size(max = 100)
    private String title;

    @Size(max = 500)
    private String description;

    private Long categoryId;

    @Size(max = 5)
    private List<String> tags;

    private static final long serialVersionUID = 1L;
}