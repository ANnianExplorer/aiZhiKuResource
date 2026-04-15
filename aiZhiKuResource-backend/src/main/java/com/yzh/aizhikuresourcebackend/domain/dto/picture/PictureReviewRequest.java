package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

import java.io.Serializable;

/**
 * 管理员审核
 *
 * @author yzh
 * @since 2026/4/14
 */
@Data
public class PictureReviewRequest implements Serializable {
  
    /**  
     * 图片 id
     */  
    private Long id;  
  
    /**  
     * 状态：0-待审核, 1-通过, 2-拒绝  
     */  
    private Integer reviewStatus;  
  
    /**  
     * 审核信息  
     */  
    private String reviewMessage;  
  
  
    private static final long serialVersionUID = 1L;  
}