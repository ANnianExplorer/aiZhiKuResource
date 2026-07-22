package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagsQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceTag;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;

import java.util.List;
import java.util.Map;

/**
 * @author yzh
 * @description 针对表【resource_tag(资源-标签关联表)】的数据库操作Service
 * @createDate 2026-06-30 17:36:07
 */
public interface ResourceTagService extends IService<ResourceTag> {

    // ===== 资源-标签关联 =====
    /**
     * 设置资源标签（全量替换，批量操作）
     * @param request 设置资源标签请求
     * @param userId 用户id
     */
    void setResourceTags(ResourceTagSetRequest request, Long userId);

    /**
     * 获取资源的标签列表
     * @param request 资源标签列表查询请求
     * @return 标签列表
     */
    List<TagVO> getResourceTags(ResourceTagsQueryRequest request);

//    /**
//     * 按单标签搜索资源
//     * @param targetType 目标类型
//     * @param tagId 标签id
//     * @param limit 数量限制
//     * @return 资源id列表
//     */
//    List<Long> searchResourceIdsByTag(String targetType, Long tagId, int limit);

    /**
     * 批量获取资源的标签（一次 DB 查询，解决列表页 N+1 问题）
     *
     * @param targetType 目标类型（picture / document / video）
     * @param targetIds  目标 ID 列表
     * @return targetId → TagVO 列表的映射，无标签的 key 不在返回结果中
     */
    Map<Long, List<TagVO>> getResourceTagsBatch(String targetType, List<Long> targetIds);

    /**
     * 按多标签 AND 搜索资源
     * @param targetType 目标类型
     * @param tagIds 标签id列表
     * @param limit 数量限制
     * @return 资源id列表
     */
    List<Long> searchResourceIdsByTags(String targetType, List<Long> tagIds, int limit);

}
