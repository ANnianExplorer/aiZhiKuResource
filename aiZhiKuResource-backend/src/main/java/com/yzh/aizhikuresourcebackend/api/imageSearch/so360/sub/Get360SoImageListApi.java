package com.yzh.aizhikuresourcebackend.api.imageSearch.so360.sub;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model.So360ImageSearchResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
public class Get360SoImageListApi {

	/**
	 * 获取图片列表
	 *
	 * @param imageUrl 图片地址, 在 360 库中的地址
	 * @return 图片列表对象
	 */
	public static List<So360ImageSearchResult> getImageList(String imageUrl, Integer start) {
		String url = "https://st.so.com/stu?a=mrecomm&start=" + start;
		Map<String, Object> formData = new HashMap<>();
		formData.put("img_url", imageUrl);
		HttpResponse response = HttpRequest.post(url)
				.form(formData)
				.timeout(5000)
				.execute();
		// 判断响应状态
		if (HttpStatus.HTTP_OK != response.getStatus()) {
			throw new BusinessException(ErrorCode.OPERATION_ERROR, "搜图失败");
		}
		// 解析响应
		JSONObject body = JSONUtil.parseObj(response.body());
		// 处理响应结果
		if (!Integer.valueOf(0).equals(body.getInt("errno"))) {
			throw new BusinessException(ErrorCode.OPERATION_ERROR, "搜图失败");
		}
		JSONObject data = body.getJSONObject("data");
		List<So360ImageSearchResult> result = data.getBeanList("result", So360ImageSearchResult.class);
		// 对结果进行处理, 因为返回的是分开的对象, 不是一个完整的图片路径, 这里需要自己拼接
		for (So360ImageSearchResult soImageSearchResult : result) {
			String prefix;
			if (StrUtil.isNotBlank(soImageSearchResult.getHttps())) {
				prefix = "https://" + soImageSearchResult.getHttps() + "/";
			} else {
				prefix = "http://" + soImageSearchResult.getHttp() + "/";
			}
			soImageSearchResult.setImgUrl(prefix + soImageSearchResult.getImgkey());
		}
		return result;
	}

	public static void main(String[] args) {
		List<So360ImageSearchResult> imageList = getImageList("https://ps.ssl.qhmsg.com/bdr/468_250_/t02e941d673a173e246.jpg", 0);
		System.out.println("搜索结果: " + JSONUtil.parse(imageList));
	}

}