package com.yzh.aizhikuresourcebackend.manager.like;

import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.SpaceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UserEnums;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import com.yzh.aizhikuresourcebackend.utils.LikeCommandValidator;
import jakarta.annotation.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 根据主库的资源、账号和空间数据判断点赞权限。
 *
 * <p>公开资源在一次主键查询内完成判断。写入时对资源使用共享锁，使裁决与资源删除、
 * 审核和可见性更新串行化；空间成员与共享记录按查询时已提交的状态判断。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Component
public class LikeTargetChecker {

    @Resource
    private JdbcTemplate jdbcTemplate;

    @Resource
    private ResourceSpaceApplyMapper resourceSpaceApplyMapper;

    /**
     * 判断当前用户能否查看资源的点赞状态或提交点赞命令。
     *
     * @param userId     当前用户 ID，由 HTTP 登录态或持久化命令提供
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param lockTarget 是否在写事务内锁定资源行
     * @return 资源有效且当前用户有访问权限
     */
    public boolean canInteract(long userId, String targetType, long targetId, boolean lockTarget) {
        TargetAccess target = findTarget(userId, targetType, targetId, lockTarget);
        return target != null && canView(userId, targetType, targetId, target);
    }

    /**
     * 点赞用户列表沿用资源作者限定，同时按当前权限复核资源可见性。
     */
    public boolean canViewLikers(long userId, String targetType, long targetId) {
        TargetAccess target = findTarget(userId, targetType, targetId, false);
        return target != null && target.ownerId() == userId && canView(userId, targetType, targetId, target);
    }

    private TargetAccess findTarget(long userId, String targetType, long targetId, boolean lockTarget) {
        // 表名由校验器的固定分支返回，业务值全部使用参数绑定。
        String table = LikeCommandValidator.table(targetType);
        String sql = "SELECT r.userId, r.spaceId, r.reviewStatus, r.visibility, u.userRole "
                + "FROM " + table + " r JOIN user u ON u.id=? AND u.isDelete=0 AND u.userRole<>? "
                + "WHERE r.id=? AND r.isDelete=0";
        if (lockTarget) {
            sql += " FOR SHARE OF r";
        }
        return jdbcTemplate.query(sql, (rs, rowNum) -> new TargetAccess(
                        rs.getLong("userId"), rs.getObject("spaceId", Long.class),
                        rs.getObject("reviewStatus", Integer.class), rs.getString("visibility"),
                        UserEnums.ADMIN.getValue().equals(rs.getString("userRole"))),
                userId, UserEnums.BAN.getValue(), targetId).stream().findFirst().orElse(null);
    }

    private boolean canView(long userId, String targetType, long targetId, TargetAccess target) {
        if (ReviewService.isResourcePublic(target.reviewStatus(), target.visibility(), target.spaceId())) {
            return true;
        }
        boolean ownerOrAdmin = target.ownerId() == userId || target.admin();
        boolean privateVisibility = ResourceVisibilityEnum.PRIVATE.getValue().equals(target.visibility());

        // private 不允许通过“源空间成员”扩散；但已批准跨空间共享的目标空间成员仍可访问。
        if (privateVisibility && ownerOrAdmin) {
            return true;
        }
        if (target.spaceId() == null) {
            return ownerOrAdmin;
        }

        if (!privateVisibility) {
            // 私有空间按空间所有者裁决，团队空间沿用现有角色权限配置。
            List<SpaceAccess> source = jdbcTemplate.query("""
                    SELECT s.userId, s.spaceType, m.spaceRole FROM space s
                    LEFT JOIN space_user m ON m.spaceId=s.id AND m.userId=?
                    WHERE s.id=? AND s.isDelete=0
                    """, (rs, rowNum) -> new SpaceAccess(rs.getLong("userId"),
                            rs.getInt("spaceType"), rs.getString("spaceRole")), userId, target.spaceId());
            for (SpaceAccess space : source) {
                if (space.type() == SpaceTypeEnum.PRIVATE.getValue() && ownerOrAdmin) {
                    return true;
                }
                if (space.type() == SpaceTypeEnum.TEAM.getValue() && hasViewPermission(space.role())) {
                    return true;
                }
            }
        }

        // 一次查询取得获批目标空间的角色，避免按共享记录逐个查成员。
        List<String> sharedRoles = resourceSpaceApplyMapper.selectSharedTeamRoles(
                targetType, targetId, target.spaceId(), userId,
                SpaceTypeEnum.TEAM.getValue(), WorkFlowActionTypeEnum.APPROVE.getValue());
        return sharedRoles.stream().anyMatch(LikeTargetChecker::hasViewPermission);
    }

    private static boolean hasViewPermission(String role) {
        return SpaceUserAuthManager.permissionsForRole(role).contains(SpaceUserPermissionConstant.RESOURCE_VIEW);
    }

    private record TargetAccess(long ownerId, Long spaceId, Integer reviewStatus,
                                String visibility, boolean admin) {
    }

    private record SpaceAccess(long ownerId, int type, String role) {
    }
}
