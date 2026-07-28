package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

import java.io.Serializable;

/**
 * 图片上传请求
 * 图片 上传 和 创建 分开
 * 先创建数据库，再通过 id 上传图片，这样也同步实现了 修改图片的功能
 * @author yzh
 * @since 2026/4/14
 */
@Data
public class PictureUploadRequest implements Serializable {
  
    /**  
     * 图片 id（用于修改）  
     */  
    private Long id;


//    @Schema(description = "文件")
//    private MultipartFile file;

    /**
     * 图片文件地址
     */
    private String fileUrl;


    /**
     * 图片名称
     */
    private String picName;

    /**
     * 空间id
     */
    private Long spaceId;

    /**
     * 主色调
     */
    private String picColor;

    /**
     * 可见性：private / team / shared
     */
    private String visibility;

    private static final long serialVersionUID = 1L;
}