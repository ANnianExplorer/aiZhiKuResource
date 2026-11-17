package com.yzh.aizhikuresourcebackend.manager.like;

/**
 * 计数 Hash 字段的强类型表示：{@code targetType:targetId}。
 *
 * <p>delta、WAL、对账聚合都用同一种字段格式；解析规则集中在这里，
 * 避免业务代码各自 {@code split(":")} 出现越界/负 ID 等差异。
 *
 * @param targetType 资源类型
 * @param targetId   资源 ID
 * @author yzh
 * @since 2026/11/17
 */
public record LikeCountField(String targetType, long targetId) {

    /**
     * 构造字段名。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return {@code targetType:targetId}
     */
    public static String of(String targetType, long targetId) {
        return LikeCacheKeys.countField(targetType, targetId);
    }

    /**
     * 解析字段；非法字段返回 null，由调用方决定删除或跳过。
     *
     * @param field {@code targetType:targetId}
     * @return 解析结果；非法返回 null
     */
    public static LikeCountField parse(String field) {
        if (field == null) {
            return null;
        }
        int sep = field.indexOf(':');
        if (sep <= 0 || sep == field.length() - 1) {
            return null;
        }
        String targetType = field.substring(0, sep);
        try {
            long targetId = Long.parseLong(field.substring(sep + 1));
            if (targetId <= 0) {
                return null;
            }
            return new LikeCountField(targetType, targetId);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * 转回 Hash 字段。
     *
     * @return {@code targetType:targetId}
     */
    public String field() {
        return LikeCacheKeys.countField(targetType, targetId);
    }
}
