package com.yzh.aizhikuresourcebackend.domain.vo.interaction;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;

/**
 * 我的点赞历史 VO（用户查看自己点过赞的资源）
 * 对应接口：GET /resource/my/likes
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MyLikeVO extends BaseInteractionVO implements Serializable {
}