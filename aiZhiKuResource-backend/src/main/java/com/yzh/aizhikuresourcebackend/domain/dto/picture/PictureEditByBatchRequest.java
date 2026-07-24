package com.yzh.aizhikuresourcebackend.domain.dto.picture;

import lombok.Data;

import java.io.Serializable;
import java.util.List;

/**
 * 批量编辑图片请求
 *
 * @author yzh
 * @since 2026/4/27
 **/
@Data
public class PictureEditByBatchRequest implements Serializable {

    /**
     * 图片 id 列表
     */
    private List<Long> pictureIdList;

    /**
     * 空间 id
     */
    private Long spaceId;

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
     * 命名规则
     */
    private String nameRule;

    /**
     * 可见性
     */
    private String visibility;       // private / shared / team


    private static final long serialVersionUID = 1L;
}