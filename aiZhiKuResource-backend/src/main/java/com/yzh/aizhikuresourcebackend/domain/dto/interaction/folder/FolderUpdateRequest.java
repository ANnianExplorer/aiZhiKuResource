package com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder;

import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;
/**
 * 编辑收藏夹请求
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class FolderUpdateRequest implements Serializable {
    /**
     * 收藏夹 ID
     */
    private Long id;

    /**
     * 收藏夹名称
     */
    @Size(max = 128)
    private String name;

    /**
     * 描述
     */
    @Size(max = 512)
    private String description;

    /**
     * 封面图片
     */
    @Size(max = 512)
    private String coverImage;

    /**
     * 是否私有
     */
    private Integer isPrivate;

    private static final long serialVersionUID = 1L;
}