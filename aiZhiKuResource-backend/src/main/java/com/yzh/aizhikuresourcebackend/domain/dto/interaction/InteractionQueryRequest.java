package com.yzh.aizhikuresourcebackend.domain.dto.interaction;

import com.yzh.aizhikuresourcebackend.common.PageRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serializable;
import java.util.Date;

/**
 * 互动记录查询请求（管理端，排查刷量用）
 *
 * @author yzh
 * @since 2026/6/23
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class InteractionQueryRequest extends PageRequest implements Serializable {

    /**
     * 互动ID 包括 点赞、收藏
     */
    private Long id;

    /**
     * 互动类型
     */
    private String interactionType;

    /**
     * 资源类型
     */
    @NotBlank(message = "资源类型不能为空")
    private String targetType;

    /**
     * 源资源 ID
     */
    @NotNull(message = "资源ID不能为空")
    private Long targetId;

//    /**
//     * 收藏夹ID（不传则放入默认收藏夹）
//     */
//    private Long folderId;

    /**
     * 来源：web/ios/android/api
     */
    private String source;

    /**
     * 操作IP地址
     */
    private String ip;

    /**
     * 操作用户ID
     */
    private Long userId;

    /**
     * 互动时间
     */
    private Date createTime;

    /**
     * 更新操作时间
     */
    private Date updateTime;

    private static final long serialVersionUID = 1L;
}