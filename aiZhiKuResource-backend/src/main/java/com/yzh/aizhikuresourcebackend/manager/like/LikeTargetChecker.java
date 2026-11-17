package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.utils.LikeCommandValidator;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 点赞写事务内的资源存在性检查。
 *
 * <p>故意绕过 {@code ResourceRouter} 的 Caffeine/布隆缓存：缓存可能比删除/审核
 * 状态更新慢，写决策必须在事务内读主库 {@code isDelete=0} 的事实。
 * {@code FOR SHARE} 让点赞提交与资源删除/转私有的 UPDATE 串行化；按主键定位只锁一行。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class LikeTargetChecker {

    /**
     * 允许拼进 SQL 的表名白名单。
     *
     * <p>⚠️ 表名不能参数绑定，只能来自这个固定集合；业务值（targetId）必须走 {@code ?}。
     */
    private static final Set<String> TABLES = Set.of("picture", "document", "video");

    @Resource
    private JdbcTemplate jdbcTemplate;

    /**
     * 判断资源是否存在且未逻辑删除，并对该行加共享锁。
     *
     * <p>必须在点赞事务内、状态行锁之后调用：锁顺序固定为
     * 回执 → 状态行 → 资源行，避免与删除/审核事务形成反向等待。
     *
     * @param targetType 资源类型（picture/document/video）
     * @param targetId   资源 ID
     * @return true=存在且未删除；false=不存在或已删除
     */
    public boolean exists(String targetType, long targetId) {
        String table = LikeCommandValidator.table(targetType);
        ThrowUtils.throwIf(!TABLES.contains(table), ErrorCode.PARAMS_ERROR, "不支持的资源类型");
        // 表名只来自上面的固定白名单，targetId 走 ? 参数绑定。
        List<Long> rows = jdbcTemplate.queryForList(
                "SELECT id FROM " + table + " WHERE id=? AND isDelete=0 FOR SHARE",
                Long.class, targetId);
        return !rows.isEmpty();
    }
}
