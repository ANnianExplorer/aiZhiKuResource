package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;

/**
 * 点赞命令回执。
 *
 * <p>与请求体保持同一套字符串契约：{@code resultVersion} 可能为 null
 * （命令尚未落库），{@code resultLiked} 是命令生效后的目标状态。
 * {@code changed=false} 表示命令与当前状态一致（同态幂等），调用方
 * 不应据此扣减/增加本地计数。
 *
 * @param requestId     原命令的请求号
 * @param status        终态；ACCEPTED/PROCESSING/UNKNOWN 表示尚未落库
 * @param resultVersion 生效后的关系版本；未落库时为 null
 * @param resultLiked   生效后的目标状态；未落库时为 null
 * @param changed       本次调用是否真正改变了关系：首次生效为 true；
 *                      同态命令、HTTP 重试、MQ 重复投递的重放均为 false。
 *                      提交后副作用（Redis delta）只应在 changed=true 时执行一次。
 * @author yzh
 * @since 2026/11/17
 */
public record LikeCommandResultVO(String requestId, LikeCommandStatusEnum status,
                                  String resultVersion, Boolean resultLiked, boolean changed) {

    /**
     * 构造“尚未落库/未知”的回执。
     *
     * @param requestId 请求号
     * @param status    非终态
     * @return 回执
     */
    public static LikeCommandResultVO pending(String requestId, LikeCommandStatusEnum status) {
        return new LikeCommandResultVO(requestId, status, null, null, false);
    }
}
