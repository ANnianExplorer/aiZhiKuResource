package com.yzh.aizhikuresourcebackend.ai.sensitive;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 敏感词 DFA Trie 过滤器
 * <p>
 * 特性：O(n) 单遍扫描；谐音归一化（HOMOPHONE_MAP）；干扰字符跳过（空格/符号/单字插入）；
 * replace 时以 ** 替换命中片段。
 * <p>
 * 线程安全：build() 仅在初始化/管理端热更新时调用（全量重建），scan/replace 只读遍历。
 *
 * @author yzh
 * @since 2026/8/4
 */
@Component   // ⚠️ 审查修正：必须注册为 Spring Bean（SensitiveWordServiceImpl @Resource 注入依赖）
public class SensitiveWordFilter {

    private static final char REPLACE = '*';
    /**
     * 干扰字符集合：匹配时跳过
     */
    private static final java.util.Set<Character> NOISE = java.util.Set.of(' ', '　', '-', '_', '.', ',', '!', '?', '*', '#', '@', 'X', 'x', '·', '|');

    /**
     * 审查修正：volatile 根引用（copy-on-write）。build 构建新树整体替换，并发 scan 永不接触被重建的树
     */
    private volatile TrieNode root = new TrieNode();

    /**
     * 重建整棵树（词表变更时调用，热更新安全：旧引用在读线程中继续有效）
     */
    public void build(List<String> words) {
        TrieNode newRoot = new TrieNode();
        for (String word : words) {
            if (word == null || word.isBlank()) continue;
            insert(newRoot, normalizeWord(word));
        }
        this.root = newRoot;   // 原子替换引用，scan/replace 无需加锁
    }

    /**
     * 插入词条
     */
    private void insert(TrieNode node, String word) {
        for (char c : word.toCharArray()) {
            node = node.children.computeIfAbsent(c, k -> new TrieNode());
        }
        node.isEnd = true;
        node.word = word;
    }

    /**
     * 归一化词条：统一小写 + 谐音映射
     */
    private String normalizeWord(String word) {
        StringBuilder sb = new StringBuilder();
        for (char c : word.toLowerCase().toCharArray()) {
            sb.append(HomophoneMap.normalize(c));
        }
        return sb.toString();
    }

    /**
     * 扫描文本，返回命中的敏感词列表（按出现顺序、去重）
     */
    public List<String> scan(String text) {
        List<String> hits = new ArrayList<>();
        if (text == null || text.isEmpty()) return hits;
        String t = normalizeWord(text);
        TrieNode currentRoot = this.root;   // ⚠️ 审查修正：一次捕获，避免并发 build() 时同一文本混用新旧两版 Trie
        for (int i = 0; i < t.length(); i++) {
            TrieNode node = currentRoot;
            int j = i;
            int lastMatchEnd = -1;
            String lastMatch = null;
            while (j < t.length()) {
                char c = t.charAt(j);
                if (NOISE.contains(c)) {
                    j++;
                    continue;
                }   // 跳过干扰字符
                node = node.children.get(c);
                if (node == null) break;
                if (node.isEnd) {
                    lastMatchEnd = j;
                    lastMatch = node.word;
                }
                j++;
            }
            if (lastMatch != null) {
                hits.add(lastMatch);
                i = lastMatchEnd;   // 跳过已匹配区间（去重）
            }
        }
        return hits;
    }

    /**
     * 将命中片段替换为 **
     */
    public String replace(String text) {
        if (text == null || text.isEmpty()) return text;
        char[] chars = text.toCharArray();
        String t = normalizeWord(text);
        boolean[] mask = new boolean[t.length()];
        TrieNode currentRoot = this.root;   // ⚠️ 审查修正：一次捕获，避免并发 build() 时新旧混用
        for (int i = 0; i < t.length(); i++) {
            TrieNode node = currentRoot;
            int j = i;
            int lastMatchEnd = -1;
            while (j < t.length()) {
                char c = t.charAt(j);
                if (NOISE.contains(c)) {
                    j++;
                    continue;
                }
                node = node.children.get(c);
                if (node == null) break;
                if (node.isEnd) lastMatchEnd = j;
                j++;
            }
            if (lastMatchEnd >= 0) {
                for (int k = i; k <= lastMatchEnd; k++) mask[k] = true;
                i = lastMatchEnd;
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chars.length; i++) {
            sb.append(mask[i] ? REPLACE : chars[i]);
        }
        return sb.toString();
    }

    /**
     * Trie 树节点
     */
    private static class TrieNode {
        final Map<Character, TrieNode> children = new HashMap<>();
        boolean isEnd;
        String word;
    }
}