package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.dto.interaction.LikeCommandRequest;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeStateVO;

/**
 * 点赞命令服务：HTTP 入口的唯一业务门面。
 *
 * <p>同步/异步差异由 {@link LikeWriteMode} 选择，控制器不直接依赖策略实现。
 * 幂等、版本、回执规则下沉到 {@code LikeApplyService}，本接口只负责路由和读适配。
 *
 * @author yzh
 * @since 2026/11/17
 */
public interface LikeCommandService {

    /**
     * 提交一条点赞命令。
     *
     * @param userId    当前登录用户
     * @param request   HTTP 请求体
     * @param mode      写入模式：mysql/redis/mq
     * @param ip        客户端 IP，仅审计
     * @param userAgent 客户端 UA，仅审计
     * @return 命令结果；mq 模式返回 ACCEPTED
     */
    LikeCommandResultVO submit(long userId, LikeCommandRequest request, LikeWriteMode mode,
                               String ip, String userAgent);

    /**
     * 查询自己提交过的命令回执。
     *
     * @param userId    当前登录用户
     * @param requestId 客户端生成的规范 UUID
     * @return 回执；查不到返回 UNKNOWN，不表示未受理
     */
    LikeCommandResultVO findResult(long userId, String requestId);

    /**
     * 查询当前用户对资源的点赞状态、版本和计数。
     *
     * @param userId     当前登录用户
     * @param targetType 资源类型（picture/document/video）
     * @param targetId   资源 ID 字符串
     * @return 状态快照
     */
    LikeStateVO findState(long userId, String targetType, String targetId);

    /**
     * 查询点赞状态；freshCount=true 时跳过有效计数缓存，强制主库快照。
     *
     * @param userId     当前登录用户
     * @param targetType 资源类型
     * @param targetId   资源 ID 字符串
     * @param freshCount 是否绕过计数缓存
     * @return 状态快照
     */
    default LikeStateVO findState(long userId, String targetType, String targetId,
                                  boolean freshCount) {
        return findState(userId, targetType, targetId);
    }

    /**
     * 旧 toggle 适配：读当前状态，生成新 requestId，以相反目标状态提交。
     *
     * <p>旧 HTTP 重试仍是“再翻转一次”，不是幂等协议；Stage 4 前端切到新命令 API 后，
     * 这个入口只做兼容。
     *
     * @param userId     当前登录用户
     * @param targetType 资源类型
     * @param targetId   资源 ID
     * @param ip         客户端 IP，仅审计
     * @param userAgent  客户端 UA，仅审计
     * @return 命令结果
     */
    LikeCommandResultVO toggleSync(long userId, String targetType, long targetId,
                                   String ip, String userAgent);
}
