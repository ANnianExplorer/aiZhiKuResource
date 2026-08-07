package com.yzh.aizhikuresourcebackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【content_violation_appeal(违规复核申请)】的数据库操作Mapper
 * @createDate 2026-08-07
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationAppeal
 */
@Mapper
public interface ContentViolationAppealMapper extends BaseMapper<ContentViolationAppeal> {

}
