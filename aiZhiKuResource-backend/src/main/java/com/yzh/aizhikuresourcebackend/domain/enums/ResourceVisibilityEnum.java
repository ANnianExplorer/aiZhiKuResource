package com.yzh.aizhikuresourcebackend.domain.enums;

import cn.hutool.core.util.ObjUtil;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collection;
import java.util.stream.Collectors;

/**
 * 资源可见性枚举
 * @author yzh
 * @since 2026/7/19
 */
@Getter
public enum ResourceVisibilityEnum {
    PRIVATE("private", "私有"),
    SHARED("shared", "共享"),
    TEAM("team", "团队");

    /**
     * 这里有一个问题就是，value是private / shared / team，text是中文的私有 / 共享 / 团队
     */
    private final String value;
    private final String text;

    ResourceVisibilityEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    public static ResourceVisibilityEnum getEnumByValue(String value) {
        if (ObjUtil.isEmpty(value)) {
            return null;
        }
        for (ResourceVisibilityEnum resourceVisibilityEnum : ResourceVisibilityEnum.values()) {
            if (resourceVisibilityEnum.value.equals(value)) {
                return resourceVisibilityEnum;
            }
        }
        return null;
    }

    /**
     * 获取枚举值
     * @return 枚举值
     */
    public static Collection<String> getValues() {
        return Arrays.stream(ResourceVisibilityEnum.values()).map(ResourceVisibilityEnum::getValue).collect(Collectors.toSet());
    }
}