package com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.sub;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.URLUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import lombok.extern.slf4j.Slf4j;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * 获取以图搜图得页面地址
 *
 * @author yzh
 * @since 2026/4/26
 **/
@Slf4j
public class GetImagePageUrlApi {

    /**
     * 获取图片页面地址
     *
     * @param imageUrl 图片地址
     * @return 图片页面地址
     */
    public static String getImagePageUrl(String imageUrl) {
        // 1. 构建参数
        Map<String, Object> formData = new HashMap<>();
        formData.put("image", imageUrl);
        formData.put("tn", "pc");
        formData.put("from", "pc");
        formData.put("image_source", "PC_UPLOAD_URL");
        // 获取当前时间戳
        long uptime = System.currentTimeMillis();
        // 请求地址
        String url = "https://graph.baidu.com/upload?uptime=" + uptime;

        // 2. 发送 POST 请求
        try {
            HttpResponse httpResponse = HttpRequest.post(url)
                    .form(formData)
                    .header("acs-token", RandomUtil.randomString(1))
                    .timeout(5000)
                    .execute();
            if (httpResponse.getStatus() != HttpStatus.HTTP_OK) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "接口调用失败");
            }
            // 3. 解析响应
            String responseBody = httpResponse.body();
            Map<String, Object> result = JSONUtil.toBean(responseBody, Map.class);
            // 4. 处理响应结果
            if (result == null || !Integer.valueOf(0).equals(result.get("status"))) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "接口调用失败");
            }
            Map<String, Object> data = (Map<String, Object>) result.get("data");
            String rawUrl
                    = (String) data.get("url");
            // 5. 解码URL
            String searchUrl = URLUtil.decode(rawUrl, StandardCharsets.UTF_8);
            ThrowUtils.throwIf(StrUtil.isBlank(searchUrl), ErrorCode.OPERATION_ERROR, "接口调用失败，未获取到搜索页面地址");
            return searchUrl;
        } catch (Exception e) {
            log.error("获取图片页面地址失败", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "接口调用失败");
        }
    }

    public static void main(String[] args) {
        // 测试以图搜图功能
        String imageUrl = "https://pic.code-nav.cn/post_picture/1631593416829796353/fuPqWqEOl4fTX9kD.webp";
        String result = getImagePageUrl(imageUrl);
        System.out.println("搜索成功，结果 URL：" + result);
    }
}
