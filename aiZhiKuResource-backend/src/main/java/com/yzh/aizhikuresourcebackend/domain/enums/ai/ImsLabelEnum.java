package com.yzh.aizhikuresourcebackend.domain.enums.ai;

import lombok.Getter;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 腾讯云 IMS 内容安全违规标签中英映射
 *
 * <p>⚠️ 仅展示层翻译：库内 riskLabels 保持 IMS 原始英文（对账用 imsRequestId 已足够），
 * VO 反序列化 / 微信推送 rejectReason / 资源 reviewMessage 统一翻译为中文。
 * 未知 label 原样返回（不丢信息）——IMS 新增标签时在此补映射即可。
 *
 * @author yzh
 * @since 2026/8/7
 */
@Getter
public enum ImsLabelEnum {

    PORN("Porn", "色情"),
    SEXY("Sexy", "性感低俗"),
    POLITY("Polity", "政治敏感"),
    ILLEGAL("Illegal", "违法违规"),
    AD("Ad", "广告"),
    ADVERT("Advert", "广告"),
    WATERMARK("Watermark", "水印"),
    EVIL("Evil", "引人不适"),
    TERRORIST("Terrorist", "暴恐"),
    GUN("Gun", "枪支"),
    DRUG("Drug", "毒品"),
    CONTRABAND("Contraband", "违禁品"),
    LOTTERY("Lottery", "博彩"),
    FOOTBALL("Football", "赌博"),
    VIOLENCE("Violence", "暴力"),
    CRIME("Crime", "违法犯罪"),
    RELIGIOUS("Religious", "宗教"),
    MONALISA("MonaLisa", "疑似侵权");

    /**
     * IMS 原始英文标签
     */
    private final String value;

    /**
     * 中文展示文案
     */
    private final String text;

    ImsLabelEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }

    /**
     * 英文 label → 中文（未知 label 原样返回，不丢信息）
     */
    public static String translate(String label) {
        if (label == null) {
            return null;
        }
        for (ImsLabelEnum e : values()) {
            if (e.value.equals(label)) {
                return e.text;
            }
        }
        return label;
    }

    /**
     * 批量翻译（List 容错 null）
     */
    public static List<String> translateAll(List<String> labels) {
        if (labels == null) {
            return null;
        }
        return labels.stream().map(ImsLabelEnum::translate).collect(Collectors.toList());
    }
}
