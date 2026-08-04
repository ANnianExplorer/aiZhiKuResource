package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.ai.sensitive.SensitiveWordFilter;
import com.yzh.aizhikuresourcebackend.constant.SortFieldsConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.sensitive.QuerySensitiveWordRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.SensitiveWord;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.mapper.SensitiveWordMapper;
import com.yzh.aizhikuresourcebackend.service.SensitiveWordService;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.Resource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Date;
import java.util.List;

/**
 * @author yzh
 * @description 针对表【sensitive_word(敏感词表)】的数据库操作Service实现
 * @createDate 2026-08-04 16:29:24
 */
@Service
public class SensitiveWordServiceImpl extends ServiceImpl<SensitiveWordMapper, SensitiveWord> implements SensitiveWordService {

    public static final String RELOAD_CHANNEL = "aiZhiKu:sensitive-word:reload";   // ⚠️ 审查修正：统一 aiZhiKu: 前缀，便于运维排查

    @Resource
    private SensitiveWordFilter sensitiveWordFilter;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private CommonCacheManager commonCacheManager;

    /**
     * ⚠️ 审查修正：启动时全量加载词表，否则重启后首次请求前 Trie 为空、敏感词检查全部失效
     */
    @PostConstruct
    public void init() {
        reload();
    }

    /**
     * 获取分页列表 -- 管理员
     *
     * @param request 查询条件
     * @return 分页列表
     */
    @Override
    public Page<SensitiveWord> listPageWords(QuerySensitiveWordRequest request) {
        QueryWrapper<SensitiveWord> queryWrapper = getQueryWrapper(request);
        Page<SensitiveWord> page = this.page(new Page<SensitiveWord>(request.getCurrent(), request.getPageSize()), queryWrapper);
        if (page.getRecords() == null || page.getRecords().isEmpty()) {
            return new Page<>(request.getCurrent(), request.getPageSize(), 0);
        }
        return page;
    }

    /**
     * 获取启用词表（status=1 且未删除）
     *
     * @return list
     */
    @Override
    public List<String> listActiveWords() {
        // 获取缓存
        return commonCacheManager.getList(
                CommonCacheManager.CACHE_COMMENT_SENSITIVE_WORD,
                "all",
                () -> {
                    LambdaQueryWrapper<SensitiveWord> queryWrapper = new LambdaQueryWrapper<>();
                    queryWrapper.eq(SensitiveWord::getStatus, 1)
                            .select(SensitiveWord::getWord);
                    return this.list(queryWrapper).stream().map(SensitiveWord::getWord).toList();
                },
                CommonCacheManager.CacheLevel.DISTRIBUTED,
                7 * 24 * 60 * 60, // 缓存 七天
                String.class
        );
    }

    /**
     * 新增词（唯一键冲突 → 覆盖 strategy/status）
     *
     * @param word     敏感词
     * @param strategy 处理策略
     */
    @Override
    public void addWord(String word, Integer strategy) {
        // 1. 获取参数
        ThrowUtils.throwIf(StrUtil.isBlank(word), ErrorCode.PARAMS_ERROR, "敏感词不能为空");
        ThrowUtils.throwIf(strategy == null, ErrorCode.PARAMS_ERROR, "处理策略不能为空");

        // 2. 获取词
        SensitiveWord exist = getOne(new LambdaQueryWrapper<SensitiveWord>()
                .eq(SensitiveWord::getWord, word));

        // 3. 校验是否唯一性冲突
        if (exist != null) {
            exist.setStrategy(strategy);
            exist.setStatus(1);
            boolean updated = updateById(exist);
            ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "更新敏感词失败");
        } else {
            // ⚠️ 审查修正：逻辑删除的词仍占用 UNIQUE KEY uk_word，需恢复而非新增（否则 DuplicateKeyException）
            SensitiveWord deleted = getOne(new LambdaQueryWrapper<SensitiveWord>()
                    .eq(SensitiveWord::getWord, word)
                    .eq(SensitiveWord::getIsDelete, 1));   // 显式查已删除记录（绕过 @TableLogic 自动过滤）
            if (deleted != null) {
                deleted.setIsDelete(0);
                deleted.setStrategy(strategy);
                deleted.setStatus(1);
                boolean b = updateById(deleted);
                ThrowUtils.throwIf(!b, ErrorCode.OPERATION_ERROR, "更新敏感词失败");
            } else {
                SensitiveWord sw = new SensitiveWord();
                sw.setWord(word);
                sw.setStrategy(strategy);
                sw.setStatus(1);
                boolean save = save(sw);
                ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "添加敏感词失败");
            }
        }
        // ⚠️ Fix 1：先失效缓存再 reload——listActiveWords() 走 7 天分布式缓存，
        // 不失效则 reload 读到的仍是旧词表（addWord/updateWordStatus/updateWordStrategy/deleteWord 4 处）
        commonCacheManager.invalidate(CommonCacheManager.CACHE_COMMENT_SENSITIVE_WORD,
                "all", CommonCacheManager.CacheLevel.DISTRIBUTED);
        reload();
    }


    /**
     * 更新状态
     *
     * @param id     敏感词ID
     * @param status 状态
     */
    @Override
    public void updateWordStatus(Long id, Integer status) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "敏感词ID无效");
        ThrowUtils.throwIf(status == null || (status != 0 && status != 1), ErrorCode.PARAMS_ERROR, "状态无效");
        SensitiveWord sensitiveWord = this.getById(id);
        ThrowUtils.throwIf(sensitiveWord == null, ErrorCode.NOT_FOUND_ERROR, "敏感词不存在");
        sensitiveWord.setStatus(status);
        boolean updated = this.updateById(sensitiveWord);
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "更新敏感词状态失败");

        // ⚠️ Fix 1：先失效缓存再 reload——listActiveWords() 走 7 天分布式缓存，
        // 不失效则 reload 读到的仍是旧词表（addWord/updateWordStatus/updateWordStrategy/deleteWord 4 处）
        commonCacheManager.invalidate(CommonCacheManager.CACHE_COMMENT_SENSITIVE_WORD,
                "all", CommonCacheManager.CacheLevel.DISTRIBUTED);
        reload();
    }

    /**
     * 更新敏感词内容
     *
     * @param id       敏感词ID
     * @param word     敏感词
     * @param strategy 处理策略
     */
    @Override
    public void updateWordStrategy(Long id, String word, Integer strategy) {
        // 1. 参数校验
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "敏感词ID无效");
        ThrowUtils.throwIf(StrUtil.isBlank(word), ErrorCode.PARAMS_ERROR, "敏感词不能为空");
        ThrowUtils.throwIf(strategy == null, ErrorCode.PARAMS_ERROR, "处理策略不能为空");

        // 2. 获取敏感词
        SensitiveWord sensitiveWord = this.getById(id);
        ThrowUtils.throwIf(sensitiveWord == null, ErrorCode.NOT_FOUND_ERROR, "敏感词不存在");

        // 3. 更新敏感词内容
        sensitiveWord.setWord(word);
        sensitiveWord.setStrategy(strategy);
        boolean updated = this.updateById(sensitiveWord);
        ThrowUtils.throwIf(!updated, ErrorCode.OPERATION_ERROR, "更新敏感词失败");
        // ⚠️ Fix 1：先失效缓存再 reload——listActiveWords() 走 7 天分布式缓存，
        // 不失效则 reload 读到的仍是旧词表（addWord/updateWordStatus/updateWordStrategy/deleteWord 4 处）
        commonCacheManager.invalidate(CommonCacheManager.CACHE_COMMENT_SENSITIVE_WORD,
                "all", CommonCacheManager.CacheLevel.DISTRIBUTED);
        reload();
    }

    /**
     * 删除词（逻辑删除）
     *
     * @param id 敏感词ID
     */
    @Override
    public void deleteWord(Long id) {
        ThrowUtils.throwIf(id == null || id <= 0, ErrorCode.PARAMS_ERROR, "敏感词ID无效");
        SensitiveWord sensitiveWord = this.getById(id);
        ThrowUtils.throwIf(sensitiveWord == null, ErrorCode.NOT_FOUND_ERROR, "敏感词不存在");
        boolean removed = this.removeById(id);
        ThrowUtils.throwIf(!removed, ErrorCode.OPERATION_ERROR, "删除敏感词失败");

        // ⚠️ Fix 1：先失效缓存再 reload——listActiveWords() 走 7 天分布式缓存，
        // 不失效则 reload 读到的仍是旧词表（addWord/updateWordStatus/updateWordStrategy/deleteWord 4 处）
        commonCacheManager.invalidate(CommonCacheManager.CACHE_COMMENT_SENSITIVE_WORD,
                "all", CommonCacheManager.CacheLevel.DISTRIBUTED);
        reload();
    }

    /**
     * 全量重建内存 Trie 并广播到所有实例
     */
    @Override
    public void reload() {
        sensitiveWordFilter.build(listActiveWords());
        // 广播：其他实例收到后各自 reload
        stringRedisTemplate.convertAndSend(RELOAD_CHANNEL, "[!!!]  SensitiveWord reload");
    }

    /**
     * 获取查询条件
     *
     * @param request 查询条件
     * @return 查询条件
     */
    private QueryWrapper<SensitiveWord> getQueryWrapper(QuerySensitiveWordRequest request) {
        QueryWrapper<SensitiveWord> queryWrapper = new QueryWrapper<>();
        if (request == null) return queryWrapper;

        Long id = request.getId();
        Integer strategy = request.getStrategy();
        Integer status = request.getStatus();
        String searchText = request.getSearchText();
        Date startTime = request.getStartTime();
        Date endTime = request.getEndTime();
        String sortField = request.getSortField();
        String sortOrder = request.getSortOrder();


        // 添加查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(strategy), "strategy", strategy);
        queryWrapper.eq(ObjectUtil.isNotEmpty(status), "status", status);

        // 时间范围
        queryWrapper.ge(ObjUtil.isNotEmpty(startTime), "updateTime", startTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endTime), "updateTime", endTime);

        // searchText，模糊搜索，同时支持name、description
        // ⚠️ Fix 3：sensitive_word 无 name/description 列（原代码抄 Category 导致 SQL 报错），改为 word 模糊
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(wrapper -> wrapper.like("word", searchText));
        }

        // 动态排序（借鉴 Category 的排序模式）
        if (StrUtil.isNotBlank(sortField)) {
            ThrowUtils.throwIf(
                    !SortFieldsConstant.SENSITIVE_WORD__ALLOWED_SORT_FIELDS.contains(sortField),
                    ErrorCode.PARAMS_ERROR, "非法排序字段"
            );
            queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);
        }
        return queryWrapper;
    }

}




