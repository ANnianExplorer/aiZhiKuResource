package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.like.LikeStore;
import com.yzh.aizhikuresourcebackend.manager.like.LikeTargetChecker;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * 点赞命令的事务裁决核心。
 *
 * <p>三条写路径最终都调用 {@link #apply(LikeCommand, String, String)}；
 * MQ 消费者调用 {@link #applyBatch(List, String, String, boolean)}，
 * 三路对照只改变计数落点，不复制这里的幂等/版本规则。
 *
 * <p>锁顺序固定为：回执唯一键 → 资源行（FOR SHARE）→ 状态行初始化及版本 CAS
 * → 关系 → 计数。批量裁决前按
 * {@code (targetType, targetId, userId, requestId)} 排序，保证不同消费线程
 * 对重叠目标使用同一加锁顺序。新增写操作必须追加在计数之后。
 *
 * <p>并发裁决使用乐观版本 CAS（{@code UPDATE ... WHERE version=?}），而非
 * {@code SELECT ... FOR UPDATE}：后者在“并发首写同一状态行”时会出现
 * 共享锁升级排他锁（S→X）的死锁，CAS 只在单条语句内持锁，失败方直接转 CONFLICT。
 *
 * <p>同步入口和 MQ 消费共用同一规则：回执幂等 → 状态读取 → 资源资格 → 期望版本 → CAS。
 * 同一状态的新命令也推进版本，作为迟到命令的乱序屏障；只有 changed=true 才改计数。
 * 不直接操作 Redis/发消息，事务外副作用由调用方在提交后处理。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Service
public class LikeApplyService {

    /**
     * 批量裁决的固定加锁顺序。
     *
     * <p>只要求“所有批次一致”，不要求数值语义；用字符串比较可以避免
     * 非法数字导致的排序异常，也避免在事务开始前解析 ID。
     */
    private static final Comparator<IndexedCommand> LOCK_ORDER =
            Comparator.comparing((IndexedCommand item) -> item.command().targetType())
                    .thenComparing(item -> item.command().targetId())
                    .thenComparing(item -> item.command().userId())
                    .thenComparing(item -> item.command().requestId());

    @Resource
    private LikeStore store;

    @Resource
    private LikeTargetChecker targetChecker;

    /**
     * 在单事务内裁决一条点赞命令。
     *
     * <p>事务隔离级别必须是 READ_COMMITTED：重复 requestId 的并发回读要能看到
     * 另一个事务刚提交的回执；默认 REPEATABLE_READ 的旧快照会让幂等判断失效。
     *
     * @param command   已通过格式校验的不可变命令
     * @param ip        客户端 IP，仅审计
     * @param userAgent 客户端 UA，仅审计
     * @return 命令终态；调用方必须按 status 分支处理，不能只看 changed
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5, rollbackFor = Exception.class)
    public LikeCommandResultVO apply(LikeCommand command, String ip, String userAgent) {
        // Stage 1/MySQL 模式的默认语义：计数与关系在同一事务内更新。
        return applyInternal(command, ip, userAgent, true, false);
    }

    /**
     * 在单事务内裁决一条点赞命令，并决定计数是否落在 MySQL。
     *
     * @param command       已通过格式校验的不可变命令
     * @param ip            客户端 IP，仅审计
     * @param userAgent     客户端 UA，仅审计
     * @param updateDbCount true=事务内累加 {@code resource_like_count}（MySQL 模式）；
     *                      false=只写关系/状态/回执，计数由调用方在提交后处理
     * @return 命令终态；调用方必须按 status 分支处理，不能只看 changed
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5, rollbackFor = Exception.class)
    public LikeCommandResultVO apply(LikeCommand command, String ip, String userAgent,
                                     boolean updateDbCount) {
        return applyInternal(command, ip, userAgent, updateDbCount, false);
    }

    /**
     * 在单事务内裁决一条点赞命令，并区分旧 Redis 增量与 Phase B1 批量事件。
     *
     * @param command       已通过格式校验的不可变命令
     * @param ip            客户端 IP，仅审计
     * @param userAgent     客户端 UA，仅审计
     * @param updateDbCount true=事务内累加 {@code resource_like_count}
     * @param batchCount    true=回执 countPending 由批量 worker 应用
     * @return 命令终态
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5, rollbackFor = Exception.class)
    public LikeCommandResultVO apply(LikeCommand command, String ip, String userAgent,
                                     boolean updateDbCount, boolean batchCount) {
        return applyInternal(command, ip, userAgent, updateDbCount, batchCount);
    }

    /**
     * 在单事务内批量裁决一组 MQ 命令。
     *
     * <p>整批共享一个事务：任何一条数据库异常都会整批回滚并让消费者重投；
     * CONFLICT / REJECTED / KEY_REUSED 是正常业务结果，写入回执后继续处理下一条。
     *
     * <p>排序只改变执行顺序，不改变返回顺序：结果按原消息顺序回填，
     * 消费者才能用 {@code results.get(i)} 对应 {@code commands.get(i)}。
     *
     * <p>事务超时设为 10 秒（单条命令仍是 5 秒）：32 条命令串行裁决时，
     * 单命令超时会把整批误杀，重投又可能重复持锁。
     *
     * @param commands      已通过格式校验的命令列表，允许空
     * @param ip            客户端 IP，仅审计；MQ 消费固定为 null
     * @param userAgent     客户端 UA，仅审计；MQ 消费固定为 null
     * @param updateDbCount true=事务内写 MySQL 计数（实时计数关闭时的回退）
     * @return 与入参同序的终态列表
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10, rollbackFor = Exception.class)
    public List<LikeCommandResultVO> applyBatch(List<LikeCommand> commands, String ip,
                                                String userAgent, boolean updateDbCount) {
        return applyBatch(commands, ip, userAgent, updateDbCount, false);
    }

    /**
     * 在单事务内批量裁决一组 MQ 命令，并区分旧 Redis 增量与 Phase B1 批量事件。
     *
     * @param commands      已通过格式校验的命令列表，允许空
     * @param ip            客户端 IP，仅审计
     * @param userAgent     客户端 UA，仅审计
     * @param updateDbCount true=事务内写 MySQL 计数
     * @param batchCount    true=回执 countPending 由批量 worker 应用
     * @return 与入参同序的终态列表
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 10, rollbackFor = Exception.class)
    public List<LikeCommandResultVO> applyBatch(List<LikeCommand> commands, String ip,
                                                String userAgent, boolean updateDbCount,
                                                boolean batchCount) {
        if (commands == null || commands.isEmpty()) {
            return List.of();
        }
        // 先把非法命令挡在事务外：消费者已校验，这里是防止其他调用方绕过校验后
        // 让整批反复重投。非法命令应在上游被 sendMessageBack，而不是进入本方法。
        commands.forEach(LikeCommand::validate);

        List<IndexedCommand> ordered = new ArrayList<>(commands.size());
        for (int i = 0; i < commands.size(); i++) {
            ordered.add(new IndexedCommand(i, commands.get(i)));
        }
        ordered.sort(LOCK_ORDER);

        LikeCommandResultVO[] results = new LikeCommandResultVO[commands.size()];
        for (IndexedCommand item : ordered) {
            results[item.index()] = applyInternal(item.command(), ip, userAgent,
                    updateDbCount, batchCount);
        }
        return Arrays.asList(results);
    }

    /**
     * 单条命令的实际裁决逻辑；调用方必须已经处于事务中。
     *
     * @param command       已通过格式校验的命令
     * @param ip            IP，仅审计
     * @param userAgent     UA，仅审计
     * @param updateDbCount 是否在事务内写 MySQL 计数
     * @return 命令终态
     */
    private LikeCommandResultVO applyInternal(LikeCommand command, String ip, String userAgent,
                                              boolean updateDbCount, boolean batchCount) {
        command.validate();

        // ── 1. 回执闸门 ────────────────────────────────────────────────
        // 先查后插：绝大多数重放请求在这里直接返回，不触碰状态行。
        LikeStore.Receipt existing = store.findReceipt(command.userIdLong(), command.requestId());
        if (existing != null) {
            return existing.hash().equals(command.hash())
                    ? replay(existing.result())
                    : LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.KEY_REUSED);
        }

        // 占坑 PROCESSING；并发同 requestId 只有一个能插入，另一个回读既有回执。
        LikeStore.Receipt receipt = store.insertProcessingReceipt(command);
        if (!receipt.hash().equals(command.hash())) {
            return LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.KEY_REUSED);
        }
        if (receipt.result().status() != LikeCommandStatusEnum.PROCESSING) {
            // 并发的另一事务已经完成裁决：直接复用它的终态，不重复改关系/计数。
            return replay(receipt.result());
        }

        // ── 2. 资源资格 ────────────────────────────────────────────────
        // 权限通过后再加载状态，拒绝请求不初始化状态或返回历史版本。
        if (!targetChecker.canInteract(command.userIdLong(), command.targetType(), command.targetIdLong(), true)) {
            LikeCommandResultVO rejected = new LikeCommandResultVO(
                    command.requestId(), LikeCommandStatusEnum.REJECTED, null, null, false);
            store.finishReceipt(receipt.id(), rejected);
            return rejected;
        }

        // ── 3. 状态读取 / 惰性初始化 ────────────────────────────────────
        LikeStore.Relation state = store.readOrInitState(command);

        // ── 4. 版本裁决 ────────────────────────────────────────────────
        long expected = command.expectedVersionLong();
        if (expected != state.version()) {
            LikeCommandResultVO conflict = new LikeCommandResultVO(command.requestId(),
                    LikeCommandStatusEnum.CONFLICT, Long.toString(state.version()),
                    state.liked(), false);
            store.finishReceipt(receipt.id(), conflict);
            return conflict;
        }

        // 最后一道溢出保护：版本是迟到命令屏障，溢出会让后续比较全部失真。
        ThrowUtils.throwIf(state.version() == Long.MAX_VALUE,
                ErrorCode.PARAMS_ERROR, "版本已达上限");

        // ── 5. 版本 CAS + 生效 ─────────────────────────────────────────
        boolean nextLiked = command.liked();
        boolean changed = state.liked() != nextLiked;
        long nextVersion = state.version() + 1;

        // 先抢版本再动副作用：CAS 失败说明读与写之间已有并发命令推进版本，
        // 此时本事务什么都没改，直接回读最新状态转 CONFLICT，不产生脏计数。
        if (!store.advanceState(command, nextLiked, state.version())) {
            LikeStore.Relation latest = store.relation(command.userIdLong(),
                    command.targetType(), command.targetIdLong());
            LikeCommandResultVO conflict = new LikeCommandResultVO(command.requestId(),
                    LikeCommandStatusEnum.CONFLICT, Long.toString(latest.version()),
                    latest.liked(), false);
            store.finishReceipt(receipt.id(), conflict);
            return conflict;
        }

        if (changed) {
            // 只有真正改变状态才动关系和计数；同态命令只推进版本。
            if (!updateDbCount) {
                // 事务内未写检查点时，必须在写关系之前建立基线；批量模式还要
                // 拒绝“已有待计数事件却缺检查点”的不一致状态，否则会双计。
                if (batchCount) {
                    store.ensureBatchCount(command.targetType(), command.targetIdLong());
                } else {
                    store.ensureCount(command.targetType(), command.targetIdLong());
                }
            }
            store.writeRelation(command, nextLiked, ip, userAgent);
            if (updateDbCount) {
                store.addCount(command.targetType(), command.targetIdLong(), nextLiked ? 1 : -1);
            }
        }

        LikeCommandResultVO applied = new LikeCommandResultVO(command.requestId(),
                LikeCommandStatusEnum.APPLIED, Long.toString(nextVersion), nextLiked, changed);
        // 只有“未写检查点 + 批量模式”才生成待计数事件；旧 Redis 模式仍走提交后 delta。
        store.finishReceipt(receipt.id(), applied, changed && !updateDbCount && batchCount);
        return applied;
    }

    /**
     * 把历史回执转换为“本次调用未改变状态”的副本。
     *
     * <p>回执表保存的是首次裁决的 {@code changed}，用于审计；但重放（HTTP 重试或
     * MQ 至少一次投递）不能再触发提交后副作用。否则调用方看到 changed=true
     * 会再次追加 Redis delta，造成计数重复。
     *
     * @param stored 回执表中的终态
     * @return changed=false 的副本
     */
    private LikeCommandResultVO replay(LikeCommandResultVO stored) {
        return new LikeCommandResultVO(stored.requestId(), stored.status(),
                stored.resultVersion(), stored.resultLiked(), false);
    }

    /**
     * 带原始下标的命令，用于排序后按原序回填结果。
     *
     * @param index   原始位置
     * @param command 命令
     */
    private record IndexedCommand(int index, LikeCommand command) {
    }
}
