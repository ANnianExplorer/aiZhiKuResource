package com.yzh.aizhikuresourcebackend.mapper;

import com.yzh.aizhikuresourcebackend.domain.entity.Document;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
* @author yzh
* @description 针对表【document(文档资源表)】的数据库操作Mapper
* @createDate 2026-07-07 17:46:17
* @Entity com.yzh.aizhikuresourcebackend.domain.entity.Document
*/
@Mapper
public interface DocumentMapper extends BaseMapper<Document> {

}




