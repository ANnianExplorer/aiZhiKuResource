package com.yzh.aizhikuresourcebackend.domain.vo.workflow;

import lombok.Data;

import java.io.Serializable;

/**
 * 跨空间共享状态检查结果
 *
 * @author yzh
 * @since 2026/7/29
 */
@Data
public class CrossSpaceShareCheckVO implements Serializable {

    /**
     * 是否已共享到团队空间（approved 状态）
     */
    private boolean shared;

    /**
     * 已共享到的目标团队空间 ID（多条取第一条）
     */
    private Long targetSpaceId;

    /**
     * 目标团队空间名称
     */
    private String targetSpaceName;

    private static final long serialVersionUID = 1L;
}
