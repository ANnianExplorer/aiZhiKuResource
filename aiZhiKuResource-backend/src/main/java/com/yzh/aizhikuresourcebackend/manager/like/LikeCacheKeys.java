package com.yzh.aizhikuresourcebackend.manager.like;

/**
 * 点赞缓存 key 的唯一构造点。
 *
 * <p>所有 key 必须以 {@code aiZhiKu:like:} 开头，禁止在业务代码里拼接，
 * 避免大小写/分隔符漂移导致缓存永远命中不了。
 *
 * @author yzh
 * @since 2026/11/17
 */
public final class LikeCacheKeys {

    private static final String PREFIX = "aiZhiKu:like:";

    private LikeCacheKeys() {
    }

    /**
     * 用户对某资源的关系状态。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param userId     用户 ID
     * @return 状态缓存 key
     */
    public static String state(String targetType, long targetId, long userId) {
        return PREFIX + "state:" + targetType + ":" + targetId + ":" + userId;
    }

    /**
     * 资源点赞总数快照。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 计数缓存 key
     */
    public static String count(String targetType, long targetId) {
        return PREFIX + "count:" + targetType + ":" + targetId;
    }

    /**
     * 计数回源租约。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 租约 key
     */
    public static String countLease(String targetType, long targetId) {
        return PREFIX + "count:lease:" + targetType + ":" + targetId;
    }

    /**
     * 实时计数增量 Hash。
     *
     * <p>field={@code targetType:targetId}，value=自上次排水以来的累计 delta。
     * Redis 5 没有 field 级 TTL，整个 Hash 不设 TTL；排水后归零的字段立即 HDEL。
     *
     * @return delta Hash key
     */
    public static String countDelta() {
        return PREFIX + "count:delta";
    }

    /**
     * 实时计数检查点读缓存。
     *
     * <p>与 Stage 2 的 {@link #count(String, long)} 快照分开：base 是检查点缓存，
     * 由排水/对账维护；快照只在关闭实时计数时使用。共用 key 会让“删除快照”
     * 把待排水增量一起删掉。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return base key
     */
    public static String countBase(String targetType, long targetId) {
        return PREFIX + "count:base:" + targetType + ":" + targetId;
    }

    /**
     * base 回源租约，避免过期瞬间并发回源。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 租约 key
     */
    public static String countBaseLease(String targetType, long targetId) {
        return PREFIX + "count:base:lease:" + targetType + ":" + targetId;
    }

    /**
     * 排水 WAL：一个批次一个 Hash，field 与 delta 相同。
     *
     * @param batchId 批次号
     * @return WAL key
     */
    public static String countWal(String batchId) {
        return PREFIX + "count:wal:" + batchId;
    }

    /**
     * 排水 WAL 扫描模式。
     *
     * @return SCAN match 模式
     */
    public static String countWalPattern() {
        return PREFIX + "count:wal:*";
    }

    /**
     * delta/base/WAL 共用的资源字段名。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return {@code targetType:targetId}
     */
    public static String countField(String targetType, long targetId) {
        return targetType + ":" + targetId;
    }

    /**
     * 用户维度限流 key。
     *
     * @param userId 用户 ID
     * @return 限流 key
     */
    public static String rateUser(long userId) {
        return PREFIX + "rate:user:" + userId;
    }

    /**
     * IP 维度限流 key。
     *
     * @param ip 客户端 IP
     * @return 限流 key
     */
    public static String rateIp(String ip) {
        return PREFIX + "rate:ip:" + ip;
    }

    /**
     * 用户维度滑动窗口 key。
     *
     * <p>带 {@code :sliding} 后缀，和固定窗口的 String key 分开存放；
     * 否则算法切换时对旧 String key 执行 ZSET 命令会 WRONGTYPE，
     * 只能等 TTL 过期，期间限流会走 fail-open。
     *
     * @param userId 用户 ID
     * @return 滑动窗口 ZSET key
     */
    public static String rateUserSliding(long userId) {
        return rateUser(userId) + ":sliding";
    }

    /**
     * IP 维度滑动窗口 key。
     *
     * @param ip 客户端 IP
     * @return 滑动窗口 ZSET key
     */
    public static String rateIpSliding(String ip) {
        return rateIp(ip) + ":sliding";
    }
}
