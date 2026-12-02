package com.yzh.aizhikuresourcebackend.controller;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.yzh.aizhikuresourcebackend.annotation.AuthCheck;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.CreateOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.GetOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model.ImageSearchResult;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model.So360ImageSearchResult;
import com.yzh.aizhikuresourcebackend.common.BaseResponse;
import com.yzh.aizhikuresourcebackend.common.DeleteRequest;
import com.yzh.aizhikuresourcebackend.common.ResultUtils;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.config.auth.UserContext;
import com.yzh.aizhikuresourcebackend.constant.UserConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.*;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.aliKuoTu.CreatePictureOutPaintingTaskRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.WorkFlowActionTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.cache.CacheManager;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadClientIpResolver;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.SpaceUserAuthManager;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.StpKit;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.annotation.SaSpaceCheckPermission;
import com.yzh.aizhikuresourcebackend.manager.spaceAuth.constant.SpaceUserPermissionConstant;
import com.yzh.aizhikuresourcebackend.manager.websocket.PictureEditTicketService;
import com.yzh.aizhikuresourcebackend.service.PictureService;
import com.yzh.aizhikuresourcebackend.service.SpaceService;
import com.yzh.aizhikuresourcebackend.service.UserService;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.BeanUtils;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import com.yzh.aizhikuresourcebackend.mapper.ResourceSpaceApplyMapper;

import java.util.List;

/**
 * 图片接口
 *
 * @author yzh
 * @since 2026/4/14
 **/
@RestController
@RequestMapping("/picture")
public class PictureController {

    @Resource
    private PictureService pictureService;

    @Resource
    private UserService userService;

    @Resource
    private CacheManager cacheManager;

    @Resource
    private SpaceService spaceService;

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private SpaceUserAuthManager spaceUserAuthManager;

    @Resource
    private UploadQuotaService uploadQuotaService;

    @Resource
    private UploadClientIpResolver uploadClientIpResolver;

    @Resource
    private ResourceSpaceApplyMapper resourceSpaceApplyMapper;

    @Resource
    private PictureEditTicketService pictureEditTicketService;

    /**
     * 签发团队空间图片协同编辑 WebSocket 一次性票据
     * <p>
     * 走 JWT 鉴权获取当前用户，校验团队空间与编辑权限后生成 30s 短命票据；
     * 通过 HttpServletResponse 设置 Cache-Control: no-store，避免代理或浏览器缓存一次性票据。
     *
     * @param pictureId 图片 ID
     * @param response  HTTP 响应对象
     * @return 一次性协同编辑票据
     */
    @PostMapping("/{pictureId}/edit-ticket")
    public BaseResponse<String> createPictureEditTicket(@PathVariable Long pictureId, HttpServletResponse response) {
        String ticket = pictureEditTicketService.issue(pictureId, UserContext.getUserId());
        response.setHeader(HttpHeaders.CACHE_CONTROL, CacheControl.noStore().getHeaderValue());
        return ResultUtils.success(ticket);
    }

    /**
     * 上传图片接口
     *
     * @param multipartFile        文件
     * @param pictureUploadRequest 上传图片请求
     * @param request              HTTP 请求
     * @return 图片信息
     */
    @PostMapping("/upload")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_UPLOAD)
    //@AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<PictureVO> uploadPicture(
            @RequestPart("file") MultipartFile multipartFile,
            PictureUploadRequest pictureUploadRequest,
            HttpServletRequest request) throws InterruptedException {
        User loginUser = userService.getCurrentUser(request);
        Long spaceId = pictureUploadRequest.getSpaceId();
        if (spaceId == null && !userService.isAdmin(loginUser)) {
            // 决策 #18：普通用户直传公共库 → 自动路由到默认私空间
            spaceId = spaceService.findDefaultPrivateSpaceId(loginUser.getId());
            ThrowUtils.throwIf(spaceId == null, ErrorCode.SYSTEM_ERROR,
                    "用户默认私人空间不存在，请联系管理员（存量修复失败）");
            pictureUploadRequest.setSpaceId(spaceId);
        }
        UploadAdmission admission = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                .userId(loginUser.getId())
                .admin(userService.isAdmin(loginUser))
                .requestId(request.getHeader(UploadRequestIds.HEADER))
                .resourceType(ResourceTypeEnum.PICTURE.getValue())
                .operation(pictureUploadRequest.getId() != null
                        ? UploadOperationEnum.REPLACE : UploadOperationEnum.FILE)
                .targetId(pictureUploadRequest.getId())
                .spaceId(pictureUploadRequest.getSpaceId())
                .file(multipartFile)
                .fileName(multipartFile.getOriginalFilename())
                .declaredBytes(multipartFile.getSize())
                .sharedSubmission(UploadQuotaService.isSharedSubmission(
                        pictureUploadRequest.getVisibility(), pictureUploadRequest.getSpaceId()))
                .clientIp(uploadClientIpResolver.resolve(request))
                .build());
        PictureVO pictureVO = pictureService.uploadPicture(multipartFile, pictureUploadRequest, loginUser, admission);
        return ResultUtils.success(pictureVO);
    }
    /**
     * 通过 URL 上传图片（可重新上传）
     */
    @PostMapping("/upload/url")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_UPLOAD)
    public BaseResponse<PictureVO> uploadPictureByUrl(
            @RequestBody @Valid PictureUploadRequest pictureUploadRequest,
            HttpServletRequest request) throws InterruptedException {
        User loginUser = userService.getCurrentUser(request);
        String fileUrl = pictureUploadRequest.getFileUrl();
        UploadAdmission admission = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                .userId(loginUser.getId())
                .admin(userService.isAdmin(loginUser))
                .requestId(request.getHeader(UploadRequestIds.HEADER))
                .resourceType(ResourceTypeEnum.PICTURE.getValue())
                .operation(UploadOperationEnum.URL)
                .targetId(pictureUploadRequest.getId())
                .spaceId(pictureUploadRequest.getSpaceId())
                .fingerprintSource(fileUrl)
                .fileName(fileUrl)
                .sharedSubmission(UploadQuotaService.isSharedSubmission(
                        pictureUploadRequest.getVisibility(), pictureUploadRequest.getSpaceId()))
                .clientIp(uploadClientIpResolver.resolve(request))
                .build());
        PictureVO pictureVO = pictureService.uploadPicture(fileUrl, pictureUploadRequest, loginUser, admission);
        return ResultUtils.success(pictureVO);
    }
    /**
     * 前端接口自动生成工具（如 umi-openapi）和 后端的 Swagger/OpenAPI 生成框架
     * （如 Knife4j / SpringDoc / SpringFox）之间对 multipart/form-data （文件上传）协议的兼容问题 导致的。
     * 具体原因有以下两点：
     * 后端 Swagger 解析问题： 在 Spring Boot 中，当你同时使用 @RequestPart("file") MultipartFile
     * 和一个普通的 Java 对象 PictureUploadRequest（作为 Query 传参）时，这是一个混合类型的
     * multipart/form-data 请求。部分版本的后端 Swagger 生成库在扫描到这种多段结构的参数时，
     * 如果没有额外加上明确的文件注解，生成的 api-docs.json 规范里经常会遗漏 MultipartFile，
     * 或者不知道该怎么将它转换成标准格式。
     * 前端自动生成工具的默认行为： 前端的接口代码生成器通常是按照 OpenAPI 的标准 JSON 格式来生成的。
     * 大部分生成工具会自动把 POST 请求默认作为 application/json 处理，对于 MultipartFile 这种
     * 二进制流（binary）类型，如果没有在 JSON 文档中被显式标记为表单参数，前端生成工具就会直接将其忽略并继续生成成
     * JSON 请求结构。
     */
//    @Operation(summary = "上传图片")
//    @PostMapping("/upload2")
//    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE) // todo 先采用前端修改请求参数格式，后面再看怎么优化
//    public BaseResponse<PictureVO> uploadPicture2(
//            @ModelAttribute PictureUploadRequest pictureUploadRequest,
//            HttpServletRequest request) {
//        User loginUser = userService.getCurrentUser(request);
//        PictureVO pictureVO = pictureService.uploadPicture(pictureUploadRequest.getFile(), pictureUploadRequest, loginUser);
//        return ResultUtils.success(pictureVO);
//    }


    /**
     * 删除图片
     */
    @PostMapping("/delete")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_DELETE)
    public BaseResponse<Boolean> deletePicture(@RequestBody DeleteRequest deleteRequest, HttpServletRequest request) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "请求参数错误");
        }
        User loginUser = userService.getCurrentUser(request);
        long id = deleteRequest.getId();
        pictureService.deletePicture(id, loginUser);
        return ResultUtils.success(true);
    }

    /**
     * 更新图片（仅管理员可用）
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updatePicture(@RequestBody PictureUpdateRequest pictureUpdateRequest, HttpServletRequest request) {
        if (pictureUpdateRequest == null || pictureUpdateRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        // 将实体类和 DTO 进行转换
        Picture picture = new Picture();
        BeanUtils.copyProperties(pictureUpdateRequest, picture);
        // 注意将 list 转为 string
        picture.setTags(JSONUtil.toJsonStr(pictureUpdateRequest.getTags()));
        // 数据校验
        pictureService.validPicture(picture);
        // 判断是否存在
        long id = pictureUpdateRequest.getId();
        Picture oldPicture = pictureService.getById(id);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
        User currentUser = userService.getCurrentUser(request);
        // 添加审核信息
        pictureService.fillReviewInfo(picture, currentUser);

        // 操作数据库
        pictureService.updatePicture(picture, currentUser.getId(), oldPicture.getVisibility());
        return ResultUtils.success(true);
    }

    /**
     * 根据 id 获取图片（仅管理员可用）
     */
    @GetMapping("/get")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Picture> getPictureById(long id, HttpServletRequest request) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        Picture picture = pictureService.getById(id);
        ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR);
        String host = cosClientConfig.getHost().replaceAll("/$", "");
        if (StrUtil.isNotBlank(picture.getUrl()) && !picture.getUrl().startsWith("http")) {
            picture.setUrl(host + "/" + StrUtil.removePrefix(picture.getUrl(), "/"));
        }
        if (StrUtil.isNotBlank(picture.getThumbnailUrl()) && !picture.getThumbnailUrl().startsWith("http")) {
            picture.setThumbnailUrl(host + "/" + StrUtil.removePrefix(picture.getThumbnailUrl(), "/"));
        }
        return ResultUtils.success(picture);
    }

    /**
     * 根据 id 获取图片（封装类）
     */
    @GetMapping("/get/vo")
    public BaseResponse<PictureVO> getPictureVOById(long id, HttpServletRequest request) {
        ThrowUtils.throwIf(id <= 0, ErrorCode.PARAMS_ERROR);
        // 查询数据库
        // 添加审核过滤
        // 公共图库普通用户只能看到审核通过的图片
        LambdaQueryWrapper<Picture> queryWrapper = new LambdaQueryWrapper<Picture>()
                .eq(Picture::getId, id);
        Picture picture = pictureService.getOne(queryWrapper);
        ThrowUtils.throwIf(picture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");
        Long spaceId = picture.getSpaceId();
        Space space = null;
        if (spaceId == null) {
            // 公共图库
            ThrowUtils.throwIf(picture.getReviewStatus() != ReviewStatusEnum.PASS.getValue(), ErrorCode.NO_AUTH_ERROR, "图片未审核通过");
        } else {
            // 已经改为 Sa-Token 的方式校验权限
            if (picture.getReviewStatus() != ReviewStatusEnum.PASS.getValue() || !picture.getVisibility().equals(ResourceVisibilityEnum.SHARED.getValue())) {
                boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);
                ThrowUtils.throwIf(!hasPermission, ErrorCode.NO_AUTH_ERROR);
                space = spaceService.getById(spaceId);
                ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
            }
        }
//        } else {
//            pictureService.checkPictureSpaceAuth(userService.getCurrentUser(request), picture);
//        }
        // 获取权限列表
        User loginUser = userService.getCurrentUser(request);
        List<String> permissionList = spaceUserAuthManager.getPermissionList(space, picture.getUserId(), loginUser);
        PictureVO pictureVO = pictureService.getPictureVO(picture, request);
        pictureVO.setPermissionList(permissionList);
        // 获取封装类
        return ResultUtils.success(pictureVO);
    }

    /**
     * 编辑图片（给用户使用）
     */
    @PostMapping("/edit")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_EDIT)
    public BaseResponse<Boolean> editPicture(@RequestBody @Valid PictureEditRequest pictureEditRequest, HttpServletRequest request) throws InterruptedException {
        if (pictureEditRequest == null || pictureEditRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getCurrentUser(request);
        pictureService.editPicture(pictureEditRequest, loginUser);
        return ResultUtils.success(true);
    }

    /**
     * 分页获取图片（不脱敏，给管理员看）
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<Picture>> getPictureList(@RequestBody PictureQueryRequest pictureQueryRequest) {
        ThrowUtils.throwIf(pictureQueryRequest == null, ErrorCode.PARAMS_ERROR);
        int current = pictureQueryRequest.getCurrent();
        int pageSize = pictureQueryRequest.getPageSize();
        Page<Picture> picturePage = pictureService.page(new Page<>(current, pageSize), pictureService.getQueryWrapper(pictureQueryRequest));
        // 管理端兼容：COS Key 补 host 前缀
        // todo 后面也可以考虑 缓存
        String host = cosClientConfig.getHost().replaceAll("/$", "");
        picturePage.setRecords(picturePage.getRecords().stream().peek(pic -> {
            if (StrUtil.isNotBlank(pic.getUrl()) && !pic.getUrl().startsWith("http")) {
                pic.setUrl(host + "/" + StrUtil.removePrefix(pic.getUrl(), "/"));
            }
            if (StrUtil.isNotBlank(pic.getThumbnailUrl()) && !pic.getThumbnailUrl().startsWith("http")) {
                pic.setThumbnailUrl(host + "/" + StrUtil.removePrefix(pic.getThumbnailUrl(), "/"));
            }
        }).toList());
        return ResultUtils.success(picturePage);
    }

    // 图片链接已通过 FileAccessService 统一路由：公开→CDN，私有→预签名 URL
    /**
     * 分页获取图片（脱敏，给用户看）
     * 分页获取图片（脱敏，给用户看）
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<PictureVO>> getPictureVOList(@RequestBody PictureQueryRequest pictureQueryRequest) {
        ThrowUtils.throwIf(pictureQueryRequest == null, ErrorCode.PARAMS_ERROR);
        // 构建分页对象
        int current = pictureQueryRequest.getCurrent();
        int pageSize = pictureQueryRequest.getPageSize();

        // 限制爬虫
        ThrowUtils.throwIf(pageSize > 20, ErrorCode.PARAMS_ERROR, "禁止非法采集信息");

        // 空间权限校验
        Long spaceId = pictureQueryRequest.getSpaceId();
        if (spaceId == null) {
            // 首页/公共广场：公共库 + 各空间已共享且审核通过的图片（不设 bePublic，避免排除空间内共享图片）
            pictureQueryRequest.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            pictureQueryRequest.setVisibility(ResourceVisibilityEnum.SHARED.getValue());
        } else {
            // 把这一句挪到else里面，避免公共图库游客访问主页图片时，校验失败被强制跳转到登录页
//            User currentUser = userService.getCurrentUser(request);
//            Space space = spaceService.getById(spaceId);
//            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
//            if (ObjUtil.notEqual(space.getUserId(), currentUser.getId())) {
//                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无空间权限");
//            }
            boolean hasPermission = StpKit.SPACE.hasPermission(SpaceUserPermissionConstant.RESOURCE_VIEW);
            ThrowUtils.throwIf(!hasPermission, ErrorCode.NO_AUTH_ERROR);
            // 临时清空 spaceId，避免 getQueryWrapper 加无条件 spaceId = X 导致 OR 共享资源被滤掉
            pictureQueryRequest.setSpaceId(null);
        }

        QueryWrapper<Picture> queryWrapper = pictureService.getQueryWrapper(pictureQueryRequest);
        if (spaceId != null) {
            List<Long> sharedInIds = resourceSpaceApplyMapper.selectSharedBizIds(
                    ResourceTypeEnum.PICTURE.getValue(), spaceId, WorkFlowActionTypeEnum.APPROVE.getValue());
            if (!sharedInIds.isEmpty()) {
                queryWrapper.and(w -> w
                        .eq("spaceId", spaceId)
                        .or().in("id", sharedInIds));
            } else {
                queryWrapper.eq("spaceId", spaceId);
            }
        }
        Page<Picture> picturePage = pictureService.page(new Page<>(current, pageSize), queryWrapper);

        Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage);
        return ResultUtils.success(pictureVOPage);
    }


    /**
     * 分页获取图片（脱敏，给用户看）
     * 缓存到 Redis 中，提升性能，减少数据库压力，特别是对于热门图片的访问。同时也要注意缓存的更新和失效策略，确保用户看到的是最新的审核状态和图片信息。
     */
    @PostMapping("/list/page/vo/redisCache")
    public BaseResponse<Page<PictureVO>> getPictureVOListByRedisCache(@RequestBody PictureQueryRequest pictureQueryRequest) {
        ThrowUtils.throwIf(pictureQueryRequest == null, ErrorCode.PARAMS_ERROR);
        // 构建分页对象
        int current = pictureQueryRequest.getCurrent();
        int pageSize = pictureQueryRequest.getPageSize();

        // 限制爬虫
        ThrowUtils.throwIf(pageSize > 20, ErrorCode.PARAMS_ERROR, "禁止非法采集信息");

        // 首页/公共广场：公共库 + 各空间已共享且审核通过的图片
        pictureQueryRequest.setReviewStatus(ReviewStatusEnum.PASS.getValue());
        pictureQueryRequest.setVisibility(ResourceVisibilityEnum.SHARED.getValue());

        // =========== Redis 缓存逻辑 ===========
        String redisCacheValue = cacheManager.getPictureVOPageRedisCacheValue(pictureQueryRequest);
        if (redisCacheValue != null) {
            Page<PictureVO> oldCachedPage = JSONUtil.toBean(redisCacheValue, Page.class);
            return ResultUtils.success(oldCachedPage);
        }

        Page<Picture> picturePage = pictureService.page(new Page<>(current, pageSize), pictureService.getQueryWrapper(pictureQueryRequest));
        Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage);

        // 4. 缓存没有命中
        String newCacheValue = JSONUtil.toJsonStr(pictureVOPage);
        cacheManager.setPictureVOPageRedisCacheValue(pictureQueryRequest, newCacheValue);

        return ResultUtils.success(pictureVOPage);
    }
    /**
     * 分页获取图片（脱敏，给用户看）
     * 缓存到 Caffeine 中
     * Caffeine 是一个高性能的 Java 本地缓存库，适用于单机环境，可以极大地提升访问速度，减少数据库压力。
     * 与 Redis 不同，Caffeine 是内存级别的缓存，适合存储访问频率高、数据量较小的热点数据。
     * 对于图片列表这种访问频率较高的数据，可以使用 Caffeine 来缓存查询结果，从而提高响应速度和用户体验。
     * 同时也要注意缓存的更新和失效策略，确保用户看到的是最新的审核状态和图片信息。
     */
    @PostMapping("/list/page/vo/caffeineCache")
    public BaseResponse<Page<PictureVO>> getPictureVOListByCaffeineCache(@RequestBody PictureQueryRequest pictureQueryRequest) {
        ThrowUtils.throwIf(pictureQueryRequest == null, ErrorCode.PARAMS_ERROR);
        // 构建分页对象
        int current = pictureQueryRequest.getCurrent();
        int pageSize = pictureQueryRequest.getPageSize();

        // 限制爬虫
        ThrowUtils.throwIf(pageSize > 20, ErrorCode.PARAMS_ERROR, "禁止非法采集信息");

        // 首页/公共广场：公共库 + 各空间已共享且审核通过的图片
        pictureQueryRequest.setReviewStatus(ReviewStatusEnum.PASS.getValue());
        pictureQueryRequest.setVisibility(ResourceVisibilityEnum.SHARED.getValue());

        // =========== Caffeine 本地缓存逻辑 ===========
        String caffeineCacheValue
                = cacheManager.getPictureVOPageCaffeineCacheValue(pictureQueryRequest);
        if (caffeineCacheValue != null) {
            Page<PictureVO> oldCachedPage = JSONUtil.toBean(caffeineCacheValue, Page.class);
            return ResultUtils.success(oldCachedPage);
        }

        Page<Picture> picturePage = pictureService.page(new Page<>(current, pageSize), pictureService.getQueryWrapper(pictureQueryRequest));
        Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage);

        // 4. 缓存没有命中
        String newCacheValue = JSONUtil.toJsonStr(pictureVOPage);
        cacheManager.setPictureVOPageCaffeineCacheValue(pictureQueryRequest, newCacheValue);

        return ResultUtils.success(pictureVOPage);
    }

    /**
     * Caffeine + Redis 多级缓存获取脱敏图片列表
     */
    @PostMapping("/list/page/vo/multiLevelCache")
    public BaseResponse<Page<PictureVO>> getPictureVOListByMultiLevelCache(@RequestBody PictureQueryRequest pictureQueryRequest) {
        ThrowUtils.throwIf(pictureQueryRequest == null, ErrorCode.PARAMS_ERROR);
        // 构建分页对象
        int current = pictureQueryRequest.getCurrent();
        int pageSize = pictureQueryRequest.getPageSize();

        // 限制爬虫
        ThrowUtils.throwIf(pageSize > 20, ErrorCode.PARAMS_ERROR, "禁止非法采集信息");

        // 普通用户只能看到审核通过的信息
        pictureQueryRequest.setReviewStatus(ReviewStatusEnum.PASS.getValue());

        // 1. Caffeine 本地缓存逻辑
        String caffeineCacheValue
                = cacheManager.getPictureVOPageCaffeineCacheValue(pictureQueryRequest);
        if (caffeineCacheValue != null) {
            // 命中 Caffeine 缓存，直接返回
            Page<PictureVO> oldCachedPage = JSONUtil.toBean(caffeineCacheValue, Page.class);
            return ResultUtils.success(oldCachedPage);
        }
        // 2. 本地缓存没有命中，尝试从 Redis 中获取缓存
        String redisCacheValue = cacheManager.getPictureVOPageRedisCacheValue(pictureQueryRequest);
        if (redisCacheValue != null) {
            // 命中 Redis 缓存，更新 Caffeine 本地缓存，并返回结果
            cacheManager.setPictureVOPageCaffeineCacheValue(pictureQueryRequest, redisCacheValue);
            Page<PictureVO> oldCachedPage = JSONUtil.toBean(redisCacheValue, Page.class);
            return ResultUtils.success(oldCachedPage);
        }

        Page<Picture> picturePage = pictureService.page(new Page<>(current, pageSize), pictureService.getQueryWrapper(pictureQueryRequest));
        Page<PictureVO> pictureVOPage = pictureService.getPictureVOPage(picturePage);

        // 4. 多级缓存都没有命中
        String newCacheValue = JSONUtil.toJsonStr(pictureVOPage);
        cacheManager.setPictureVOPageCaffeineCacheValue(pictureQueryRequest, newCacheValue);
        cacheManager.setPictureVOPageRedisCacheValue(pictureQueryRequest, newCacheValue);

        return ResultUtils.success(pictureVOPage);
    }

    /**
     * 审核图片
     */
    @PostMapping("/review")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> reviewPicture(@RequestBody @Valid PictureReviewRequest pictureReviewRequest, HttpServletRequest request) {
        if (pictureReviewRequest == null || pictureReviewRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        pictureService.reviewPicture(pictureReviewRequest, userService.getCurrentUser(request));
        return ResultUtils.success(true);
    }


    /**
     * 批量抓取图片
     */
    @PostMapping("/upload/batch")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Integer> uploadPictureByBatch(
            @RequestBody PictureUploadByBatchRequest pictureUploadByBatchRequest,
            HttpServletRequest request
    ) {
        ThrowUtils.throwIf(pictureUploadByBatchRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getCurrentUser(request);
        int uploadCount = pictureService.uploadPictureByBatch(pictureUploadByBatchRequest, loginUser,
                request.getHeader(UploadRequestIds.HEADER), uploadClientIpResolver.resolve(request));
        return ResultUtils.success(uploadCount);
    }

    /**
     * 以图搜图接口 url 方式
     * baidu api
     */
    @PostMapping("/search/picture")
    public BaseResponse<List<ImageSearchResult>> searchPictureByPicture(@RequestBody @Valid SearchPictureByPictureRequest searchPictureByPictureRequest) {
        ThrowUtils.throwIf(searchPictureByPictureRequest == null || searchPictureByPictureRequest.getPictureId() == null, ErrorCode.PARAMS_ERROR);
        Picture picture = pictureService.getById(searchPictureByPictureRequest.getPictureId());
        if (picture == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "图片不存在");
        }
        String pictureUrl = picture.getUrl();
        // 以图搜图本就是私有空间的内容，使用 `cosManager.generatePresignedUrl()` 生成临时 URL
        List<ImageSearchResult> imageSearchResults = pictureService.searchPictureByBaiDu(pictureUrl);
        return ResultUtils.success(imageSearchResults);
    }

    /**
     * 以图搜图接口 url 方式
     * so360 api
     */
    @PostMapping("/search/picture/so360")
    public BaseResponse<List<So360ImageSearchResult>> searchPictureByPictureSo360(@RequestBody @Valid SearchPictureByPictureRequest searchPictureByPictureRequest) {
        ThrowUtils.throwIf(searchPictureByPictureRequest == null || searchPictureByPictureRequest.getPictureId() == null, ErrorCode.PARAMS_ERROR);
        Picture picture = pictureService.getById(searchPictureByPictureRequest.getPictureId());
        if (picture == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "图片不存在");
        }
        String pictureUrl = picture.getUrl();
        // 以图搜图本就是私有空间的内容，使用 `cosManager.generatePresignedUrl()` 生成临时 URL
        List<So360ImageSearchResult> imageSearchResults = pictureService.searchPictureBySo360(pictureUrl);
        return ResultUtils.success(imageSearchResults);
    }

    /**
     * 以主色调颜色搜图方式
     */
    @PostMapping("/search/color")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_VIEW)
    public BaseResponse<List<PictureVO>> searchPictureByColor(@RequestBody @Valid SearchPictureByColorRequest searchPictureByColorRequest, HttpServletRequest request) {
        ThrowUtils.throwIf(searchPictureByColorRequest == null, ErrorCode.PARAMS_ERROR);
        String picColor = searchPictureByColorRequest.getPicColor();
        Long spaceId = searchPictureByColorRequest.getSpaceId();
        User loginUser = userService.getCurrentUser(request);
        List<PictureVO> result = pictureService.searchPictureByColor(spaceId, picColor, loginUser);
        return ResultUtils.success(result);
    }

    /**
     * 批量编辑图片  空间中
     */
    @PostMapping("/edit/batch")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_EDIT)
    public BaseResponse<Boolean> editPictureByBatch(@RequestBody @Valid PictureEditByBatchRequest pictureEditByBatchRequest, HttpServletRequest request) {
        ThrowUtils.throwIf(pictureEditByBatchRequest == null, ErrorCode.PARAMS_ERROR);
        User loginUser = userService.getCurrentUser(request);
        pictureService.editPictureByBatch(pictureEditByBatchRequest, loginUser);
        return ResultUtils.success(true);
    }

    /**
     * AI 扩图
     * 创建任务
     */
    @PostMapping("/out_painting/create_task")
    @SaSpaceCheckPermission(value = SpaceUserPermissionConstant.RESOURCE_EDIT)
    public BaseResponse<CreateOutPaintingTaskResponse> createOutPaintingTask(@RequestBody @Valid CreatePictureOutPaintingTaskRequest createTaskRequest, HttpServletRequest request) {
        ThrowUtils.throwIf(createTaskRequest == null, ErrorCode.PARAMS_ERROR);
        User currentUser = userService.getCurrentUser(request);
        return ResultUtils.success(pictureService.createOutPaintingTask(createTaskRequest, currentUser));
    }

    /**
     * AI 扩图
     * 获取任务结果
     */
    @GetMapping("/out_painting/get_task_result")
    public BaseResponse<GetOutPaintingTaskResponse> getOutPaintingTaskResult(@RequestParam String taskId) {
        ThrowUtils.throwIf(StrUtil.isBlank(taskId), ErrorCode.PARAMS_ERROR);
        return ResultUtils.success(pictureService.getOutPaintingTask(taskId));
    }
}
