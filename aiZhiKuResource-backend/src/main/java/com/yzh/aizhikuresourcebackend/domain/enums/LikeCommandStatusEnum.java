package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 点赞命令终态枚举。
 *
 * <p>用于描述一条命令从受理到落库的生命周期。同步路径直接返回
 * {@link #APPLIED} / {@link #CONFLICT} / {@link #REJECTED}；
 * 异步路径先返回 {@link #ACCEPTED}，调用方通过回执查询拿到最终状态。
 * 枚举名会原样序列化给前端，新增值必须同步前端常量。
 *
 * @author yzh
 * @since 2026/11/17
 */
@Getter
public enum LikeCommandStatusEnum {

    /**
     * 事务内处理中；仅出现在回执的中间态，不会作为 HTTP 返回值给普通客户端。
     */
    PROCESSING("事务内处理中"),

    /**
     * MQ 已确认受理，尚未落库；调用方必须轮询回执。
     */
    ACCEPTED("消息已受理"),

    /**
     * 结果待确认；回执不存在或尚未写入，不代表未受理。
     */
    UNKNOWN("结果待确认"),

    /**
     * 命令已生效（可能 changed=false，表示与当前状态一致）。
     */
    APPLIED("已生效"),

    /**
     * expectedVersion 与当前版本不一致；调用方应重新读取状态后重试。
     */
    CONFLICT("版本冲突"),

    /**
     * 目标资源不可用（不存在或已删除），关系和计数均未改变。
     */
    REJECTED("资源不可用"),

    /**
     * requestId 已绑定另一条载荷不同的命令；绝对不能复用回执。
     */
    KEY_REUSED("请求号已绑定其他命令");

    private final String text;

    LikeCommandStatusEnum(String text) {
        this.text = text;
    }
}
