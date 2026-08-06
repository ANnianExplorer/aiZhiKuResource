package com.yzh.aizhikuresourcebackend.ai.audit.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 宽松 JSON 提取器：LLM 返回带 markdown fence / 前后文本时兜底解析。
 * 三级降级：直接 parse → 剥 ```json fence → 正则抓平衡 { }
 *
 * @author yzh
 * @since 2026/8/5
 */
@Slf4j
public class LenientJsonExtractor {

    // FENCE: 指的是 markdown 中的代码块，如 ```json { "key": "value" } ```，修正了正则表达式以匹配可选的 "json" 标记，并捕获大括号内的内容
    private static final Pattern FENCE = Pattern.compile("```(?:json)?\\s*(\\{[\\s\\S]*?})\\s*```", Pattern.DOTALL);
    // BRACES: 匹配大括号内的内容，如 { "key": "value" } ， 匹配任意字符，包括换行符
    private static final Pattern BRACES = Pattern.compile("\\{[\\s\\S]*}", Pattern.DOTALL);

    /**
     * 解析 LLM 输出
     * @param text LLM 输出
     * @param type JSON 对象类型
     * @param om ObjectMapper
     * @return JSON 对象
     */
    public static <T> T parse(String text, Class<T> type, ObjectMapper om) {
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("empty LLM output");
        }
        // 第一层：直接 parse
        try {
            return om.readValue(text.trim(), type);
        } catch (Exception ignored) {}
        // 第二层：剥 markdown fence
        Matcher fenceMatcher = FENCE.matcher(text);
        if (fenceMatcher.find()) {
            try {
                return om.readValue(fenceMatcher.group(1), type);
            } catch (Exception ignored) {}
        }
        // 第三层：正则抓第一个 { 到最后一个 }
        Matcher bracesMatcher = BRACES.matcher(text);
        if (bracesMatcher.find()) {
            String json = bracesMatcher.group();
            int open = 0, close = 0;
            for (char c : json.toCharArray()) {
                if (c == '{') open++;
                if (c == '}') close++;
            }
            if (open == close && open > 0) {
                try {
                    return om.readValue(json, type);
                } catch (Exception ignored) {}
            }
        }
        throw new IllegalStateException("cannot extract JSON from LLM output: " + text);
    }
}