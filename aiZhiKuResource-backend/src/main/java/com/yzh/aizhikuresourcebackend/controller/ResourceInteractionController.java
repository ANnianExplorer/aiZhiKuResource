package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.interaction.*;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.LikeWriteMode;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.InteractionStatusVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCommandResultVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeStateVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikerVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyFavoriteVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.MyLikeVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.like.LikeClientIpResolver;
import com.yzh.aizhikuresourcebackend.service.LikeCommandService;
import com.yzh.aizhikuresourcebackend.service.ResourceInteractionService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.like.LikeMqUnavailableException;
import com.yzh.aizhikuresourcebackend.utils.IpUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 资源互动接口（用户端）
 * 包括：点赞、收藏、查看点赞/收藏列表等
 *
 * @author yzh
 * @since 2026/6/24
 */
@RestController
@RequestMapping("/interaction")
@Slf4j
public class ResourceInteractionController {

    @Resource
    private ResourceInteractionService resourceInteractionService;

    @Resource
    private UserService userService;

    @Resource
    private LikeCommandService likeCommandService;

    @Resource
    private LikeProperties likeProperties;

    @Resource
    private LikeClientIpResolver clientIpResolver;

    @Resource
    private Environment environment;

    /**
     * 点赞/取消点赞
     *
     * @param request     点赞请求参数
     * @param httpRequest HTTP 请求
     * @return 是否点赞成功（true=点赞，false=取消点赞）
     */
    @PostMapping("/like")
    public BaseResponse<Boolean> toggleLike(@RequestBody InteractionLikeRequest request, HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        String ip = clientIpResolver.resolve(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        boolean result = resourceInteractionService.toggleLike(userId, request, ip, userAgent);
        return ResultUtils.success(result);
    }

    /**
     * 提交点赞命令（默认 MySQL 同步路径）。
     *
     * <p>请求体显式携带目标状态与期望版本，服务端不再猜“下一状态”；
     * 同一 body 可安全重试（requestId 幂等）。
     *
     * @param request     点赞命令
     * @param httpRequest 用于提取 IP / User-Agent，写入关系审计字段
     * @return 命令回执；MySQL 路径为终态 APPLIED / CONFLICT / REJECTED
     */
    @PostMapping("/like/commands")
    public BaseResponse<LikeCommandResultVO> submitLikeCommand(
            @RequestBody LikeCommandRequest request, HttpServletRequest httpRequest) {
        return ResultUtils.success(doSubmitLikeCommand(request, httpRequest, LikeWriteMode.MYSQL));
    }

    /**
     * 压测对照入口：MySQL 同步写入（Stage 1 基线）。
     *
     * <p>与 {@code /commands} 完全等价，单独暴露是为了让压测脚本显式标注路径，
     * 避免后续切换默认模式后历史报告口径漂移。
     *
     * @param request     点赞命令
     * @param httpRequest HTTP 请求
     * @return 命令回执
     */
    @PostMapping("/like/commands/mysql")
    public BaseResponse<LikeCommandResultVO> submitLikeCommandMysql(
            @RequestBody LikeCommandRequest request, HttpServletRequest httpRequest) {
        requireComparisonEndpoints();
        return ResultUtils.success(doSubmitLikeCommand(request, httpRequest, LikeWriteMode.MYSQL));
    }

    /**
     * 压测对照入口：Redis 计数路径。
     *
     * <p>只在开启对照入口的 loadtest 环境使用，与正式入口复用命令及回执契约。
     *
     * @param request     点赞命令
     * @param httpRequest HTTP 请求
     * @return 命令回执
     */
    @PostMapping("/like/commands/redis")
    public BaseResponse<LikeCommandResultVO> submitLikeCommandRedis(
            @RequestBody LikeCommandRequest request, HttpServletRequest httpRequest) {
        requireComparisonEndpoints();
        return ResultUtils.success(doSubmitLikeCommand(request, httpRequest, LikeWriteMode.REDIS));
    }

    /**
     * 压测对照入口：MQ 异步路径。
     *
     * <p>只有 Broker 返回 {@code SEND_OK} 才返回 HTTP 202 + ACCEPTED；
     * 发送结果未知返回 200 + UNKNOWN（消息可能已到达，不能当失败）；
     * Broker 不可用返回 503，绝不谎报受理。
     * 调用方必须用 {@code GET /like/commands/{requestId}} 轮询终态。
     *
     * @param request     点赞命令
     * @param httpRequest HTTP 请求
     * @return 202/200 + 受理回执（ACCEPTED / UNKNOWN），或 503 不可用
     */
    @PostMapping("/like/commands/mq")
    public ResponseEntity<BaseResponse<LikeCommandResultVO>> submitLikeCommandMq(
            @RequestBody LikeCommandRequest request, HttpServletRequest httpRequest) {
        requireComparisonEndpoints();
        try {
            LikeCommandResultVO result = doSubmitLikeCommand(request, httpRequest, LikeWriteMode.MQ);
            HttpStatus httpStatus = result != null
                    && result.status() == LikeCommandStatusEnum.ACCEPTED
                    ? HttpStatus.ACCEPTED : HttpStatus.OK;
            return ResponseEntity.status(httpStatus).body(ResultUtils.success(result));
        } catch (LikeMqUnavailableException e) {
            // 503 是入口不可用，不是业务失败：压测脚本据此区分“未受理”和“被限流/冲突”。
            log.warn("点赞 MQ 入口不可用: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ResultUtils.error(ErrorCode.OPERATION_ERROR, e.getMessage()));
        }
    }

    /** 对照入口同时要求环境和显式开关，避免生产误开。 */
    private void requireComparisonEndpoints() {
        ThrowUtils.throwIf(!likeProperties.isComparisonEndpointsEnabled()
                        || !environment.acceptsProfiles(Profiles.of("loadtest")),
                ErrorCode.NOT_FOUND_ERROR, "点赞对照入口未开放");
    }

    /**
     * 查询自己提交过的点赞命令回执；查不到返回 UNKNOWN，不表示未受理。
     *
     * @param requestId 客户端生成的命令 ID
     * @return 回执；未找到时 status=UNKNOWN
     */
    @GetMapping("/like/commands/{requestId}")
    public BaseResponse<LikeCommandResultVO> getLikeCommandResult(@PathVariable String requestId) {
        Long userId = UserContext.getUserId();
        return ResultUtils.success(likeCommandService.findResult(userId, requestId));
    }

    /**
     * 查询当前用户对资源的点赞状态、版本和计数。
     *
     * @param targetType 资源类型（picture / document / video）
     * @param targetId   资源 ID（字符串 BIGINT）
     * @return 状态快照
     */
    @GetMapping("/like/state")
    public BaseResponse<LikeStateVO> getLikeState(@RequestParam String targetType,
                                                  @RequestParam String targetId,
                                                  @RequestParam(defaultValue = "false")
                                                  boolean freshCount) {
        Long userId = UserContext.getUserId();
        LikeStateVO state = freshCount
                ? likeCommandService.findState(userId, targetType, targetId, true)
                : likeCommandService.findState(userId, targetType, targetId);
        return ResultUtils.success(state);
    }

    /**
     * 三个对照入口共用的参数提取与校验，避免复制粘贴导致 IP/UA 口径不一致。
     *
     * @param request     点赞命令
     * @param httpRequest HTTP 请求
     * @param mode        写入模式
     * @return 命令回执
     */
    private LikeCommandResultVO doSubmitLikeCommand(LikeCommandRequest request,
                                                    HttpServletRequest httpRequest,
                                                    LikeWriteMode mode) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        // 点赞使用容器识别的地址，代理头由配置的受信任网关处理。
        String ip = clientIpResolver.resolve(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        return likeCommandService.submit(userId, request, mode, ip, userAgent);
    }

    /**
     * 收藏/取消收藏
     *
     * @param request     收藏请求参数
     * @param httpRequest HTTP 请求
     * @return 是否收藏成功（true=收藏，false=取消收藏）
     */
    @PostMapping("/favorite")
    public BaseResponse<Boolean> toggleFavorite(@RequestBody InteractionFavoriteRequest request,
                                                HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        String ip = IpUtils.getClientIp(httpRequest);
        String userAgent = httpRequest.getHeader("User-Agent");
        boolean result = resourceInteractionService.toggleFavorite(userId, request, ip, userAgent);
        return ResultUtils.success(result);
    }

    /**
     * 查询当前用户对某资源的互动状态（是否点赞/收藏，以及总数）
     *
     * @param targetType 资源类型
     * @param targetId   资源ID
     * @param httpRequest HTTP 请求
     * @return 互动状态信息
     */
    @GetMapping("/status")
    public BaseResponse<InteractionStatusVO> getStatus(@RequestParam String targetType,
                                                        @RequestParam Long targetId,
                                                        HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(targetType == null || targetId == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        InteractionStatusRequest request = new InteractionStatusRequest();
        request.setTargetType(targetType);
        request.setTargetId(targetId);
        InteractionStatusVO statusVO = resourceInteractionService.getStatus(userId, request);
        return ResultUtils.success(statusVO);
    }

    /**
     * 我的点赞历史（分页）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 点赞历史列表
     */
    @PostMapping("/my/likes")
    public BaseResponse<Page<MyLikeVO>> getMyLikes(@RequestBody MyLikeQueryRequest request,
                                                    HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<MyLikeVO> page = resourceInteractionService.getMyLikes(userId, request);
        return ResultUtils.success(page);
    }

    /**
     * 我的收藏列表（分页）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 收藏列表
     */
    @PostMapping("/my/favorites")
    public BaseResponse<Page<MyFavoriteVO>> getMyFavorites(@RequestBody MyFavoriteQueryRequest request,
                                                            HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<MyFavoriteVO> page = resourceInteractionService.getMyFavorites(userId, request);
        return ResultUtils.success(page);
    }

    /**
     * 查看谁赞了某资源（分页，仅资源作者可查看）
     *
     * @param request     查询请求参数
     * @param httpRequest HTTP 请求
     * @return 点赞用户列表
     */
    @PostMapping("/likers")
    public BaseResponse<Page<LikerVO>> getLikers(@RequestBody LikerQueryRequest request,
                                                  HttpServletRequest httpRequest) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Page<LikerVO> page = resourceInteractionService.getLikers(userId, request);
        return ResultUtils.success(page);
    }
}
