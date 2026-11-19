package com.yzh.aizhikuresourcebackend.service.like;

import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.event.LikeCommand;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;

/**
 * Redis 实时计数写入策略（Stage 3）。
 *
 * <p>复用 {@link LikeApplyService} 的回执/版本/关系事务，只把计数落点从
 * 事务内 MySQL 改成提交后的 Redis delta：
 * <ul>
 *   <li>{@code like.count.enabled=true}：事务内不写 {@code resource_like_count}，
 *       提交后由命令服务追加 delta；</li>
 *   <li>{@code like.count.enabled=false}：回退为事务内 MySQL 计数，
 *       与 Stage 1 行为一致，便于一键回滚。</li>
 * </ul>
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class RedisLikeWriteStrategy implements LikeWriteStrategy {

    @Resource
    private LikeApplyService likeApplyService;

    @Resource
    private LikeProperties properties;

    @Override
    public LikeWriteMode supportMode() {
        return LikeWriteMode.REDIS;
    }

    @Override
    public LikeCommandResultVO submit(LikeCommand command, String ip, String userAgent) {
        // 批量模式：事务内不写检查点，由 countPending worker 应用。
        // 旧实时计数模式：count.enabled 关闭时才回退事务内 MySQL 累加。
        boolean batch = properties.getCount().isBatchEnabled();
        boolean updateDbCount = !batch && !properties.getCount().isEnabled();
        return likeApplyService.apply(command, ip, userAgent, updateDbCount, batch);
    }
}
