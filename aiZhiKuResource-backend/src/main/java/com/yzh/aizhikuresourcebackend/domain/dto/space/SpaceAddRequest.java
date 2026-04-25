package com.yzh.aizhikuresourcebackend.domain.dto.space;

import lombok.Data;

import java.io.Serializable;

/**
 * 空间添加请求
 *
 * @author yzh
 * @since 2026-04-22 16:55:02
 */
@Data
public class SpaceAddRequest implements Serializable {

    /**
     * 空间名称
     */
    private String spaceName;

    /**
     * 空间级别：0-普通版 1-专业版 2-旗舰版
     */
    private Integer spaceLevel;

    /**
     * 空间类型：0-私有 1-团队
     */
//    private Integer spaceType;

    private static final long serialVersionUID = 1L;
}