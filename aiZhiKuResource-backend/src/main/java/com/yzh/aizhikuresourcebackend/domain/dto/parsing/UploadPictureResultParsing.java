package com.yzh.aizhikuresourcebackend.domain.dto.parsing;

import lombok.Data;

/**
 * 上传图片结果解析
 *
 * @author yzh
 * @since 2026/4/14
 **/
@Data
public class UploadPictureResultParsing {
    /**
     * 图片地址
     */
    private String url;

    /**
     * 图片名称
     */
    private String picName;

    /**
     * 文件体积
     */
    private Long picSize;

    /**
     * 图片宽度
     */
    private int picWidth;

    /**
     * 图片高度
     */
    private int picHeight;

    /**
     * 图片宽高比
     */
    private Double picScale;

    /**
     * 图片格式
     */
    private String picFormat;

    /**
     * 缩略图 url
     */
    private String thumbnailUrl;

    /**
     * 主色调
     */
    private String picColor;
}
