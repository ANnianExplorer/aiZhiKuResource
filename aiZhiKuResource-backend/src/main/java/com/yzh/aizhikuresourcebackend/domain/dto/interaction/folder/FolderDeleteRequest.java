package com.yzh.aizhikuresourcebackend.domain.dto.interaction.folder;

import lombok.Data;

import java.io.Serializable;

/**
 * 编辑收藏夹请求
 * @author yzh
 * @since 2026/6/23
 */
@Data
public class FolderDeleteRequest implements Serializable {
    /**
     * 收藏夹 ID
     */
    private Long id;

    private static final long serialVersionUID = 1L;
}