package com.yzh.aizhikuresourcebackend.api.imageSearch.so360;

import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model.So360ImageSearchResult;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.sub.Get360SoImageUrlApi;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.sub.Get360SoImageListApi;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
/**
 * 360搜图 API 门面类
 * ======================================================================================================================
 * 门面模式通过提供一个统一的接口来简化多个接口的调用，使得客户端不需要关注内部具体的实现。
 * 我们可以将多个 API 集成到一个门面类中，简化调用过程。
 * ======================================================================================================================*
 * @author yzh
 * @since 2026/4/26
 */
@Slf4j
public class SoImageSearchApiFacade {

	/**
	 * 搜索图片
	 *
	 * @param imageUrl 需要以图搜图的图片地址
	 * @param start    开始下表
	 * @return 图片搜索结果列表
	 */
	public static List<So360ImageSearchResult> searchImage(String imageUrl, Integer start) {
		String soImageUrl = Get360SoImageUrlApi.getSoImageUrl(imageUrl);
		List<So360ImageSearchResult> imageList = Get360SoImageListApi.getImageList(soImageUrl, start);
		return imageList;
	}
}