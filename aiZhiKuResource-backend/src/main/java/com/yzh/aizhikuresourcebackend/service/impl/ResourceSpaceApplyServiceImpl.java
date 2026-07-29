package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.domain.entity.ResourceSpaceApply;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.workflow.CrossSpaceShareCheckVO;
import com.yzh.aizhikuresourcebackend.service.ResourceSpaceApplyService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
* @author yzh
* @description 针对表【resource_space_apply(资源跨空间共享映射表)】的数据库操作Service实现
* @createDate 2026-07-29 15:45:02
*/
@Service
@Slf4j
public class ResourceSpaceApplyServiceImpl extends ServiceImpl<ResourceSpaceApplyMapper, ResourceSpaceApply> implements ResourceSpaceApplyService{

    @Resource
    private SpaceService spaceService;

    /**
     * 跨空间 审核结果回调
     * @param applyId 申请ID
     * @param approved 是否通过
     */
    @Override
    public void onShareAuditResult(Long applyId, boolean approved) {
        ResourceSpaceApply apply = this.getById(applyId);
        if (apply == null) {
            log.warn("onShareAuditResult: 申请记录不存在，可能已被删除: id={}", applyId);
            return;
        }
        apply.setStatus(approved ? WorkFlowActionTypeEnum.APPROVE.getValue() : WorkFlowActionTypeEnum.REJECT.getValue());
        this.updateById(apply);
    }

    /**
     * 检查资源是否已跨空间共享到团队空间
     */
    @Override
    public CrossSpaceShareCheckVO checkCrossSpaceShare(String bizType, Long bizId) {
        CrossSpaceShareCheckVO vo = new CrossSpaceShareCheckVO();
        ResourceSpaceApply apply = this.getOne(new LambdaQueryWrapper<ResourceSpaceApply>()
                .eq(ResourceSpaceApply::getBizType, bizType)
                .eq(ResourceSpaceApply::getBizId, bizId)
                .eq(ResourceSpaceApply::getStatus, WorkFlowActionTypeEnum.APPROVE.getValue())
                .last("LIMIT 1"));
        if (apply == null) {
            vo.setShared(false);
            return vo;
        }
        vo.setShared(true);
        vo.setTargetSpaceId(apply.getTargetSpaceId());
        Space targetSpace = spaceService.getById(apply.getTargetSpaceId());
        if (targetSpace != null) {
            vo.setTargetSpaceName(targetSpace.getSpaceName());
        }
        return vo;
    }
}




