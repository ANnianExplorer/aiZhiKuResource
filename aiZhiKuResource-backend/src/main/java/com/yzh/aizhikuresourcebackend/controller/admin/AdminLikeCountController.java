package com.yzh.aizhikuresourcebackend.controller.admin;

import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountReconcileVO;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeCountStatusVO;
import com.yzh.aizhikuresourcebackend.service.LikeCountService;
import com.yzh.aizhikuresourcebackend.service.like.LikeCountScheduler;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端点赞计数维护接口。
 *
 * <p>只暴露状态、手动排水、手动对账三个低风险入口；所有方法都要求系统管理员。
 * 对账是低频维护操作，执行前会先排水，停流后报告可直接用于验收断言。
 *
 * @author yzh
 * @since 2026/11/17
 */
@RestController
@RequestMapping("/admin/like/count")
public class AdminLikeCountController {

    @Resource
    private LikeCountService likeCountService;

    @Resource
    private LikeCountScheduler likeCountScheduler;

    /**
     * 查询实时计数状态：开关、待排水字段数、是否有 WAL。
     *
     * @return 状态快照
     */
    @GetMapping("/status")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<LikeCountStatusVO> getLikeCountStatus() {
        return ResultUtils.success(likeCountService.status());
    }

    /**
     * 手动触发一轮排水。
     *
     * @return true=本轮结束且无遗留 WAL；false=有 WAL 积压或维护锁被占用
     */
    @PostMapping("/drain")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> drainLikeCount() {
        Boolean drained = likeCountScheduler.drainNow();
        return ResultUtils.success(Boolean.TRUE.equals(drained));
    }

    /**
     * 手动全量对账。
     *
     * @return 对账报告；维护锁被占用时返回 BUSY
     */
    @PostMapping("/reconcile")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<LikeCountReconcileVO> reconcileLikeCount() {
        LikeCountReconcileVO report = likeCountScheduler.reconcileNow();
        return ResultUtils.success(report == null ? LikeCountReconcileVO.busy() : report);
    }
}
