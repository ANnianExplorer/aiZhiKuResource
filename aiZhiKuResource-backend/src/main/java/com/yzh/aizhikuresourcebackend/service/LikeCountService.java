package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountStatusVO;

/**
 * Stage 3 实时计数服务。
 *
 * <p>读路径返回 {@code base + delta}；写路径把变更追加到 delta Hash；
 * 排水把 delta 幂等回刷 {@code resource_like_count}；对账以
 * {@code resource_interaction} 为事实源覆盖检查点。
 *
 * @author yzh
 * @since 2026/11/17
 */
public interface LikeCountService {

    /**
     * 读取实时点赞数。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return base + delta，最小 0；计数关闭时返回 MySQL 检查点
     */
    long getCount(String targetType, long targetId);

    /**
     * 读取点赞数；fresh=true 时跳过批量模式的有效计数缓存。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param fresh      是否强制主库快照
     * @return 计数
     */
    default long getCount(String targetType, long targetId, boolean fresh) {
        return getCount(targetType, targetId);
    }

    /**
     * 追加计数增量；命令事务提交后调用。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param delta      +1 / -1
     */
    void addDelta(String targetType, long targetId, int delta);

    /**
     * 删除检查点读缓存；MySQL 模式改计数或对账覆盖后调用。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    void deleteBase(String targetType, long targetId);

    /**
     * 执行一轮排水。
     *
     * @return true=本轮结束且没有遗留 WAL；false=有失败或 WAL 积压
     */
    boolean drainOnce();

    /**
     * 执行全量对账。
     *
     * @return 对账报告
     */
    LikeCountReconcileVO reconcile();

    /**
     * 管理端状态。
     *
     * @return 开关、待排水字段数、WAL 状态
     */
    LikeCountStatusVO status();
}
