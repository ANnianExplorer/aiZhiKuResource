package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import com.yzh.aizhikuresourcebackend.domain.enums.LikeCommandStatusEnum;

/**
 * 点赞命令回执。
 *
 * <p>版本以字符串传输。未完成裁决或拒绝访问时，版本和点赞状态可以为空。
 * 调用方按 status 处理终态，只有 changed=true 才执行关联的计数维护。
 *
 * @param requestId     原命令的请求号
 * @param status        命令当前状态
 * @param resultVersion 裁决返回的关系版本
 * @param resultLiked   裁决返回的点赞状态
 * @param changed       本次调用是否真正改变了关系：首次生效为 true；
 *                      同态命令、HTTP 重试、MQ 重复投递的重放均为 false。
 *                      提交后副作用（Redis delta）只应在 changed=true 时执行一次。
 * @author yzh
 * @since 2026/11/17
 */
public record LikeCommandResultVO(String requestId, LikeCommandStatusEnum status,
                                  String resultVersion, Boolean resultLiked, boolean changed) {

    /**
     * 构造尚无关系裁决结果的回执。
     *
     * @param requestId 请求号
     * @param status    当前命令状态
     * @return 回执
     */
    public static LikeCommandResultVO pending(String requestId, LikeCommandStatusEnum status) {
        return new LikeCommandResultVO(requestId, status, null, null, false);
    }
}
