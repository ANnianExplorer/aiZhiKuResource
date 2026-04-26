package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

import java.io.Serializable;

/**
 * 以图搜图请求
 * @author yzh
 * @since 2026/4/26
 */
@Data
public class SearchPictureByPictureRequest implements Serializable {

    /**
     * 图片 id
     */
    private Long pictureId;

    private static final long serialVersionUID = 1L;
}