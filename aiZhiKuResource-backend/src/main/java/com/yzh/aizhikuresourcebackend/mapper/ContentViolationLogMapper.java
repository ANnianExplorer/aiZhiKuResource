package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【content_violation_log(Layer 0 内容安全违规日志)】的数据库操作Mapper
* @createDate 2026-08-05 17:17:54
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog
*/
@Mapper
public interface ContentViolationLogMapper extends BaseMapper<ContentViolationLog> {

}




