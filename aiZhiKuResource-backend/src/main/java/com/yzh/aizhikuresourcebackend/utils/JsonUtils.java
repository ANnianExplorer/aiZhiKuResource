package com.yzh.aizhikuresourcebackend.utils;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Json工具类
 * 方案中多处使用 `JsonUtils.toJson()` 和 `JsonUtils.parseMap()`
 * 统一使用 `JsonUtils` 进行 JSON 序列化和反序列化，避免重复引入 ObjectMapper 和处理 JsonProcessingException 的代码，提高代码的可读性和维护性。
 *
 * @author yzh
 * @since 2026/6/20
 **/
public class JsonUtils {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static String toJson(Object obj) {
        try { return MAPPER.writeValueAsString(obj); }
        catch (JsonProcessingException e) { throw new RuntimeException(e); }
    }

    public static Map<String, Object> parseMap(String json) {
        try { return MAPPER.readValue(json, new TypeReference<>() {}); }
        catch (JsonProcessingException e) { throw new RuntimeException(e); }
    }

    public static <T> List<T> parseArray(String json, Class<T> elementClass) {
        // ⚠️ 2026-08-06 修复：null/空白 JSON 直接返回空列表——ResourceRouter 解析
        // picture/document/video.tags、Comment.images、WorkflowDefinition.config 等可空 JSON 列，
        // 传 null 给 ObjectMapper.readValue 会抛 IllegalArgumentException "argument 'content' is null"
        if (json == null || json.isBlank()) {
            return Collections.emptyList();
        }
        try {
            return MAPPER.readValue(json, MAPPER.getTypeFactory().constructCollectionType(List.class, elementClass));
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }
}