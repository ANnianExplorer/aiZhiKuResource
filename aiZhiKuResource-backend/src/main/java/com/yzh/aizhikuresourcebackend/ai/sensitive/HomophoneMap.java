package com.yzh.aizhikuresourcebackend.ai.sensitive;

import java.util.HashMap;
import java.util.Map;

/**
 * 谐音归一化映射表（"色青"→"色情"）。可配置项后续从管理端维护。
 *
 * @author yzh
 * @since 2026/8/4
 */
public class HomophoneMap {

    /**
     * 常用谐音字符 → 标准字符
     */
    private static final Map<Character, Character> MAP = new HashMap<>();

    static {
        // 高频违规谐音（示例，P1 阶段内置，后续管理端可维护）
        // ⚠️ Fix 5（2026-08-04，单测抓出）：put 组只能包含"变体字符"，不能包含标准字本身——
        // 原 put("青色", '情') 把 '色' 也映射为 '情'，导致词条"色情"归一化为"情情"，精确命中失效。
        // 同理原 put("赌搏", '博') 会破坏"赌博"、put("暴li", '力') 会破坏"暴力"。
        put("青晴清请", '情');   // 色情的"情"谐音变体（qing）
        put("波", '播');          // 波多野结衣 → 播（bo 同音）
        put("搏", '博');          // 赌博的"博"谐音（bo）
        put("惠", '秽');          // 淫秽（hui）
        put("读", '毒');          // 贩毒（du）
        put("槍", '枪');          // 繁体变体
        put("li", '力');          // 暴力拼音缩写（l/i → 力）
    }

    private static void put(String from, char to) {
        for (char c : from.toCharArray()) {
            MAP.put(c, to);
        }
    }

    /**
     * 归一化：返回标准字符；无映射则原样返回
     */
    public static char normalize(char c) {
        return MAP.getOrDefault(c, c);
    }
}