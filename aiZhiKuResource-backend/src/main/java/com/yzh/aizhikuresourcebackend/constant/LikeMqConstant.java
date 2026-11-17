package com.yzh.aizhikuresourcebackend.constant;

/**
 * 点赞消息协议常量。
 *
 * <p>Topic / Group 属于持久协议：改名等于换一条队列，历史消息和消费位点不会跟随。
 * v1 已有历史数据，v2 被旧 fixture 占用，因此 Stage 4 使用独立的 v3 命名。
 * 运行期以 {@code like.mq.*} 配置为准，本类只提供默认值与文档锚点。
 *
 * @author yzh
 * @since 2026/11/17
 */
public final class LikeMqConstant {

    /** 点赞命令 Topic。 */
    public static final String TOPIC = "aizhiku-like-command-v3";

    /** 点赞命令消费组。 */
    public static final String GROUP = "aizhiku-like-apply-v3";

    /** 点赞命令生产组。 */
    public static final String PRODUCER_GROUP = "aizhiku-like-producer-v3";

    /** 命令消息 Tag。 */
    public static final String TAG = "SET_LIKE";

    /** 消息键前缀分隔符：{@code userId:requestId}。 */
    public static final String KEY_SEPARATOR = ":";

    private LikeMqConstant() {
    }
}
