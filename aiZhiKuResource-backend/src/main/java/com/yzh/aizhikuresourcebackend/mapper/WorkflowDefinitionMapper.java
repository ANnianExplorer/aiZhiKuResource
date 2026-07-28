package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * @author yzh
 * @description 针对表【workflow_definition(工作流定义表)】的数据库操作Mapper
 * @createDate 2026-07-27 14:43:16
 * @Entity com.yzh.aizhikuresourcebackend.domain.entity.WorkflowDefinition
 */
@Mapper
public interface WorkflowDefinitionMapper extends BaseMapper<WorkflowDefinition> {

}




