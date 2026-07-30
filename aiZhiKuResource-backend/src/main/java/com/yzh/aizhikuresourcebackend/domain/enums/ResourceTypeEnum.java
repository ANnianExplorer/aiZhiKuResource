package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 资源类型枚举
 *
 * @author yzh
 * @since 2026/6/21
 */
@Getter
public enum ResourceTypeEnum {

    PICTURE("picture", "图片"),
    DOCUMENT("document", "文档"),
    VIDEO("video", "视频");

    private final String value;
    private final String text;

    ResourceTypeEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 根据 value 获取枚举
     *
     * @param value value
     * @return 枚举
     */
    public static ResourceTypeEnum getByValue(String value) {
        if (value == null) {
            return null;
        }
        for (ResourceTypeEnum type : ResourceTypeEnum.values()) {
            if (type.getValue().equals(value)) {
                return type;
            }
        }
        return null;
    }
    /**
     * 获取资源类型集合
     */
    public static String[] getValues() {
        ResourceTypeEnum[] types = ResourceTypeEnum.values();
        String[] values = new String[types.length];
        for (int i = 0; i < types.length; i++) {
            values[i] = types[i].getValue();
        }
        return values;
    }
}