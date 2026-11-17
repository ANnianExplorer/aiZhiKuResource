package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

/**
 * 当前用户对某个资源的点赞状态快照。
 *
 * <p>{@code managed=false} 表示该资源类型尚未接入新计数表，调用方应回退
 * 到旧的互动状态接口；接入后计数与版本均来自 {@code resource_like_count}
 * 和 {@code like_relation_state}，不会回读旧快照缓存。
 *
 * @param managed   是否由新点赞体系托管
 * @param liked     当前用户是否已点赞
 * @param version   关系版本（十进制字符串，空状态为 0）
 * @param likeCount 资源总点赞数（十进制字符串）
 * @author yzh
 * @since 2026/11/17
 */
public record LikeStateVO(boolean managed, boolean liked, String version, String likeCount) {
}
