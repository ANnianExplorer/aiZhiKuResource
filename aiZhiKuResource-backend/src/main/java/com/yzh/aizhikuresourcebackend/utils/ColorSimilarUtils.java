package com.yzh.aizhikuresourcebackend.utils;

import java.awt.*;

/**
 * 工具类：计算颜色相似度
 * @author yzh
 * @since 2026/4/27
 */
/*public class ColorSimilarUtils {

    private ColorSimilarUtils() {
        // 工具类不需要实例化
    }

    *//**
     * 计算两个颜色的相似度
     *
     * @param color1 第一个颜色
     * @param color2 第二个颜色
     * @return 相似度（0到1之间，1为完全相同）
     *//*
    public static double calculateSimilarity(Color color1, Color color2) {
        int r1 = color1.getRed();
        int g1 = color1.getGreen();
        int b1 = color1.getBlue();

        int r2 = color2.getRed();
        int g2 = color2.getGreen();
        int b2 = color2.getBlue();

        // 计算欧氏距离
        double distance = Math.sqrt(Math.pow(r1 - r2, 2) + Math.pow(g1 - g2, 2) + Math.pow(b1 - b2, 2));

        // 计算相似度
        return 1 - distance / Math.sqrt(3 * Math.pow(255, 2));
    }

//    *//**
//     * 根据十六进制颜色代码计算相似度
//     *
//     * @param hexColor1 第一个颜色的十六进制代码（如 0xFF0000）
//     * @param hexColor2 第二个颜色的十六进制代码（如 0xFE0101）
//     * @return 相似度（0到1之间，1为完全相同）
//     *//*
    public static double calculateSimilarity(String hexColor1, String hexColor2) {
        Color color1 = Color.decode(hexColor1);
        Color color2 = Color.decode(hexColor2);
        return calculateSimilarity(color1, color2);
    }

    // 示例代码
    public static void main(String[] args) {
        // 测试颜色
        Color color1 = Color.decode("0xFF0000");
        Color color2 = Color.decode("0xFE0101");
        double similarity = calculateSimilarity(color1, color2);

        System.out.println("颜色相似度为：" + similarity);

        // 测试十六进制方法
        double hexSimilarity = calculateSimilarity("0xFF0000", "0xFE0101");
        System.out.println("十六进制颜色相似度为：" + hexSimilarity);
    }
}*/

public class ColorSimilarUtils {

    private ColorSimilarUtils() {
    }

    public static double calculateSimilarity(Color color1, Color color2) {
        int r1 = color1.getRed();
        int g1 = color1.getGreen();
        int b1 = color1.getBlue();

        int r2 = color2.getRed();
        int g2 = color2.getGreen();
        int b2 = color2.getBlue();

        // 改进1: 加权欧氏距离（考虑人眼对颜色的感知差异）
        double rMean = (r1 + r2) / 2.0;
        double rDiff = r1 - r2;
        double gDiff = g1 - g2;
        double bDiff = b1 - b2;

        // 根据红色均值调整权重
        double weightR = 2 + rMean / 256;
        double weightG = 4.0;
        double weightB = 2 + (255 - rMean) / 256;

        double distance = Math.sqrt(weightR * rDiff * rDiff + weightG * gDiff * gDiff + weightB * bDiff * bDiff);

        return 1 - distance / Math.sqrt(7 * Math.pow(255, 2));
    }

    public static double calculateSimilarity(String hexColor1, String hexColor2) {
        Color color1 = decodeHexColor(hexColor1);
        Color color2 = decodeHexColor(hexColor2);
        return calculateSimilarity(color1, color2);
    }

    private static Color decodeHexColor(String hexColor) {
        if (hexColor == null || hexColor.isEmpty()) {
            return Color.BLACK;
        }

        String cleanHex = hexColor;
        if (hexColor.startsWith("0x")) {
            cleanHex = hexColor.substring(2);
        } else if (hexColor.startsWith("#")) {
            cleanHex = hexColor.substring(1);
        }

        try {
            return Color.decode("0x" + cleanHex);
        } catch (NumberFormatException e) {
            return Color.BLACK;
        }
    }

    public static void main(String[] args) {
        Color color1 = Color.decode("0xFF0000");
        Color color2 = Color.decode("0xFE0101");
        double similarity = calculateSimilarity(color1, color2);

        System.out.println("颜色相似度为：" + similarity);

        double hexSimilarity = calculateSimilarity("0xFF0000", "0xFE0101");
        System.out.println("十六进制颜色相似度为：" + hexSimilarity);
    }
}
