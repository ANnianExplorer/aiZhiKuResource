package com.yzh.aizhikuresourcebackend.domain.dto.sensitive;

import lombok.Data;

import java.io.Serializable;

/**
 * 删除敏感词
 *
 * @author yzh
 * @since 2026/8/4
 **/
@Data
public class DeleteSensitiveWordRequest implements Serializable {

    private Long id;


    private static final long serialVersionUID = 1L;
}
