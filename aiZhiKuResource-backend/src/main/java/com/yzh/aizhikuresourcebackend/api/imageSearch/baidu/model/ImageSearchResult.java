package com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model;

import lombok.Data;

/**
 * 以图搜图返回 -- 结果类
 * 用于接受 API 的返回值：
 * @author yzh
 * @since 2026/4/26
 **/
@Data
public class ImageSearchResult {
    /**
     * 缩略图  url 1
     */
    private String thumbUrl;

    /**
     * 来源地址
     */
    private String fromUrl;
}
