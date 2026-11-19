package com.yzh.aizhikuresourcebackend.manager.like;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeCommandReceipt;
import com.yzh.aizhikuresourcebackend.domain.entity.LikeRelationState;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceInteraction;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceLikeCount;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.mapper.LikeCommandReceiptMapper;
import com.yzh.aizhikuresourcebackend.mapper.LikeRelationStateMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceInteractionMapper;
import com.yzh.aizhikuresourcebackend.mapper.ResourceLikeCountMapper;
import jakarta.annotation.Resource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Repository;

import java.util.Date;

/**
 * 点赞持久化编排（Facade）。
 *
 * <p>把三张新表 + 关系表的 Mapper 细节、版本行初始化、计数原子累加收口在这里；
 * 事务服务只看到“回执/状态/关系/计数”的语义，不直接拼 SQL。
 *
 * <p>⚠️ 本类方法默认由 {@code LikeApplyService} 在同一个事务内调用；
 * {@link #relation(long, String, long)} 和 {@link #count(String, long)}
 * 也会被读接口调用，二者不参与写锁顺序。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Repository
public class LikeStore {

    private static final String LIKE = "like";

    @Resource
    private LikeRelationStateMapper stateMapper;

    @Resource
    private LikeCommandReceiptMapper receiptMapper;

    @Resource
    private ResourceLikeCountMapper countMapper;

    @Resource
    private LikeProperties properties;

    @Resource
    private ResourceInteractionMapper interactionMapper;

    /**
     * 关系快照。
     *
     * @param liked   当前是否已点赞
     * @param version 当前关系版本
     */
    public record Relation(boolean liked, long version) {
    }

    /**
     * 回执快照。
     *
     * @param id     回执行主键，事务末尾用它更新终态
     * @param hash   回执绑定的载荷哈希
     * @param result 回执当前结果
     */
    public record Receipt(long id, String hash, LikeCommandResultVO result) {
    }

    /**
     * 按用户 + 请求号查回执。
     *
     * @param userId    用户 ID
     * @param requestId 规范 UUID
     * @return 回执；不存在返回 null
     */
    public Receipt findReceipt(long userId, String requestId) {
        LikeCommandReceipt receipt = receiptMapper.selectOne(new LambdaQueryWrapper<LikeCommandReceipt>()
                .eq(LikeCommandReceipt::getUserId, userId)
                .eq(LikeCommandReceipt::getRequestId, requestId));
        return receipt == null ? null : toReceipt(receipt);
    }

    /**
     * 先占坑 requestId；重复键时回读既有回执，不覆盖原载荷绑定。
     *
     * <p>返回值 id 用于事务末尾更新终态。若并发请求刚刚插入、事务尚未提交，
     * 这里的回读可能看不到（READ_COMMITTED 下未提交不可见）——调用方会拿到
     * 自己插入的回执或重新走重复键分支，最终由唯一键保证只有一条。
     *
     * @param command 已校验的命令
     * @return 新建或已存在的回执
     */
    public Receipt insertProcessingReceipt(LikeCommand command) {
        LikeCommandReceipt receipt = new LikeCommandReceipt();
        receipt.setUserId(command.userIdLong());
        receipt.setRequestId(command.requestId());
        receipt.setPayloadHash(command.hash());
        receipt.setTargetType(command.targetType());
        receipt.setTargetId(command.targetIdLong());
        receipt.setDesiredState(command.liked() ? 1 : 0);
        receipt.setExpectedVersion(command.expectedVersionLong());
        receipt.setOutcome(LikeCommandStatusEnum.PROCESSING.name());
        receipt.setChanged(0);
        try {
            receiptMapper.insert(receipt);
            return new Receipt(receipt.getId(), command.hash(),
                    LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.PROCESSING));
        } catch (DuplicateKeyException e) {
            LikeCommandReceipt existing = receiptMapper.selectOne(
                    new LambdaQueryWrapper<LikeCommandReceipt>()
                            .eq(LikeCommandReceipt::getUserId, command.userIdLong())
                            .eq(LikeCommandReceipt::getRequestId, command.requestId()));
            if (existing == null) {
                // 唯一键冲突但读不到：说明并发事务已回滚或隔离级别异常，交给上层重试。
                throw e;
            }
            return toReceipt(existing);
        }
    }

    /**
     * 读取版本行；缺失时从历史关系惰性初始化。
     *
     * <p>本方法<b>不加行锁</b>：初始化语句用 {@code ON DUPLICATE KEY UPDATE}
     * 抢排他锁串行化后立即释放语义（仍持有到事务提交，但不会有共享锁升级），
     * 随后的普通 SELECT 在 READ_COMMITTED 下读到最新已提交版本。
     * 真正的并发裁决交给 {@link #advanceState} 的版本 CAS，避免长时间持锁。
     *
     * @param command 已校验的命令
     * @return 当前关系快照
     */
    public Relation readOrInitState(LikeCommand command) {
        LikeRelationState state = stateMapper.selectOne(stateQuery(command));
        if (state == null) {
            stateMapper.initFromRelation(command.targetType(),
                    command.targetIdLong(), command.userIdLong());
            state = stateMapper.selectOne(stateQuery(command));
        }
        if (state == null) {
            throw new IllegalStateException("点赞状态行初始化失败: " + command.requestId());
        }
        return new Relation(state.getLiked() != null && state.getLiked() == 1, state.getVersion());
    }

    /**
     * 只读关系状态；缺失版本行时从历史关系推导 version=0。
     *
     * <p>读路径不初始化版本行：查询不应该产生写放大；等第一次写命令时
     * 再由 {@link #readOrInitState(LikeCommand)} 落库。
     *
     * @param userId     用户 ID
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 关系快照
     */
    public Relation relation(long userId, String targetType, long targetId) {
        LikeRelationState state = stateMapper.selectOne(new LambdaQueryWrapper<LikeRelationState>()
                .eq(LikeRelationState::getUserId, userId)
                .eq(LikeRelationState::getTargetType, targetType)
                .eq(LikeRelationState::getTargetId, targetId));
        if (state != null) {
            return new Relation(state.getLiked() != null && state.getLiked() == 1, state.getVersion());
        }
        Long count = interactionMapper.selectCount(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getUserId, userId)
                .eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, LIKE));
        return new Relation(count != null && count > 0, 0L);
    }

    /**
     * 写入或删除点赞关系。
     *
     * <p>关系表是物理删除：取消点赞直接 DELETE，唯一键因此可以复用。
     * 调用方必须先完成版本裁决，确保本方法只在状态真正变化时执行。
     *
     * @param command   已校验的命令
     * @param liked     true=插入关系，false=删除关系
     * @param ip        客户端 IP，仅审计
     * @param userAgent 客户端 UA，仅审计
     */
    public void writeRelation(LikeCommand command, boolean liked, String ip, String userAgent) {
        LambdaQueryWrapper<ResourceInteraction> where = new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getUserId, command.userIdLong())
                .eq(ResourceInteraction::getTargetType, command.targetType())
                .eq(ResourceInteraction::getTargetId, command.targetIdLong())
                .eq(ResourceInteraction::getInteractionType, LIKE);
        if (liked) {
            ResourceInteraction interaction = new ResourceInteraction();
            interaction.setUserId(command.userIdLong());
            interaction.setTargetType(command.targetType());
            interaction.setTargetId(command.targetIdLong());
            interaction.setInteractionType(LIKE);
            // 旧 HTTP 入口和新命令接口都带 IP/UA；MQ 消费者以后传 null → api。
            interaction.setSource(ip == null && userAgent == null ? "api" : "web");
            interaction.setIp(ip);
            interaction.setUserAgent(userAgent);
            interactionMapper.insert(interaction);
        } else {
            interactionMapper.delete(where);
        }
    }

    /**
     * 版本 CAS：仅当版本仍等于 {@code expectedVersion} 时写入目标状态并推进到 +1。
     *
     * <p>用条件 UPDATE 取代 {@code SELECT ... FOR UPDATE}：行锁只在单条语句内
     * 持有，不存在“先拿共享锁、再升级排他锁”的死锁窗口；并发命令中只有一个
     * 能命中 WHERE，其余返回 0 行并转 CONFLICT。
     *
     * <p>即使目标状态与当前一致，版本也必须推进：版本是“迟到命令屏障”，
     * 同态命令不推进版本会让旧请求在之后被误判为有效。
     *
     * @param command         已校验的命令
     * @param liked           目标状态
     * @param expectedVersion 读取到的当前版本，作为 CAS 条件
     * @return true=本事务赢得版本；false=已被其他并发命令推进
     */
    public boolean advanceState(LikeCommand command, boolean liked, long expectedVersion) {
        int rows = stateMapper.update(null, new LambdaUpdateWrapper<LikeRelationState>()
                .eq(LikeRelationState::getUserId, command.userIdLong())
                .eq(LikeRelationState::getTargetType, command.targetType())
                .eq(LikeRelationState::getTargetId, command.targetIdLong())
                .eq(LikeRelationState::getVersion, expectedVersion)
                .set(LikeRelationState::getLiked, liked ? 1 : 0)
                .set(LikeRelationState::getVersion, expectedVersion + 1)
                .set(LikeRelationState::getUpdateTime, new Date()));
        return rows == 1;
    }

    /**
     * 原子累加资源点赞计数。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param delta      增量，可为负
     */
    public void addCount(String targetType, long targetId, int delta) {
        countMapper.addCount(targetType, targetId, delta);
    }

    /**
     * 确保计数检查点行存在，且初始值来自当前关系表。
     *
     * <p>Redis 模式不在事务内累加计数，只写 delta。如果检查点行缺失，
     * 读路径的 base 回源会把“本次关系变更”算进 base，再叠加 delta 就会重复计数。
     * 因此必须在写关系之前调用本方法，用变更前的关系数初始化检查点。
     *
     * <p>并发首次写入由 {@code INSERT IGNORE} 收口：只有一个事务能插入，
     * 其余事务看到已存在的行直接返回；初始值最多是“同一时刻的关系数”，
     * 后续变更由 delta 叠加。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    public void ensureCount(String targetType, long targetId) {
        ResourceLikeCount row = countMapper.selectOne(new LambdaQueryWrapper<ResourceLikeCount>()
                .eq(ResourceLikeCount::getTargetType, targetType)
                .eq(ResourceLikeCount::getTargetId, targetId));
        if (row != null) {
            return;
        }
        Long count = interactionMapper.selectCount(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, LIKE));
        countMapper.insertIgnoreCount(targetType, targetId, count == null ? 0L : count);
    }

    /**
     * 批量模式的检查点初始化：缺行且已有待计数事件时拒绝建立基线。
     *
     * <p>此时关系事实可能已经包含待计数事件对应的变更，再用 COUNT(*) 建基线，
     * worker 再应用一次 pending 就会双计。该状态属于迁移/故障残留，应停写修复。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     */
    public void ensureBatchCount(String targetType, long targetId) {
        ResourceLikeCount row = countMapper.selectOne(new LambdaQueryWrapper<ResourceLikeCount>()
                .eq(ResourceLikeCount::getTargetType, targetType)
                .eq(ResourceLikeCount::getTargetId, targetId));
        if (row != null) {
            return;
        }
        // 先取关系事实，再检查 pending：若 pending 在两步之间提交，检查能看到并中止；
        // 若 pending 在检查后才提交，COUNT 已排除该变更，基线不会双计。
        Long count = interactionMapper.selectCount(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, LIKE));
        long pending = receiptMapper.countPendingForTarget(targetType, targetId);
        if (pending > 0) {
            throw new IllegalStateException("计数检查点缺行但存在待计数事件，需停写修复: "
                    + targetType + ":" + targetId + " pending=" + pending);
        }
        countMapper.insertIgnoreCount(targetType, targetId, count == null ? 0L : count);
    }

    /**
     * 读取资源点赞计数；行不存在时从关系表初始化。
     *
     * <p>初始化使用 {@code INSERT IGNORE}：并发首读只有一个能插入，
     * 其余回读同一个权威值，避免“后写覆盖先写”。
     *
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @return 点赞总数
     */
    public long count(String targetType, long targetId) {
        ResourceLikeCount row = countMapper.selectOne(new LambdaQueryWrapper<ResourceLikeCount>()
                .eq(ResourceLikeCount::getTargetType, targetType)
                .eq(ResourceLikeCount::getTargetId, targetId));
        if (row != null) {
            return row.getLikeCount() == null ? 0L : row.getLikeCount();
        }
        Long count = interactionMapper.selectCount(new LambdaQueryWrapper<ResourceInteraction>()
                .eq(ResourceInteraction::getTargetType, targetType)
                .eq(ResourceInteraction::getTargetId, targetId)
                .eq(ResourceInteraction::getInteractionType, LIKE));
        long value = count == null ? 0L : count;
        countMapper.insertIgnoreCount(targetType, targetId, value);
        // 并发下另一事务可能先插入；回读一次拿到权威值。
        ResourceLikeCount initialized = countMapper.selectOne(new LambdaQueryWrapper<ResourceLikeCount>()
                .eq(ResourceLikeCount::getTargetType, targetType)
                .eq(ResourceLikeCount::getTargetId, targetId));
        return initialized == null || initialized.getLikeCount() == null
                ? value : initialized.getLikeCount();
    }

    /**
     * 事务末尾把回执从 PROCESSING 更新为终态。
     *
     * <p>使用 {@code updateById} 的默认非空更新策略：未落库时 resultVersion/
     * resultLiked 为 null，不会被写成 0。
     *
     * @param receiptId 回执行主键
     * @param result    终态结果
     */
    public void finishReceipt(long receiptId, LikeCommandResultVO result) {
        finishReceipt(receiptId, result, false);
    }

    /**
     * 写入回执终态，并标记是否需要批量应用计数。
     *
     * @param receiptId    回执行主键
     * @param result       终态结果
     * @param countPending true=APPLIED+changed 且事务内未写检查点
     */
    public void finishReceipt(long receiptId, LikeCommandResultVO result, boolean countPending) {
        LikeCommandReceipt update = new LikeCommandReceipt();
        update.setId(receiptId);
        update.setOutcome(result.status().name());
        update.setResultVersion(result.resultVersion() == null
                ? null : Long.parseLong(result.resultVersion()));
        update.setResultLiked(result.resultLiked() == null
                ? null : (result.resultLiked() ? 1 : 0));
        update.setChanged(result.changed() ? 1 : 0);
        // 未开启批量模式时不碰 countPending，允许 Phase A 库在没有 B1 迁移时继续运行。
        if (properties != null && properties.getCount().isBatchEnabled()) {
            update.setCountPending(countPending ? 1 : 0);
        }
        receiptMapper.updateById(update);
    }

    /**
     * 状态行查询条件：用户 + 资源三元组。
     *
     * @param command 已校验的命令
     * @return 查询条件
     */
    private static LambdaQueryWrapper<LikeRelationState> stateQuery(LikeCommand command) {
        return new LambdaQueryWrapper<LikeRelationState>()
                .eq(LikeRelationState::getUserId, command.userIdLong())
                .eq(LikeRelationState::getTargetType, command.targetType())
                .eq(LikeRelationState::getTargetId, command.targetIdLong());
    }

    /**
     * 实体转回执快照。
     *
     * @param receipt 回执实体
     * @return 回执快照
     */
    private static Receipt toReceipt(LikeCommandReceipt receipt) {
        LikeCommandResultVO result = new LikeCommandResultVO(
                receipt.getRequestId(),
                LikeCommandStatusEnum.valueOf(receipt.getOutcome()),
                receipt.getResultVersion() == null ? null : Long.toString(receipt.getResultVersion()),
                receipt.getResultLiked() == null ? null : receipt.getResultLiked() == 1,
                receipt.getChanged() != null && receipt.getChanged() == 1);
        return new Receipt(receipt.getId(), receipt.getPayloadHash(), result);
    }
}
