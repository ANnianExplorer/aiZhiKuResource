package com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model;

import lombok.Data;

/**
 * 360搜图图片搜索结果
 *
 *  @author yzh
 *  @since 2026/4/26
 */

// https://st.so.com/r?src=st&srcsp=home
@Data
public class So360ImageSearchResult {

    /**
     * 图片地址
     */
    private String imgUrl;

    /**
     * 标题
     */
    private String title;

    /**
     * 图片key
     */
    private String imgkey;

    /**
     * HTTP
     */
    private String http;

    /**
     * HTTPS
     */
    private String https;
}
