package com.yzh.aizhikuresourcebackend.domain.entity;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 空间等级
 * @author yzh
 * @since 2026/4/22
 */
@Data
@AllArgsConstructor
public class SpaceLevel {

    private int value;

    private String text;

    private long maxCount;

    private long maxSize;
}