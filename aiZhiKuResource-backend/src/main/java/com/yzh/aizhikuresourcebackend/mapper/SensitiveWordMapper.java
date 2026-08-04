package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.SensitiveWord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【sensitive_word(敏感词表)】的数据库操作Mapper
 * @createDate 2026-08-04 16:29:24
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.SensitiveWord
 */
@Mapper
public interface SensitiveWordMapper extends BaseMapper<SensitiveWord> {

}




