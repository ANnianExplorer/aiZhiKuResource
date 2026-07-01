package com.yzh.aizhikuresourcebackend.controller.admin;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Tag;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagAdminVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagCloudVO;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.service.TagService;
import jakarta.annotation.Resource;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签管理接口
 *
 * @author yzh
 * @since 2026/7/1
 **/
@RestController
@RequestMapping("/tag/admin")
public class TagAdminController {

    @Resource
    private TagService tagService;

    /**
     * 新增标签（管理员）
     */
    @PostMapping("/add")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Tag> addTag(@RequestBody @Valid TagAddRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Long userId = UserContext.getUserId();
        Tag tag = tagService.addTag(request, userId);
        return ResultUtils.success(tag);
    }

    /**
     * 编辑标签（管理员）
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateTag(@RequestBody @Valid TagUpdateRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        tagService.updateTag(request, UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 删除标签（管理员，物理删除关联）
     */
    @PostMapping("/delete")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> deleteTag(@RequestBody @Valid TagDeleteRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        tagService.deleteTag(request);
        return ResultUtils.success(true);
    }

    /**
     * 停启用 标签（管理员）
     */
    @PostMapping("/status")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateTagStatus(@RequestBody @Valid TagStatusRequest request){
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        tagService.updateStatus(request);
        return ResultUtils.success(true);
    }

    /**
     * 标签列表（分页，支持搜索） （管理员）
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<TagAdminVO>> listTags(@RequestBody @Valid TagQueryRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        Page<TagAdminVO> tagPage = tagService.listTags(request);
        return ResultUtils.success(tagPage);
    }

    /**
     * 热门标签 （管理员）
     */
    @PostMapping("/hot")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<Tag>> getHotTags(@RequestBody @Valid TagHotCloudRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        boolean noCache = Boolean.TRUE.equals(request.getNoCache());
        List<Tag> tagList = tagService.getHotTags(request.getTargetType(), request.getLimit(), noCache);
        return ResultUtils.success(tagList);
    }

    /**
     * 标签云 （管理员）
     */
    @PostMapping("/cloud")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<List<TagCloudVO>> getTagCloud(@RequestBody @Valid TagHotCloudRequest request) {
        ThrowUtils.throwIf(request == null, ErrorCode.PARAMS_ERROR);
        List<TagCloudVO> tagCloudList = tagService.getTagCloud(request.getTargetType(), request.getLimit());
        return ResultUtils.success(tagCloudList);
    }

    /**
     * 手动 同步标签关联资源数（Redis delta → DB）
     */
    @PostMapping("/sync/toDbCount")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> syncTagResourceCount() {
        tagService.syncTagResourceCount();
        return ResultUtils.success(true);
    }

    /**
     * 手动 重建 Redis Set（tag:resources:{tagId}）
     */
    @PostMapping("/sync/rebuildSet")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> syncTagResourceSet() {
        tagService.rebuildAllTagResourceSets();
        return ResultUtils.success(true);
    }
}
