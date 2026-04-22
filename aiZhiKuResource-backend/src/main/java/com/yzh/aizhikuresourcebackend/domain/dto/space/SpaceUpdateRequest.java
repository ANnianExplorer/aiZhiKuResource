package com.yzh.aizhikuresourcebackend.domain.dto.space;

import lombok.Data;

import java.io.Serializable;

/**
 * 给管理员使用，对用户的私有空间进行更新
 * 即：修改空间名称、空间级别、空间图片的最大总大小、空间图片的最大数量
 *
 * @author yzh
 * @since 2026-04-22 16:55:02
 */
@Data
public class SpaceUpdateRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    /**
     * 空间名称
     */
    private String spaceName;

    /**
     * 空间级别：0-普通版 1-专业版 2-旗舰版
     */
    private Integer spaceLevel;

    /**
     * 空间图片的最大总大小
     */
    private Long maxSize;

    /**
     * 空间图片的最大数量
     */
    private Long maxCount;

    private static final long serialVersionUID = 1L;
}