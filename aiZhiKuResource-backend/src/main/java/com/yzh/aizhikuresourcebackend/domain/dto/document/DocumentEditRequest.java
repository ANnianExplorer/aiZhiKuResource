package com.yzh.aizhikuresourcebackend.domain.dto.document;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 用户编辑自己文档的元信息（不含文件，文件不可修改只能重新上传）
 * 对齐 PictureEditRequest：用户只能改名称/描述/分类/标签
 *
 * @author yzh
 * @since 2026/7/7
 */
@Data
public class DocumentEditRequest implements Serializable {
    @NotNull(message = "id 不能为空")
    private Long id;

    @Size(max = 100)
    private String title;

    @Size(max = 500)
    private String description;

    private Long categoryId;

    @Size(max = 5)
    private List<String> tags;

    /**
     * 可见性 可以共享 / 私密
     */
    private String visibility;     // private / shared

    private static final long serialVersionUID = 1L;
}