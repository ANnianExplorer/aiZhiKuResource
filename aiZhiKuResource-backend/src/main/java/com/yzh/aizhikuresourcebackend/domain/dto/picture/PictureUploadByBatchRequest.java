package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

/**
 * 图片批量上传请求
 *
 * @author yzh
 * @since  2026/4/21
 */
@Data
public class PictureUploadByBatchRequest {  
  
    /**  
     * 搜索词  
     */  
    private String searchText;  
  
    /**  
     * 抓取数量  
     */  
    private Integer count = 10;

    /**
     * 名称前缀
     */
    private String namePrefix;



    private static final long serialVersionUID = 1L;
}