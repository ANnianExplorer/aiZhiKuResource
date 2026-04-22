package com.yzh.aizhikuresourcebackend.domain.dto.space;

import lombok.Data;

import java.io.Serializable;

/**
 * 空间编辑请求
 *
 * @author yzh
 * @since 2026-04-22 16:55:02
 */
@Data
public class SpaceEditRequest implements Serializable {

    /**
     * 空间 id
     */
    private Long id;

    /**
     * 空间名称
     */
    private String spaceName;

    private static final long serialVersionUID = 1L;
}