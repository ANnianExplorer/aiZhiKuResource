package com.yzh.aizhikuresourcebackend.domain.dto.video;

import lombok.Data;

import java.io.Serializable;

/**
 * 管理员审核
 *
 * @author yzh
 * @since 2026/7/21
 */
@Data
public class VideoReviewRequest implements Serializable {
  
    /**  
     * 文档 id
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