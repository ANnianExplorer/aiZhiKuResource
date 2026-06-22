package com.yzh.aizhikuresourcebackend.domain.dto.category;

import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryDeleteRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    private static final long serialVersionUID = 1L;
}