package com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.io.Serializable;

/**
 * 新增收藏夹请求
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class FolderAddRequest implements Serializable {

    /**
     * 收藏夹名称
     */
    @NotBlank(message = "收藏夹名称不能为空")
    @Size(max = 128, message = "名称不超过128个字符")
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
     * 是否私有：0=公开 1=私有
     */
    private Integer isPrivate;

    private static final long serialVersionUID = 1L;
}