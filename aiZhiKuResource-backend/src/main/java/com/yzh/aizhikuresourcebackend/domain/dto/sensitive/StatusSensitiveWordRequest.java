package com.yzh.aizhikuresourcebackend.domain.dto.sensitive;

import lombok.Data;

import java.io.Serializable;

/**
 * 更新敏感词状态
 *
 * @author yzh
 * @since 2026/8/4
 **/
@Data
public class StatusSensitiveWordRequest implements Serializable {

    /**
     * 敏感词ID
     */
    private Long id;

    /**
     * 1=启用 0=停用
     */
    private Integer status;


    private static final long serialVersionUID = 1L;
}
