package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.sensitive.QuerySensitiveWordRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.SensitiveWord;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【sensitive_word(敏感词表)】的数据库操作Service
 * @createDate 2026-08-04 16:29:24
 */
public interface SensitiveWordService extends IService<SensitiveWord> {

    /**
     * 获取词表 -- 分页
     */
    Page<SensitiveWord> listPageWords(QuerySensitiveWordRequest request);

    /**
     * 获取启用词表（status=1 且未删除）
     */
    List<String> listActiveWords();

    /**
     * 新增词（唯一键冲突 → 覆盖 strategy/status）
     *
     * @param word     敏感词
     * @param strategy 处理策略
     */
    void addWord(String word, Integer strategy);

    /**
     * 更新状态
     *
     * @param id     敏感词ID
     * @param status 状态
     */
    void updateWordStatus(Long id, Integer status);

    /**
     * 更新敏感词
     *
     * @param id       敏感词ID
     * @param strategy 处理策略
     */
    void updateWordStrategy(Long id, String word, Integer strategy);

    /**
     * 删除词（逻辑删除）
     *
     * @param id 敏感词ID
     */
    void deleteWord(Long id);

    /**
     * 全量重建内存 Trie 并广播到所有实例
     */
    void reload();
}
