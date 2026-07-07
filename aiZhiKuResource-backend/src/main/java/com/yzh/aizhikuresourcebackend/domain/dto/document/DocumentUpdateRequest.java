package com.yzh.aizhikuresourcebackend.domain.dto.document;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 管理员更新文档（可额外修改审核状态、可见性）
 * 对齐 PictureUpdateRequest 的职责分层
 */
@Data
public class DocumentUpdateRequest implements Serializable {
    @NotNull(message = "id 不能为空")
    private Long id;

    @Size(max = 100)
    private String title;

    @Size(max = 500)
    private String description;

    private Long categoryId;

    @Size(max = 5)
    private List<Long> tagIds;

    private Integer reviewStatus;

    @Size(max = 200)
    private String reviewMessage;

    /**
     * 可见性 可以共享 / 私密
     */
    private String visibility;     // private / shared

    private static final long serialVersionUID = 1L;
}