package com.yzh.aizhikuresourcebackend.service;

import com.yzh.aizhikuresourcebackend.domain.entity.ResourceSpaceApply;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.CrossSpaceShareCheckVO;
import com.baomidou.mybatisplus.extension.service.IService;

/**
* @author yzh
* @description 针对表【resource_space_apply(资源跨空间共享映射表)】的数据库操作Service
* @createDate 2026-07-29 15:45:02
*/
public interface ResourceSpaceApplyService extends IService<ResourceSpaceApply> {

    /**
     * 跨空间共享审核结果
     *
     * @param bizId 业务ID
     * @param approved 审核结果
     */
    void onShareAuditResult(Long bizId, boolean approved);

    /**
     * 检查资源是否已跨空间共享到团队空间
     *
     * @param bizType 资源类型（picture/document/video）
     * @param bizId   资源 ID
     * @return 检查结果（shared + targetSpaceId + targetSpaceName）
     */
    CrossSpaceShareCheckVO checkCrossSpaceShare(String bizType, Long bizId);
}
