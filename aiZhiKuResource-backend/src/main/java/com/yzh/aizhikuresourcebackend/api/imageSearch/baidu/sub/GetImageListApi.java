package com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.sub;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model.ImageSearchResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;

import java.util.Collections;
import java.util.List;

@Slf4j
public class GetImageListApi {

    /**
     * 获取图片列表
     *
     * @param url 图片列表接口地址
     * @return 图片列表
     */
    public static List<ImageSearchResult> getImageList(String url) {
        try (HttpResponse response = HttpUtil.createGet(url).execute()) {
            int statusCode = response.getStatus();
            String body = response.body();
            if (statusCode == 200 && StrUtil.isNotBlank(body)) {
                return processResponse(body);
            } else {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "接口调用失败，状态码：" + statusCode);
            }
        } catch (Exception e) {
            log.error("获取图片列表失败", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "获取图片列表失败");
        }
    }

    /**
     * 处理接口返回的 JSON 数据，将数据转换为 ImageSearchResult 对象列表。
     *
     * @param responseBody 接口返回的 JSON 数据
     * @return ImageSearchResult 对象列表
     */
    private static List<ImageSearchResult> processResponse(String responseBody) {
        JSONObject jsonObject = new JSONObject(responseBody);
        if (!jsonObject.containsKey("data")) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "响应缺少 data 字段");
        }
        JSONObject data = jsonObject.getJSONObject("data");
        if (!data.containsKey("list")) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "响应缺少 list 字段");
        }
        JSONArray list = data.getJSONArray("list");
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return JSONUtil.toList(list, ImageSearchResult.class);
    }

    public static void main(String[] args) {
        String url = "https://graph.baidu.com/ajax/pcsimi?carousel=503&entrance=GENERAL&extUiData%5BisLogoShow%5D=1&inspire=general_pc&limit=30&next=2&render_type=card&session_id=1360863906531636194&sign=1216143f0513d6826ce8801777208750&tk=418fd&tpl_from=pc";
        List<ImageSearchResult> imageList = getImageList(url);
        System.out.println("搜索成功" + imageList);
    }
}