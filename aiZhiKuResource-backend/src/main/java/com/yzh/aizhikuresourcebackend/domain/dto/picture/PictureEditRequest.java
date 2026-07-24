package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 编辑请求  用户使用
 *
 * @author yzh
 * @since 2026/4/14
 **/
@Data
public class PictureEditRequest implements Serializable {

    /**
     * id
     */
    private Long id;

    /**
     * 图片名称
     */
    private String name;

    /**
     * 简介
     */
    private String introduction;

    /**
     * 分类
     */
    private String category;

    /**
     * 分类id
     */
    private Long categoryId;

    /**
     * 标签
     */
    private List<String> tags;

    /**
     * 可见性
     */
    private String visibility;       // private / shared / team


    private static final long serialVersionUID = 1L;
}