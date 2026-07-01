package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.*;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.annotation.SaSpaceCheckPermission;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.service.ResourceTagService;
import com.yzh.aizhikuresourcebackend.service.TagService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签接口-用户
 *
 * @author yzh
 * @since 2026/7/1
 **/
@RestController
@RequestMapping("/tag/user")
public class TagController {

    @Resource
    private TagService tagService;

    @Resource
    private ResourceTagService resourceTagService;

    /**
     * 标签列表（VO）
     */
    @PostMapping("/list/pageVO")
    public BaseResponse<Page<TagVO>> listTags(@RequestBody @Valid TagQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<TagVO> tagPage = tagService.listTagsVO(request);
        return ResultUtils.success(tagPage);
    }

    /**
     * 标签联想（前缀搜索）
     */
    @PostMapping("/suggest")
    public BaseResponse<List<TagVO>> suggestTags(@RequestBody @Valid TagSuggestRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<TagVO> tagList = tagService.suggestTags(request.getPrefix(), request.getLimit());
        return ResultUtils.success(tagList);
    }

    /**
     * 相关标签（基于共现）
     */
    @PostMapping("/related")
    public BaseResponse<List<TagVO>> getRelatedTags(@RequestBody @Valid TagRelatedRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<TagVO> tagList = tagService.getRelatedTags(request.getTagId(), request.getLimit());
        return ResultUtils.success(tagList);
    }

    /**
     * 资源标签 设置
     */
    @PostMapping("/resource/set")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.PICTURE_EDIT)
    public BaseResponse<Boolean> setResourceTags(@RequestBody @Valid ResourceTagSetRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        resourceTagService.setResourceTags(request, userId);
        return ResultUtils.success(true);
    }

    /**
     * 获取资源的标签列表
     */
    @PostMapping("/resource/list")
    public BaseResponse<List<TagVO>> getResourceTags(@RequestBody @Valid ResourceTagsQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<TagVO> tagList = resourceTagService.getResourceTags(request);
        return ResultUtils.success(tagList);
    }

    /**
     * 按标签搜索资源
     */
    @PostMapping("/resource/search")
    public BaseResponse<List<Long>> searchResourceIdsByTags(@RequestBody @Valid ResourceSearchByTagsRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<Long> resourceIds = resourceTagService.searchResourceIdsByTags(request.getTargetType(), request.getTagIds(), request.getLimit());
        return ResultUtils.success(resourceIds);
    }

    /**
     * 获取热门标签
     */
    @PostMapping("/hot")
    public BaseResponse<List<TagVO>> getHotTagsVO(@RequestBody @Valid TagHotCloudRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        boolean noCache = Boolean.TRUE.equals(request.getNoCache());
        List<TagVO> tagList = tagService.getHotTagsVO(request.getTargetType(), request.getLimit(), noCache);
        return ResultUtils.success(tagList);
    }

}
