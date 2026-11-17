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

/**
 * 点赞命令的事务裁决核心。
 *
 * <p>三条写路径最终都调用 {@link #apply(LikeCommand, String, String)}；
 * 三路对照只改变计数落点，不复制这里的幂等/版本规则。
 *
 * <p>锁顺序固定为：回执唯一键 → 状态行初始化（仅首次）→ 资源行（FOR SHARE）
 * → 状态行版本 CAS → 关系 → 计数。所有写事务共用同一顺序，因此不存在锁环；
 * 新增写操作必须追加在计数之后。
 *
 * <p>并发裁决使用乐观版本 CAS（{@code UPDATE ... WHERE version=?}），而非
 * {@code SELECT ... FOR UPDATE}：后者在“并发首写同一状态行”时会出现
 * 共享锁升级排他锁（S→X）的死锁，CAS 只在单条语句内持锁，失败方直接转 CONFLICT。
 *
 * <p>同步入口和后续 MQ 消费共用同一规则：回执幂等 → 状态读取 → 资源资格 → 期望版本 → CAS。
 * 同一状态的新命令也推进版本，作为迟到命令的乱序屏障；只有 changed=true 才改计数。
 * 不直接操作 Redis/发消息，事务外副作用由调用方在提交后处理。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Service
public class LikeApplyService {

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
        return apply(command, ip, userAgent, true);
    }

    /**
     * 在单事务内裁决一条点赞命令，并决定计数是否落在 MySQL。
     *
     * @param command       已通过格式校验的不可变命令
     * @param ip            客户端 IP，仅审计
     * @param userAgent     客户端 UA，仅审计
     * @param updateDbCount true=事务内累加 {@code resource_like_count}（MySQL 模式）；
     *                      false=只写关系/状态/回执，计数由调用方在提交后写 Redis delta
     * @return 命令终态；调用方必须按 status 分支处理，不能只看 changed
     */
    @Transactional(isolation = Isolation.READ_COMMITTED, timeout = 5, rollbackFor = Exception.class)
    public LikeCommandResultVO apply(LikeCommand command, String ip, String userAgent,
                                     boolean updateDbCount) {
        command.validate();

        // ── 1. 回执闸门 ────────────────────────────────────────────────
        // 先查后插：绝大多数重放请求在这里直接返回，不触碰状态行。
        LikeStore.Receipt existing = store.findReceipt(command.userIdLong(), command.requestId());
        if (existing != null) {
            return existing.hash().equals(command.hash())
                    ? existing.result()
                    : LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.KEY_REUSED);
        }

        // 占坑 PROCESSING；并发同 requestId 只有一个能插入，另一个回读既有回执。
        LikeStore.Receipt receipt = store.insertProcessingReceipt(command);
        if (!receipt.hash().equals(command.hash())) {
            return LikeCommandResultVO.pending(command.requestId(), LikeCommandStatusEnum.KEY_REUSED);
        }
        if (receipt.result().status() != LikeCommandStatusEnum.PROCESSING) {
            // 并发的另一事务已经完成裁决：直接复用它的终态，不重复改关系/计数。
            return receipt.result();
        }

        // ── 2. 状态读取 / 惰性初始化 ───────────────────────────────────
        // 只读当前版本，不长期持锁；并发串行化交给第 5 步的版本 CAS。
        LikeStore.Relation state = store.readOrInitState(command);

        // ── 3. 资源资格 ────────────────────────────────────────────────
        // 资源不存在/已删除时直接拒绝；关系和计数都不动。
        if (!targetChecker.exists(command.targetType(), command.targetIdLong())) {
            LikeCommandResultVO rejected = new LikeCommandResultVO(command.requestId(),
                    LikeCommandStatusEnum.REJECTED, Long.toString(state.version()),
                    state.liked(), false);
            store.finishReceipt(receipt.id(), rejected);
            return rejected;
        }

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
                // Redis 模式必须在写关系之前初始化检查点：否则 base 回源会把本次
                // 关系变更算进 base，提交后再叠 delta 就重复计数。
                store.ensureCount(command.targetType(), command.targetIdLong());
            }
            store.writeRelation(command, nextLiked, ip, userAgent);
            if (updateDbCount) {
                store.addCount(command.targetType(), command.targetIdLong(), nextLiked ? 1 : -1);
            }
        }

        LikeCommandResultVO applied = new LikeCommandResultVO(command.requestId(),
                LikeCommandStatusEnum.APPLIED, Long.toString(nextVersion), nextLiked, changed);
        store.finishReceipt(receipt.id(), applied);
        return applied;
    }
}
