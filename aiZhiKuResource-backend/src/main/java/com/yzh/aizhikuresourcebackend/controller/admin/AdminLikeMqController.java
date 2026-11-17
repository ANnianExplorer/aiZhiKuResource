package com.yzh.aizhikuresourcebackend.controller.admin;

import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.LikeProperties;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.vo.interaction.LikeMqStatusVO;
import com.yzh.aizhikuresourcebackend.manager.mq.LikeMqHealthSampler;
import jakarta.annotation.Resource;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 管理端点赞 MQ 运维接口。
 *
 * <p>健康采样可以被 {@code like.mq.monitor-enabled=false} 关闭；
 * 控制器仍然存在，此时返回“未采样”快照，避免管理页因 Bean 缺失直接 500。
 *
 * @author yzh
 * @since 2026/11/17
 */
@RestController
@RequestMapping("/admin/like/mq")
public class AdminLikeMqController {

    @Resource
    private LikeProperties properties;

    @Resource
    private ObjectProvider<LikeMqHealthSampler> samplerProvider;

    /**
     * 查询消费组健康与积压。
     *
     * @return 状态快照；采样关闭时 online/healthy=false、sampledAt=0
     */
    @GetMapping("/status")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<LikeMqStatusVO> getLikeMqStatus() {
        LikeMqHealthSampler sampler = samplerProvider.getIfAvailable();
        if (sampler != null) {
            return ResultUtils.success(sampler.status());
        }
        LikeProperties.Mq mq = properties.getMq();
        return ResultUtils.success(new LikeMqStatusVO(
                mq.isEnabled(), mq.isConsumerEnabled(), mq.isMonitorEnabled(),
                mq.getTopic(), mq.getConsumerGroup(), false, false,
                0L, 0L, mq.getMaxLag(), 0L));
    }
}
