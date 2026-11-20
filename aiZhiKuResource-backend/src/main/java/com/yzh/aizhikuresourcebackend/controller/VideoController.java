package com.yzh.aizhikuresourcebackend.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.DeleteRequest;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.video.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.annotation.SaSpaceCheckPermission;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadClientIpResolver;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.upload.video.VideoProcessingStrategy;
import com.yzh.aizhikuresourcebackend.manager.upload.video.model.VideoUploadCredential;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import com.yzh.aizhikuresourcebackend.service.VideoService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Objects;

/**
 * 视频上传/管理
 * @author yzh
 * @since 2026/7/21
 */
@RestController
@RequestMapping("/video")
@Slf4j
public class VideoController {

    @Resource
    private VideoService videoService;

    @Resource
    private VideoProcessingStrategy videoStrategy;

    @Resource
    private SpaceService spaceService;

    @Resource
    private UploadQuotaService uploadQuotaService;

    @Resource
    private UploadClientIpResolver uploadClientIpResolver;

    @Resource
    private UserService userService;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    /**
     * 获取上传凭证（轻量端点，前端打开上传页时调用）
     * FFmpeg/CI: 返回 uploadUrl = "/api/video/upload"（前端 POST file 到此后端）
     * VOD:     返回 signature = HMAC-SHA1 签名（前端 TcVod 直传 VOD）
     */
    @GetMapping("/upload/credential")
    public BaseResponse<VideoUploadCredential> getUploadCredential(HttpServletRequest httpRequest) {
        Long userId = UserContext.getUserIdOrNull();
        ThrowUtils.throwIf(userId == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        User loginUser = userService.getById(userId);
        // 领凭证只做频控与邀请校验，不扣份数；真正上传时才预占/结算
        uploadQuotaService.checkCredential(UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(userService.isAdmin(loginUser))
                .resourceType(ResourceTypeEnum.VIDEO.getValue())
                .operation(UploadOperationEnum.CREDENTIAL)
                .clientIp(uploadClientIpResolver.resolve(httpRequest))
                .build());
        return ResultUtils.success(videoStrategy.generateUploadCredential(userId));
    }

    /**
     * 上传视频（一步：文件 + 标题一起提交，对齐 DocumentController.uploadDocument）
     * VideoServiceImpl.uploadVideo() 内部处理 COS 上传 + DB 落库 + 策略触发
     */
    @PostMapping("/upload")
    @SaSpaceCheckPermission(SpaceUserPermissionConstant.RESOURCE_UPLOAD)
    public BaseResponse<VideoVO> uploadVideo(
            @RequestPart("file") MultipartFile file,
            @RequestPart("request") @Valid VideoUploadRequest request,
            HttpServletRequest httpRequest) {
        Long userId = UserContext.getUserId();
        Long spaceId = request.getSpaceId();
        User loginUser = userService.getById(userId);
        if (spaceId == null && !userService.isAdmin(loginUser)) {
            // 决策 #18：普通用户直传公共库 → 自动路由到默认私空间
            spaceId = spaceService.findDefaultPrivateSpaceId(loginUser.getId());
            ThrowUtils.throwIf(spaceId == null, ErrorCode.SYSTEM_ERROR,
                    "用户默认私人空间不存在，请联系管理员（存量修复失败）");
            request.setSpaceId(spaceId);
        }
        UploadAdmission admission = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                .userId(userId)
                .admin(userService.isAdmin(loginUser))
                .requestId(httpRequest.getHeader(UploadRequestIds.HEADER))
                .resourceType(ResourceTypeEnum.VIDEO.getValue())
                .operation(request.getId() != null
                        ? UploadOperationEnum.REPLACE : UploadOperationEnum.FILE)
                .targetId(request.getId())
                .spaceId(request.getSpaceId())
                .file(file)
                .fileName(file.getOriginalFilename())
                .declaredBytes(file.getSize())
                .sharedSubmission(UploadQuotaService.isSharedSubmission(
                        request.getVisibility(), request.getSpaceId()))
                .clientIp(uploadClientIpResolver.resolve(httpRequest))
                .build());
        return ResultUtils.success(videoService.uploadVideo(file, request, userId, admission));
    }

    /**
     * 编辑视频元信息（标题/描述/分类/标签/可见性）
     * 对齐 DocumentController.editDocument
     */
    @PostMapping("/edit")
    @SaSpaceCheckPermission(SpaceUserPermissionConstant.RESOURCE_EDIT)
    public BaseResponse<Boolean> editVideo(
            @RequestBody @Valid VideoEditRequest request,
            HttpServletRequest httpRequest) {
        Long userId = UserContext.getUserId();
        videoService.editVideo(request, userId, uploadClientIpResolver.resolve(httpRequest));
        return ResultUtils.success(true);
    }

    /**
     * 删除视频（软删除，isDeleted=true）
     */
    @PostMapping("/delete")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_DELETE)
    public BaseResponse<Boolean> deleteVideo(@RequestBody DeleteRequest deleteRequest) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数错误");
        }
        videoService.deleteVideo(deleteRequest.getId(), UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 管理员更新视频信息
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateVideo(@RequestBody VideoUpdateRequest videoUpdateRequest) {
        videoService.updateVideo(videoUpdateRequest, UserContext.getUserId());
        return ResultUtils.success(true);
    }

    /**
     * 获取视频详情 VO
     * 转码中返回 transcodeStatus='processing'/transcodeMode='ffmpeg'，前端展示处理中状态
     */
    @GetMapping("/get/vo")
    public BaseResponse<VideoVO> getVideoVoById(@RequestParam Long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        // 查询数据库
        // 添加审核过滤
        // 公共图库普通用户只能看到审核通过的视频
        LambdaQueryWrapper<Video> queryWrapper = new LambdaQueryWrapper<Video>()
                .eq(Video::getId, id);
        Video video = videoService.getOne(queryWrapper);
        ThrowUtils.throwIf(video == null, ErrorCode.NOT_FOUND_ERROR, "视频不存在");
        Long viewerId = UserContext.getUserIdOrNull();
        boolean isDocumentPublic = videoService.isVideoPublic(video);
        boolean isOwner = viewerId != null && Objects.equals(video.getUserId(), viewerId);
        Long spaceId = video.getSpaceId();
        if (spaceId == null) {
            ThrowUtils.throwIf(!isDocumentPublic, ErrorCode.NO_AUTH_ERROR, "视频未公开");
        }
        boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);
        ThrowUtils.throwIf(!hasPermission && !isDocumentPublic && !isOwner, ErrorCode.NO_AUTH_ERROR);

        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        // 获取权限列表
        User loginUser = viewerId != null ? userService.getById(viewerId) : null;
        List<String> permissionList = spaceUserAuthManager.getPermissionList(space, video.getUserId(), loginUser);
        VideoVO videoVO = videoService.getVideoVO(video, viewerId);
        videoVO.setPermissionList(permissionList);
        // 获取封装类
        return ResultUtils.success(videoVO);
    }

    /**
     * 根据 id 获取视频（仅管理员可用）
     */
    @GetMapping("/get")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Video> getVideoById(long id) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        // 查询数据库
        Video video = videoService.getById(id);
        ThrowUtils.throwIf(video == null, ErrorCode.NOT_FOUND_ERROR);
        // 获取封装类
        return ResultUtils.success(video);
    }

    /**
     * 分页获取视频（不脱敏，给管理员看）
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<Video>> getVideoList(@RequestBody VideoQueryRequest videoQueryRequest) {
        return ResultUtils.success(videoService.listVideoByPage(videoQueryRequest));
    }

    /**
     * 分页获取视频（脱敏，给用户看）
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<VideoVO>> getVideoVOList(@RequestBody VideoQueryRequest videoQueryRequest) {

        return ResultUtils.success(videoService.listPublicVideoVoByPage(videoQueryRequest));
    }

    /**
     * Caffeine + Redis 多级缓存获取脱敏视频列表
     */
    @Deprecated
    @PostMapping("/list/page/vo/multiLevelCache")
    public BaseResponse<Page<VideoVO>> getVideoVOListByMultiLevelCache(@RequestBody VideoQueryRequest videoQueryRequest, HttpServletRequest request) {
        // 1. 先从 Caffeine 缓存中获取

        // 2. 如果 Caffeine 缓存中没有，则从 Redis 中获取

        // 3. 如果 Redis 中也没有，则从数据库中获取

        // 4. 将数据保存到 Caffeine 和 Redis 中

        // 5. 返回数据

        return null;
    }

    /**
     * 审核视频
     */
    @PostMapping("/review")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> reviewVideo(@RequestBody VideoReviewRequest videoReviewRequest) {
        if (videoReviewRequest == null || videoReviewRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        videoService.doVideoReview(videoReviewRequest, UserContext.getUserId());
        return ResultUtils.success(true);
    }
}