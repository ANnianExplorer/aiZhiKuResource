package com.yzh.aizhikuresourcebackend.api.imageSearch.baidu;

import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model.ImageSearchResult;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.sub.GetImageFirstUrlApi;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.sub.GetImageListApi;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.sub.GetImagePageUrlApi;

import java.util.List;

/**
 * 百度以图搜图 API 门面类
 * ======================================================================================================================
 * 门面模式通过提供一个统一的接口来简化多个接口的调用，使得客户端不需要关注内部的具体实现。
 * 我们可以将多个 API 整合到一个门面类中，简化调用过程。
 * ======================================================================================================================*
 * @author yzh
 * @since 2026/4/26
 */
public class ImageSearchApiFacade {

    /**
     * 搜索图片
     *
     * @param imageUrl 图片 URL
     * @return 图片搜索结果列表
     */
    public static List<ImageSearchResult> searchImage(String imageUrl) {
        // 1. 获取图片页面地址
        String imagePageUrl = GetImagePageUrlApi.getImagePageUrl(imageUrl);
        // 2. 获取图片列表接口地址
        String imageFirstUrl = GetImageFirstUrlApi.getImageFirstUrl(imagePageUrl);
        // 3. 获取图片列表
        return GetImageListApi.getImageList(imageFirstUrl);
    }

    public static void main(String[] args) {
        // 测试以图搜图功能
        String imageUrl = "https://pic.code-nav.cn/post_picture/1631593416829796353/fuPqWqEOl4fTX9kD.webp";
        List<ImageSearchResult> resultList = searchImage(imageUrl);
        System.out.println("结果列表" + resultList);
    }
}