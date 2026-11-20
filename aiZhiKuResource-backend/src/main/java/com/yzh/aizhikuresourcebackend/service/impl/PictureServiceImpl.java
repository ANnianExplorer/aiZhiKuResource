package com.yzh.aizhikuresourcebackend.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.api.aliyun.AliYunAiApi;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.CreateOutPaintingTaskRequest;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.CreateOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.GetOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.ImageSearchApiFacade;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model.ImageSearchResult;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.SoImageSearchApiFacade;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model.So360ImageSearchResult;
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.*;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.aliKuoTu.CreatePictureOutPaintingTaskRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.UploadOperationEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import com.yzh.aizhikuresourcebackend.domain.vo.tag.TagVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.ResourceExistenceBloomFilter;
import com.yzh.aizhikuresourcebackend.manager.cache.CommonCacheManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmissionRequest;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadQuotaService;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadRequestIds;
import com.yzh.aizhikuresourcebackend.manager.upload.picture.FilePictureUpload;
import com.yzh.aizhikuresourcebackend.manager.upload.picture.PictureUploadTemplate;
import com.yzh.aizhikuresourcebackend.manager.upload.picture.UrlPictureUpload;
import com.yzh.aizhikuresourcebackend.mapper.PictureMapper;
import com.yzh.aizhikuresourcebackend.service.*;
import com.yzh.aizhikuresourcebackend.service.review.ReviewService;
import com.yzh.aizhikuresourcebackend.service.workflow.ReviewWorkflowBridge;
import com.yzh.aizhikuresourcebackend.utils.ColorSimilarUtils;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;
import org.springframework.beans.BeanUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.awt.*;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.stream.Collectors;

/**
 * @author yzh
 * @description 针对表【picture(图片)】的数据库操作Service实现
 * @createDate 2026-04-14 14:50:39
 */
@Service
@Slf4j
public class PictureServiceImpl extends ServiceImpl<PictureMapper, Picture> implements PictureService {
    @Resource
    private UserService userService;

    @Resource
    private FilePictureUpload filePictureUpload;

    @Resource
    private UrlPictureUpload urlPictureUpload;

    @Resource
    private CosManager cosManager;

    @Resource
    private SpaceService spaceService;

    @Resource
    private TransactionTemplate transactionTemplate;

    @Resource
    private AliYunAiApi aliYunAiApi;

    @Lazy
    @Resource
    private CategoryService categoryService;

    @Lazy
    @Resource
    private ResourceTagService resourceTagService;

    @Resource
    private FileAccessService fileAccessService;

    @Resource
    private UploadQuotaService uploadQuotaService;

    @Resource
    @Lazy
    private ReviewWorkflowBridge reviewWorkflowBridge;

    @Resource
    private ReviewService reviewService;

    @Lazy
    @Resource
    private WorkflowService workflowService;

    @Resource
    private CommonCacheManager commonCacheManager;

    @Resource
    private ResourceExistenceBloomFilter resourceExistenceBloomFilter;

    @Resource
    @Lazy
    private ContentViolationLogService contentSafetyScanService;

    /**
     * 上传图片
     *
     * @param inputResource        文件
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser            当前登录用户
     * @return 图片信息
     */
    // 经过模板方法之后，修改的上传图片业务逻辑，同时支持本地图片上传和URL图片文件上传
    @Override
    public PictureVO uploadPicture(/*MultipartFile multipartFile*/ Object inputResource,
                                   PictureUploadRequest pictureUploadRequest, User loginUser,
                                   UploadAdmission admission) throws InterruptedException {
        ThrowUtils.throwIf(inputResource == null, ErrorCode.PARAMS_ERROR, "图片为空！");
        final UploadAdmission quota = admission == null ? UploadAdmission.noop() : admission;
        try {
            if (quota.isAlreadyCompleted()) {
                // 同一请求 ID 已成功落库：直接返回原图片，绝不再次写 COS
                Picture existing = this.getById(quota.getExistingResourceId());
                ThrowUtils.throwIf(existing == null, ErrorCode.NOT_FOUND_ERROR, "原上传请求对应的图片不存在");
                return getPictureVO(existing, null);
            }
            return doUploadPicture(inputResource, pictureUploadRequest, loginUser, quota);
        } catch (RuntimeException e) {
            uploadQuotaService.release(quota, "picture upload failed: " + e.getClass().getSimpleName());
            throw e;
        }
    }

    /**
     * 图片上传主流程：额度凭证的确认/释放由 {@link #uploadPicture} 统一收口。
     */
    private PictureVO doUploadPicture(Object inputResource, PictureUploadRequest pictureUploadRequest,
                                      User loginUser, UploadAdmission quota) throws InterruptedException {
        Long spaceId = pictureUploadRequest.getSpaceId();
        // 不为空就是私有空间，空就是公共空间，不需要校验权限
        if (spaceId != null) {
            // todo 后续为了区分查看图片属于哪个空间，会考虑增加空间类型字段或者新建表来存空间中的图片信息
            // 如果有空间 id，就要判断空间是否存在
            Space space = spaceService.getById(spaceId);
            ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
            // 校验权限，已经通过Sa-Token注解进行校验，这里就不需要再校验了
//            if (!loginUser.getId().equals(space.getUserId())) {
//                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无空间权限");
//            }
            if (space.getTotalCount() >= space.getMaxCount()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间条数不足");
            }
            if (space.getTotalSize() >= space.getMaxSize()) {
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间容量不足");
            }
        }

        // 1. 用户是否登录
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        // 2. 判断是否是首次上传
        Long pictureId = null;
        if (pictureUploadRequest.getId() != null) {
            pictureId = pictureUploadRequest.getId();
        }
        Picture oldPicture = this.getById(pictureId);
        if (pictureId != null) {
            // 说明是更新图片，先查询数据库，判断图片是否存在
            ThrowUtils.throwIf(oldPicture == null, ErrorCode.PARAMS_ERROR, "图片不存在");
            // 增加权限校验，仅本人或管理员可以编辑更新图片
            // 已经通过Sa-Token注解进行校验，这里就不需要再校验了
//            if (!loginUser.getId().equals(this.getById(pictureId).getUserId()) && !userService.isAdmin(loginUser)) {
//                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权限操作");
//            }
            // 如果是更新图片，还要校验一下，前后的空间id是否一致
            // 取oldSpaceId
            Space oldSpace = spaceService.getById(oldPicture.getSpaceId());
            if (spaceId == null) {
                if (oldSpace != null) {
                    spaceId = oldSpace.getId() == null ? null : oldSpace.getId();
                }
            } else {
                if (ObjUtil.notEqual(oldSpace.getId(), spaceId)) {
                    throw new BusinessException(ErrorCode.OPERATION_ERROR, "空间 id 不一致");
                }
            }
            // 如果是更新图片，那么就要清理旧的图片文件（异步）
            this.clearPictureFile(oldPicture);
        }
        // 3. 上传图片到COS
        //==== 3.1 按照空间划分目录 ====
        // 公共图库的上传到public目录下，而私有空间的上传到private目录下
        String uploadPicPrefix = String.format("public/%s", loginUser.getId());
        if (spaceId != null) {
            Space space = spaceService.getById(spaceId);
            if (space.getSpaceType() == 1) {
                uploadPicPrefix = String.format("teamSpace/%s", spaceId);
            } else {
                uploadPicPrefix = String.format("privateSpace/%s", spaceId);
            }
        }
        // 超时预占恢复：先清理上一轮可能已写入的孤儿对象
        if (StrUtil.isNotBlank(quota.getPreviousObjectKey())) {
            cosManager.deleteObjectQuietly(quota.getPreviousObjectKey());
        }
        // ! 要根据图片的来源分配到具体的上传逻辑
        PictureUploadTemplate pictureUploadTemplate = filePictureUpload;
        if (inputResource instanceof String) {
            // 如果是 URL 链接的方式
            pictureUploadTemplate = urlPictureUpload;
        }
        UploadPictureResultParsing pictureResultParsing = pictureUploadTemplate.uploadPicture(inputResource, uploadPicPrefix);
        uploadQuotaService.markObjectKey(quota, fileAccessService.toCosKey(pictureResultParsing.getUrl()));
        //UploadPictureResultParsing resultParsing = fileManager.uploadPicture(multipartFile, uploadPicPrefix);
        // 4. 保存图片信息到数据库
        // 获取图片信息
        Picture picture = getPicture(loginUser, pictureResultParsing, pictureId, pictureUploadRequest, spaceId);

        // 5. 通过事务控制来完成图片保存和空间信息的更新（如果有空间的话）
        Long finalSpaceId = spaceId;

        Long oldPictureSize = 0L;
        if (oldPicture != null) {
            oldPictureSize = oldPicture.getPicSize();
        }
        Long finalOldPictureSize = oldPictureSize;

        transactionTemplate.execute(status -> {
            boolean save = this.saveOrUpdate(picture);
            ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "保存图片信息失败");
            // 与资源落库同一事务：结算实际字节（URL 导入会把预占的单张上限回补为实际大小）
            uploadQuotaService.confirm(quota, picture.getPicSize() == null ? 0L : picture.getPicSize(),
                    picture.getId());

            if (finalSpaceId != null) {
//                // 更新空间额度信息
//                boolean update = spaceService.lambdaUpdate()
//                        .eq(Space::getId, finalSpaceId)
//                        .setSql("totalSize = totalSize + " + picture.getPicSize() + " - " + finalOldPictureSize)
//                        .setSql("totalCount = totalCount + " + (finalOldPictureSize == 0 ? 1 : 0))
//                        .update();
//                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
                long deltaBytes = picture.getPicSize() - finalOldPictureSize;
                int deltaCount = finalOldPictureSize == 0 ? 1 : 0;

                // 关键改动：容量校验 + 累加更新合并为一条原子 SQL，
                // WHERE totalSize + delta <= maxSize 保证并发上传时不会突破容量上限
                boolean spaceUpdated = spaceService.updateSpaceUsedSize(finalSpaceId, deltaBytes, deltaCount);
                // 事务内抛异常自动回滚文档落库，事务外由上层 catch 触发 COS 对象清理
                ThrowUtils.throwIf(!spaceUpdated, ErrorCode.OPERATION_ERROR, "空间容量不足，上传失败");
            }
            return true;
        });
        // ↓ 新增：失效资源信息缓存（新上传无旧缓存，invalidate 无害）
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.PICTURE.getValue() + ":" + picture.getId(),
                CommonCacheManager.CacheLevel.BOTH
        );
        // ↑ 新增: 布隆过滤器登记，避免查询"确实不存在"的资源 ID 时反复穿透缓存打到 DB。
        resourceExistenceBloomFilter.register(ResourceTypeEnum.PICTURE.getValue(), picture.getId());
        // 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
        reviewWorkflowBridge.bridgeAfterCommit(picture, loginUser.getId(), null);

        // Layer 0：新文件落库后触发内容安全扫描（覆盖首次上传 + 换文件重传；
        // 编辑元数据不换文件，不再重复扫——见旧 editPicture 的 scanAsync 移除）
        // ⚠️ 2026-08-07 修复：纯 COS key 转公网访问 URL（resolveAccessUrl：公开→CDN 直链 / 私有→预签名 2h / 外部→直通），
        //    否则 IMS 云端无法下载图片（ResourceUnavailable.ImageDownloadError 截图复现）
        contentSafetyScanService.scanAsync(
                ResourceTypeEnum.PICTURE.getValue(),
                picture.getId(),
                List.of(fileAccessService.resolveAccessUrl(picture.getUrl(), reviewService.isResourcePublic(picture))),
                "image"
        );

        return getPictureVO(picture, null);
    }

    /**
     * 获取图片信息
     *
     * @param loginUser     当前登录用户
     * @param resultParsing 图片上传结果解析信息
     * @param pictureId     图片id
     * @return 图片信息
     */
    public Picture getPicture(User loginUser, UploadPictureResultParsing resultParsing,
                              Long pictureId, PictureUploadRequest pictureUploadRequest,
                              Long spaceId) {
        Picture picture = new Picture();
        // 不管是不是首次上传，都要保存图片的基本信息
        String picUrl = resultParsing.getUrl();
        if (pictureUploadRequest.getFileUrl() != null) { // 这个是 url 链接上传
            picUrl = pictureUploadRequest.getFileUrl();
        }
        picture.setUrl(picUrl);
        String picName = resultParsing.getPicName();
        if (pictureUploadRequest.getPicName() != null) {
            picName = pictureUploadRequest.getPicName();
        }
        picture.setName(picName);
        picture.setPicSize(resultParsing.getPicSize());
        picture.setPicWidth(resultParsing.getPicWidth());
        picture.setPicHeight(resultParsing.getPicHeight());
        picture.setPicScale(resultParsing.getPicScale());
        picture.setPicFormat(resultParsing.getPicFormat());

        // 获取图片颜色
        picture.setPicColor(resultParsing.getPicColor());

        // 添加缩略图信息
        picture.setThumbnailUrl(resultParsing.getThumbnailUrl());

        // 添加用户信息
        picture.setUserId(loginUser.getId());

        // 添加空间信息
        picture.setSpaceId(spaceId);
        // 设置可见性：上传请求中的 visibility 优先，否则按空间类型取默认值
        if (StrUtil.isNotBlank(pictureUploadRequest.getVisibility())) {
            String vis = pictureUploadRequest.getVisibility();
            ThrowUtils.throwIf(!ResourceVisibilityEnum.getValues().contains(vis),
                    ErrorCode.PARAMS_ERROR, "visibility 非法值");
            reviewService.validateVisibility(vis, spaceId);
            picture.setVisibility(vis);
        } else if (picture.getVisibility() == null) {
            picture.setVisibility(reviewService.resolveDefaultVisibility(spaceId));
        }
        // 添加审核信息
        reviewService.fillReviewInfo(picture, loginUser);

        // 5. 如果是更新
        if (pictureId != null) {
            // 要加入更多的字段信息
            picture.setId(pictureId);
            picture.setEditTime(new Date());
        }
        return picture;
    }

    /**
     * 获取图片封装的方法，可以为原有的图片关联创建用户的信息
     *
     * @param picture 图片
     * @param request 请求
     * @return 图片信息
     */
    @Override
    public PictureVO getPictureVO(Picture picture, HttpServletRequest request) {
        // 获取当前用户信息
        PictureVO pictureVO = PictureVO.objToVo(picture);
        Long userId = picture.getUserId();
        if (userId != null && userId > 0) {
            // 将User转为UserVO
            UserVO userVO = userService.getUserVO(userService.getById(userId));
            // 封装图片信息
            pictureVO.setUser(userVO);
        }
        // 7/24 更新：URL 路由保护，不暴露原始存储路径
        boolean isPublic = reviewService.isResourcePublic(picture);
        pictureVO.setUrl(null);
        pictureVO.setThumbnailUrl(null);
        pictureVO.setAccessUrl(fileAccessService.resolveAccessUrl(picture.getUrl(), isPublic));
        pictureVO.setThumbnailUrl(fileAccessService.getAccessUrl(picture.getThumbnailUrl(), isPublic));
        return pictureVO;
    }

    /**
     * 封装删除业务逻辑
     *
     * @param pictureId 图片id
     * @param loginUser 当前登录用户
     */
    @Override
    public void deletePicture(Long pictureId, User loginUser) {
        // 判断是否存在
        Picture oldPicture = this.getById(pictureId);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");
        // 校验权限，已经改为Sa-Token注解进行校验
        // this.checkPictureSpaceAuth(loginUser, oldPicture);

        // 5. 通过事务控制来完成删除和空间信息的更新（如果有空间的话）
        transactionTemplate.execute(status -> {
            // 操作数据库
            boolean result = this.removeById(pictureId);
            if (result) {
                log.info("删除图片成功，id = {}", pictureId);
                // 删除资源
                this.clearPictureFile(oldPicture);
            } else {
                log.error("删除图片失败，id = {}", pictureId);
                throw new BusinessException(ErrorCode.OPERATION_ERROR, "删除图片失败");
            }
            // 更新空间额度信息（仅空间内图片）
            if (oldPicture.getSpaceId() != null) {
                boolean update = spaceService.lambdaUpdate()
                        .eq(Space::getId, oldPicture.getSpaceId())
                        .setSql("totalSize = totalSize - " + oldPicture.getPicSize())
                        .setSql("totalCount = totalCount - 1")
                        .update();
                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
            }

            // todo 更新 分类表中的资源数量，后续可以考虑优化一下
            return true;
        });
        // 新增：失效资源信息缓存（资源已删除，避免后续命中脏缓存）
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.PICTURE.getValue() + ":" + pictureId,
                CommonCacheManager.CacheLevel.BOTH
        );
        // 资源已物理删除，联动取消其可能存在的在途审核工作流，避免审核队列出现"僵尸审核"
        // 详见 Z-plan/D-upgrade/audit 审查报告 §2.4
        workflowService.cancelPendingWorkflow(ResourceTypeEnum.PICTURE.getValue(), pictureId, "资源已删除");
    }

    /**
     * 封装用户编辑业务逻辑
     *
     * @param pictureEditRequest 图片编辑请求
     * @param loginUser          当前登录用户
     */
    @Override
    public void editPicture(PictureEditRequest pictureEditRequest, User loginUser) {
        // 判断是否存在
        Picture oldPicture = this.getById(pictureEditRequest.getId());
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");

        // 必须在 copyProperties 覆盖字段之前捕获旧可见性，否则 copyProperties 会先把请求里的新 visibility
        // 覆盖到 oldPicture 上，导致后面"捕获旧值"读到的其实是新值（会让 fillReviewInfo 误判为
        // "已经是 shared 且已审核通过"而跳过审核，即使这次编辑实际上是从 private/team 改成 shared）
        final String prevVisibility = oldPicture.getVisibility();

        // 在此处将实体类和 DTO 进行转换
        // Picture picture = new Picture();
        BeanUtils.copyProperties(pictureEditRequest, oldPicture);
        // 注意将 list 转为 string
        List<String> tags = pictureEditRequest.getTags();
        // =========== 引入了标签 功能后，编辑图片时需要将标签列表转换为 JSON 字符串 ===========
        // 只要 tags 不为 null 就调用（包括空列表） 不判断.isEmpty()
        if (tags != null) {
            ResourceTagSetRequest setResourceTagsRequest = new ResourceTagSetRequest();
            setResourceTagsRequest.setTags(tags);
            setResourceTagsRequest.setTargetId(oldPicture.getId());
            setResourceTagsRequest.setTargetType(ResourceTypeEnum.PICTURE.getValue());
            resourceTagService.setResourceTags(setResourceTagsRequest, loginUser.getId());
            oldPicture.setTags(JSONUtil.toJsonStr(tags));
        }

        // 如果传了 categoryId，同步更新 category 名称
        if (oldPicture.getCategoryId() != null) {
            Category category = categoryService.getById(oldPicture.getCategoryId());
            if (category != null) {
                oldPicture.setCategory(category.getName());
            }
        }
        // 设置编辑时间
        oldPicture.setEditTime(new Date());
        // 数据校验
        validPicture(oldPicture);
        // 权限校验，已经改为Sa-Token注解进行校验
        // checkPictureSpaceAuth(loginUser, oldPicture);

        // 可见性校验（prevVisibility 已在方法开头、copyProperties 之前捕获）
        String visibility = pictureEditRequest.getVisibility();
        if (StrUtil.isNotBlank(visibility)) {
            ThrowUtils.throwIf(!ResourceVisibilityEnum.getValues().contains(visibility),
                    ErrorCode.PARAMS_ERROR, "visibility 非法值");
            reviewService.validateVisibility(visibility, oldPicture.getSpaceId());
            oldPicture.setVisibility(visibility);
        }
        // 添加审核信息（编辑场景：传 prevVisibility 避免已审核通过的资源被重新打回 REVIEWING）
        reviewService.fillReviewInfo(oldPicture, loginUser, prevVisibility);
        // 操作数据库
        // 编辑元信息不删 COS 文件（文件变更走 uploadPicture 的 clearPictureFile）
        transactionTemplate.execute(status -> {
            boolean ok = this.updateById(oldPicture);
            ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑图片失败");
            return true;
        });

        // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
        reviewWorkflowBridge.bridgeAfterCommit(oldPicture, loginUser.getId(), prevVisibility);

        // 新增：失效资源信息缓存
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.PICTURE.getValue() + ":" + oldPicture.getId(),
                CommonCacheManager.CacheLevel.BOTH
        );
    }

    /**
     * // 在做分页查询图片时，会关联到用户的信息，如果不做优化的话，每个图片都会调用getPictureVO
     * 也就是说，每个图片的查询都会去查一次用户表，如果图片很多的话，就会有很多的查询用户表的请求，性能就会很差。
     * ===小优化===
     * 不是针对每条数据都查询一次用户，
     * 而是先获取到要查询的用户 id 列表，只发送一次查询用户表的请求，
     * 再将查到的值设置到图片对象中
     */
    /**
     * 获取图片列表封装的方法，可以为原有的图片关联创建用户的信息
     *
     * @param picturePage 图片分页信息
     * @return 图片列表
     */
    @Override
    public Page<PictureVO> getPictureVOPage(Page<Picture> picturePage) {
        // 定义返回值
        Page<PictureVO> pictureVOPage = new Page<>(picturePage.getCurrent(), picturePage.getSize(), picturePage.getTotal());
        // 获取列表信息
        List<Picture> pictureList = picturePage.getRecords();// 获取当前页的数据
        // 如果列表为空，直接返回
        if (CollUtil.isEmpty(pictureList)) {
            return pictureVOPage;
        }

        // 优化：不是针对每条数据都查询一次用户，而是先获取到要查询的用户 id 列表，只发送一次查询用户表的请求，再将查到的值设置到图片对象中
        // 先获取userId集合（去重）
        Set<Long> userIdSet = pictureList.stream()
                .map(Picture::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        // 根据userId集合查询用户信息，得到一个Map，key是userId，value是User对象
        Map<Long, List<User>> userMap = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.groupingBy(User::getId, Collectors.toList()));

        // 批量查标签（一次 IN 查询，解决 N+1，对齐 VideoServiceImpl.getVideoVOPage()）
        List<Long> pictureIds = pictureList.stream().map(Picture::getId).toList();
        Map<Long, List<TagVO>> tagMap =
                resourceTagService.getResourceTagsBatch(ResourceTypeEnum.PICTURE.getValue(), pictureIds);

        // 然后根据这个Map来完成返回值的写入 即写入 userVO + 标签 + 设置图片访问地址
        List<PictureVO> pictureVOList = pictureList.stream()
                .map(pic -> {
                    PictureVO vo = PictureVO.objToVo(pic);
                    Long uid = vo.getUserId();
                    User user = null;
                    if (userMap.containsKey(uid)) {
                        List<User> users = userMap.get(uid);// 得到user列表（其实就是1个）
                        user = users.get(0);
                    }
                    vo.setUser(userService.getUserVO(user));
                    // 批量查标签（TagVO → String），解决 N+1；未命中则保留 objToVo 从 JSON 解析的 tags
                    List<TagVO> batchTags = tagMap.get(pic.getId());
                    if (CollUtil.isNotEmpty(batchTags)) {
                        vo.setTags(batchTags.stream().map(TagVO::getName).collect(Collectors.toList()));
                    }
                    // 设置图片访问地址（与 getPictureVO() 一致）
                    boolean isPublic = reviewService.isResourcePublic(pic);
                    vo.setUrl(null);
                    vo.setThumbnailUrl(null);
                    vo.setAccessUrl(fileAccessService.resolveAccessUrl(pic.getUrl(), isPublic));
                    vo.setThumbnailUrl(fileAccessService.getAccessUrl(pic.getThumbnailUrl(), isPublic));
                    return vo;
                })
                .toList();

        pictureVOPage.setRecords(pictureVOList);
        return pictureVOPage;
    }


    /**
     * 校验图片信息
     *
     * @param picture 图片信息
     */
    @Override
    public void validPicture(Picture picture) {
        ThrowUtils.throwIf(picture == null, ErrorCode.PARAMS_ERROR);
        // 从对象中取值
        Long id = picture.getId();
        String url = picture.getUrl();
        String introduction = picture.getIntroduction();
        // 修改数据时，id 不能为空，有参数则校验
        ThrowUtils.throwIf(ObjUtil.isNull(id), ErrorCode.PARAMS_ERROR, "id 不能为空");
        if (StrUtil.isNotBlank(url)) {
            ThrowUtils.throwIf(url.length() > 1024, ErrorCode.PARAMS_ERROR, "url 过长");
        }
        if (StrUtil.isNotBlank(introduction)) {
            ThrowUtils.throwIf(introduction.length() > 800, ErrorCode.PARAMS_ERROR, "简介过长");
        }
    }

    /**
     * 搜索图片
     *
     * @param spaceId   空间id
     * @param picColor  图片颜色
     * @param loginUser 登录用户
     * @return 图片列表
     */
    @Override
    public List<PictureVO> searchPictureByColor(Long spaceId, String picColor, User loginUser) {
        // 1. 校验参数
        ThrowUtils.throwIf(spaceId == null || StrUtil.isBlank(picColor), ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);

        // 2. 校验权限
        Space space = spaceService.getById(spaceId);// 判断空间是否存在
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if (ObjUtil.notEqual(space.getUserId(), loginUser.getId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无空间权限");
        }
        // 3. 获取图片列表
        List<Picture> pictureList = this.lambdaQuery()
                .eq(Picture::getSpaceId, spaceId)
                .isNotNull(Picture::getPicColor)
                .list();

        if (CollUtil.isEmpty(pictureList)) {
            return Collections.emptyList();
        }
        // 4. 查询数据库，计算相似度
        Color searchPicColor = Color.decode(picColor);// 搜索图片颜色转为Color对象
        // 4. 查询数据库，计算相似度 → sort + limit + URL 路由 → 一个 stream 完成
        List<PictureVO> sortedPictures = pictureList.stream()
                .sorted(Comparator.comparingDouble(
                        picture -> {
                            String getPicColor = picture.getPicColor();
                            if (StrUtil.isBlank(getPicColor)) {
                                return Double.MAX_VALUE;// 如果图片颜色为空，则相似度为最大值，排在最后
                            }
                            Color picturePicColor = Color.decode(getPicColor);
                            // 计算相似度，返回负数是为了让相似度高的排在前面，因为默认是升序排序
                            return -ColorSimilarUtils.calculateSimilarity(searchPicColor, picturePicColor);
                        }))
                .limit(8) // 取相似度最高的8张图片
                .map(pic -> {
                    PictureVO vo = PictureVO.objToVo(pic);
                    boolean isPublic = reviewService.isResourcePublic(pic);
                    vo.setUrl(null);
                    vo.setThumbnailUrl(null);
                    vo.setAccessUrl(fileAccessService.resolveAccessUrl(pic.getUrl(), isPublic));
                    vo.setThumbnailUrl(fileAccessService.getAccessUrl(pic.getThumbnailUrl(), isPublic));
                    return vo;
                })
                .toList();

        // 5. 返回结果
        return sortedPictures;
    }

    /**
     * 图片批量编辑
     *
     * @param pictureUploadByBatchRequest 图片批量编辑请求
     * @param loginUser                   登录用户
     */
    @Override
    public void editPictureByBatch(PictureEditByBatchRequest pictureEditByBatchRequest, User loginUser) {
        List<Long> pictureIdList = pictureEditByBatchRequest.getPictureIdList();
        Long spaceId = pictureEditByBatchRequest.getSpaceId();
        String category = pictureEditByBatchRequest.getCategory();
        List<String> tags = pictureEditByBatchRequest.getTags();

        // 1. 校验参数
        ThrowUtils.throwIf(spaceId == null || CollUtil.isEmpty(pictureIdList), ErrorCode.PARAMS_ERROR);
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NO_AUTH_ERROR);
        // 2. 校验空间权限
        Space space = spaceService.getById(spaceId);
        ThrowUtils.throwIf(space == null, ErrorCode.NOT_FOUND_ERROR, "空间不存在");
        if (ObjUtil.notEqual(space.getUserId(), loginUser.getId())) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "没有空间访问权限");
        }
        // 3. 获取图片列表
        List<Picture> pictureList = this.lambdaQuery()
                .select(Picture::getId, Picture::getSpaceId)// 仅查询id和spaceId字段
                .eq(Picture::getSpaceId, spaceId)
                .in(Picture::getId, pictureIdList)
                .list();
        if (CollUtil.isEmpty(pictureList)) {
            return;
        }
        // 4. 更新分类和标签
        pictureList.forEach(
                picture -> {
                    if (StrUtil.isNotBlank(category)) {
                        picture.setCategory(category);
                    }
                    if (CollUtil.isNotEmpty(tags)) {
                        picture.setTags(JSONUtil.toJsonStr(tags));
                    }
                }
        );
        // 5. 重命名
        String nameRule = pictureEditByBatchRequest.getNameRule();
        fillPictureWithNameRule(pictureList, nameRule);

        // 6. 更新数据库
        boolean update = this.updateBatchById(pictureList);
        ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "批量编辑图片失败");

        // 新增：批量失效资源信息缓存（有标题变更的场景）
        for (Picture picture : pictureList) {
            commonCacheManager.invalidate(
                    CommonCacheManager.CACHE_RESOURCE_INFO,
                    ResourceTypeEnum.PICTURE.getValue() + ":" + picture.getId(),
                    CommonCacheManager.CacheLevel.LOCAL
            );
        }
    }

    /**
     * 创建外部绘画任务（扩图）
     *
     * @param createOutPaintingTaskRequest 创建外部绘画任务请求
     * @param loginUser                    登录用户
     * @return 创建外部绘画任务响应
     */
    @Override
    public CreateOutPaintingTaskResponse createOutPaintingTask(CreatePictureOutPaintingTaskRequest createPictureOutPaintingTaskRequest, User loginUser) {
        // 1. 校验参数
        CreateOutPaintingTaskRequest.Parameters parameters = createPictureOutPaintingTaskRequest.getParameters();
        Long pictureId = createPictureOutPaintingTaskRequest.getPictureId();
        ThrowUtils.throwIf(pictureId == null || parameters == null, ErrorCode.PARAMS_ERROR);

        // 2. 校验权限
        Picture picture =
                Optional.ofNullable(this.getById(pictureId))
                        .orElseThrow(
                                () -> new BusinessException(ErrorCode.NOT_FOUND_ERROR, "图片不存在")
                        );
        // 权限校验，已经改为Sa-Token注解进行校验
        //this.checkPictureSpaceAuth(loginUser, picture);

        // 3. 创建外部绘画任务
        CreateOutPaintingTaskRequest createOutPaintingTaskRequest = new CreateOutPaintingTaskRequest();
        CreateOutPaintingTaskRequest.Input input = new CreateOutPaintingTaskRequest.Input();
        input.setImageUrl(fileAccessService.resolveAccessUrl(picture.getUrl(), true));
        createOutPaintingTaskRequest.setInput(input);
        createOutPaintingTaskRequest.setParameters(parameters);

        // 创建任务
        return aliYunAiApi.createOutPaintingTask(createOutPaintingTaskRequest);

    }

    /**
     * 获取外部绘画任务
     *
     * @param taskId 任务ID
     * @return 获取外部绘画任务响应
     */
    @Override
    public GetOutPaintingTaskResponse getOutPaintingTask(String taskId) {
        return aliYunAiApi.getOutPaintingTask(taskId);
    }

    /**
     * 根据规则重命名图片
     *
     * @param pictureList 图片列表
     * @param nameRule    重命名规则
     */
    private void fillPictureWithNameRule(List<Picture> pictureList, String nameRule) {
        if (StrUtil.isBlank(nameRule) || CollUtil.isEmpty(pictureList)) {
            return;
        }
        // 规则中必须包含{序号}，否则无法批量重命名
        long count = 1;
        try {
            for (Picture picture : pictureList) {
                String pictureName = nameRule.replaceAll("\\{序号}", String.valueOf(count++));
                picture.setName(pictureName);
            }
        } catch (Exception e) {
            log.error("图片名称批量编辑错误", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "图片名称批量编辑错误");
        }
    }

    /**
     * 获取查询条件
     *
     * @param pictureQueryRequest 查询条件
     * @return 查询条件
     */
    @Override
    public QueryWrapper<Picture> getQueryWrapper(PictureQueryRequest pictureQueryRequest) {
        QueryWrapper<Picture> queryWrapper = new QueryWrapper<>();
        if (pictureQueryRequest == null) {
            return queryWrapper;
        }
        // 从对象中取值
        Long id = pictureQueryRequest.getId();
        String name = pictureQueryRequest.getName();
        String introduction = pictureQueryRequest.getIntroduction();
        String category = pictureQueryRequest.getCategory();
        Long categoryId = pictureQueryRequest.getCategoryId();
        List<String> tags = pictureQueryRequest.getTags();
        Long picSize = pictureQueryRequest.getPicSize();
        Integer picWidth = pictureQueryRequest.getPicWidth();
        Integer picHeight = pictureQueryRequest.getPicHeight();
        Double picScale = pictureQueryRequest.getPicScale();
        String picFormat = pictureQueryRequest.getPicFormat();
        String searchText = pictureQueryRequest.getSearchText();
        Long userId = pictureQueryRequest.getUserId();
        Long spaceId = pictureQueryRequest.getSpaceId();

        String visibility = pictureQueryRequest.getVisibility();

        boolean isPublic = pictureQueryRequest.isBePublic();
        boolean isSpace = pictureQueryRequest.isBeSpace();
        Date startEditTime = pictureQueryRequest.getStartEditTime();
        Date endEditTime = pictureQueryRequest.getEndEditTime();

        String sortField = pictureQueryRequest.getSortField();
        String sortOrder = pictureQueryRequest.getSortOrder();

        // 创建查询条件
        queryWrapper.eq(ObjectUtil.isNotEmpty(id), "id", id);
        queryWrapper.eq(ObjectUtil.isNotEmpty(userId), "userId", userId);
        queryWrapper.eq(ObjectUtil.isNotEmpty(spaceId), "spaceId", spaceId);
        queryWrapper.isNull(isPublic, "spaceId");// 如果是公共图库，则spaceId为null
        queryWrapper.eq(ObjectUtil.isNotEmpty(visibility), "visibility", visibility);
        // ⚠️ 2026-08-07 修复：原 isNull(isSpace, "reviewerName") 用"无审核人"近似空间图——
        // 违规图被 AI 标记 reviewerName 后（rejectResource）空间查询被过滤（id+spaceId 组合查不到），
        // 人工审核过的空间图同样漏查。空间语义 = spaceId 非空，改用 isNotNull
        queryWrapper.isNotNull(isSpace, "spaceId");// 私有图库：spaceId 非空
        queryWrapper.eq(ObjectUtil.isNotEmpty(picSize), "picSize", picSize);
        queryWrapper.eq(ObjectUtil.isNotEmpty(picWidth), "picWidth", picWidth);
        queryWrapper.eq(ObjectUtil.isNotEmpty(picHeight), "picHeight", picHeight);
        queryWrapper.eq(ObjectUtil.isNotEmpty(picScale), "picScale", picScale);
        queryWrapper.like(StrUtil.isNotBlank(introduction), "introduction", introduction);
        queryWrapper.like(StrUtil.isNotBlank(name), "name", name);
        queryWrapper.like(StrUtil.isNotBlank(category), "category", category);
        queryWrapper.eq(ObjectUtil.isNotEmpty(categoryId), "categoryId", categoryId);
        queryWrapper.like(StrUtil.isNotBlank(picFormat), "picFormat", picFormat);
        queryWrapper.ge(ObjUtil.isNotEmpty(startEditTime), "editTime", startEditTime);
        queryWrapper.lt(ObjUtil.isNotEmpty(endEditTime), "editTime", endEditTime);

        // regin 审核相关
        Integer reviewStatus = pictureQueryRequest.getReviewStatus();
        String reviewMessage = pictureQueryRequest.getReviewMessage();
        Long reviewerId = pictureQueryRequest.getReviewerId();
        String reviewerName = pictureQueryRequest.getReviewerName();
        queryWrapper.like(StrUtil.isNotBlank(reviewerName), "reviewerName", reviewerName);
        queryWrapper.eq(ObjUtil.isNotEmpty(reviewStatus), "reviewStatus", reviewStatus);
        queryWrapper.like(StrUtil.isNotBlank(reviewMessage), "reviewMessage", reviewMessage);
        queryWrapper.eq(ObjUtil.isNotEmpty(reviewerId), "reviewerId", reviewerId);
        // endregion

        // searchText，模糊搜索，同时支持name、introduction
        if (StrUtil.isNotBlank(searchText)) {
            queryWrapper.and(
                    wrapper -> wrapper.like("name", searchText)
                            .or()
                            .like("introduction", searchText)
            );
        }

        // tags 标签要转换一下，因为请求类是List<String>，数据库是String，所以要转换一下
        if (CollUtil.isNotEmpty(tags)) {
            tags.forEach(tag -> {
                queryWrapper.like(StrUtil.isNotBlank(tag), "tags", "\"" + tag + "\"");
            });
        }

        // 排序
        // 如果 sortField 不为空，就按 sortField 排序；如果 sortOrder 是 "ascend" 就升序，否则降序。
        queryWrapper.orderBy(StrUtil.isNotBlank(sortField), "ascend".equals(sortOrder), sortField);

        return queryWrapper;
    }

    /**
     * 图片审核
     *
     * @param pictureReviewRequest 图片审核请求
     * @param loginUser            当前登录用户
     */
    @Override
    public void reviewPicture(PictureReviewRequest pictureReviewRequest, User loginUser) {
        // 1. 进行参数校验
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        Long pictureId = pictureReviewRequest.getId();
        Integer reviewStatus = pictureReviewRequest.getReviewStatus();
        ReviewStatusEnum reviewStatusEnum = ReviewStatusEnum.getEnumByValue(reviewStatus);
        ThrowUtils.throwIf(pictureId == null || ReviewStatusEnum.REVIEWING.equals(reviewStatusEnum), ErrorCode.PARAMS_ERROR, "参数错误");

        // 2. 获取图片信息
        Picture oldPicture = this.getById(pictureId);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR, "图片不存在");


        // 3. 请勿重复审核
        if (oldPicture.getReviewStatus().equals(reviewStatus)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "请勿重复审核");
        }

        // 4. 管理员审核
        Picture picture = new Picture();
        BeanUtils.copyProperties(pictureReviewRequest, picture);
        picture.setReviewerId(loginUser.getId());
        picture.setReviewerName(loginUser.getUserName());
        picture.setReviewTime(new Date());
        boolean review = this.updateById(picture);

        ThrowUtils.throwIf(!review, ErrorCode.OPERATION_ERROR, "图片审核失败");
    }

    /**
     * 批量上传图片
     *
     * @param pictureUploadByBatchRequest 图片上传请求
     * @param loginUser                   当前登录用户
     * @return 成功创建的图片数
     */
    @Override
    public Integer uploadPictureByBatch(PictureUploadByBatchRequest pictureUploadByBatchRequest, User loginUser,
                                        String requestId, String clientIp) {
        // 1. 参数校验
        Integer count = pictureUploadByBatchRequest.getCount();
        ThrowUtils.throwIf(count <= 0 || count > 20, ErrorCode.PARAMS_ERROR, "参数错误，count 必须在 1-20 之间");
        String searchText = pictureUploadByBatchRequest.getSearchText();

        // 2. 抓取内容
        String fetchUrl = String.format("https://cn.bing.com/images/async?q=%s&mmasync=1", searchText);
        Document document;
        try {
            document = Jsoup.connect(fetchUrl).get();
        } catch (IOException e) {
            log.error("抓取图片页面失败", e);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "抓取图片页面失败");
        }
        // 3. 解析内容，获取图片信息
        Element div = document.getElementsByClass("dgControl").first();
        if (ObjUtil.isNull(div)) {
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "获取元素失败");
        }
        Elements imgElementList = div.select("img.mimg");
        int uploadCount = 0;
        int itemIndex = 0;
        // 批量每张派生独立请求 ID，并按张扣减频控/额度（“批量按张扣额”）
        String baseRequestId = UploadRequestIds.normalize(requestId);
        for (Element imgElement : imgElementList) {
            int currentIndex = itemIndex++;
            String fileUrl = imgElement.attr("src");
            if (StrUtil.isBlank(fileUrl)) {
                log.info("当前链接为空，已跳过: {}", fileUrl);
                continue;
            }
            // 4. 处理图片上传地址，防止出现转义问题
            int questionMarkIndex = fileUrl.indexOf("?");
            if (questionMarkIndex > -1) {
                fileUrl = fileUrl.substring(0, questionMarkIndex);
            }
            String namePrefix = pictureUploadByBatchRequest.getNamePrefix();
            if (StrUtil.isBlank(namePrefix)) {
                namePrefix = searchText;
            }
            // 5. 上传图片
            PictureUploadRequest pictureUploadRequest = new PictureUploadRequest();
            if (StrUtil.isNotBlank(namePrefix)) {
                pictureUploadRequest.setPicName(namePrefix + "*" + (uploadCount + 1));
            }
            try {
                UploadAdmission admission = uploadQuotaService.begin(UploadAdmissionRequest.builder()
                        .userId(loginUser.getId())
                        .admin(true) // /picture/upload/batch 仅管理员可用
                        .requestId(UploadRequestIds.derive(baseRequestId, currentIndex))
                        .resourceType(ResourceTypeEnum.PICTURE.getValue())
                        .operation(UploadOperationEnum.BATCH_ITEM)
                        .fingerprintSource(fileUrl)
                        .fileName(fileUrl)
                        .clientIp(clientIp)
                        .build());
                PictureVO pictureVO = this.uploadPicture(fileUrl, pictureUploadRequest, loginUser, admission);
                log.info("图片上传成功, id = {}", pictureVO.getId());
                uploadCount++;
            } catch (Exception e) {
                log.error("图片上传失败", e);
                continue;
            }
            if (uploadCount >= count) {
                break;
            }
        }
        return uploadCount;
    }

    /**
     * 异步清理图片文件
     *
     * @param oldPicture 旧图片
     */
    @Async
    @Override
    public void clearPictureFile(Picture oldPicture) {
        // 判断该图片是否被多条记录使用
        // todo 如果接入妙传或者记录访问量（也可以是下载量）
        String pictureUrl = oldPicture.getUrl();
        long count = this.lambdaQuery()
                .eq(Picture::getUrl, pictureUrl)
                .count();
        // 有不止一条记录用到了该图片，不清理
        if (count > 1) return;

        String mainKey = fileAccessService.toCosKey(pictureUrl);
        String thumbKey = fileAccessService.toCosKey(oldPicture.getThumbnailUrl());// 缩略图

        // 删除压缩图
        if (StrUtil.isNotBlank(mainKey) && !mainKey.startsWith("http")) {
            // 文件上传：url 就是 COS key → 直接删
            cosManager.deleteObject(mainKey);
        } else if (StrUtil.isNotBlank(thumbKey) && !thumbKey.startsWith("http")) {
            // URL 上传：url 是外部地址 → 从缩略图 key 反推压缩图 key
            // 缩略图: privateSpace/123/2026-04-25_abc123_thumbnailpng
            // 压缩图: privateSpace/123/2026-04-25_abc123.webp
            // 规则：去掉路径最后一个 / 之后的 _thumbnail{格式后缀}，补上 .{picFormat}
            String derivedKey = deriveCompressedKeyFromThumbnail(thumbKey, oldPicture.getPicFormat());
            if (StrUtil.isNotBlank(derivedKey)) {
                cosManager.deleteObject(derivedKey);
            } else {
                log.warn("无法从缩略图反推压缩图 key，跳过删除: thumbnail={}", thumbKey);
            }
        }
        // 删除缩略图
        if (StrUtil.isNotBlank(thumbKey) && !thumbKey.startsWith("http")) {
            cosManager.deleteObject(thumbKey);
        }
    }

    /**
     * 从缩略图 COS key 反推压缩图 key
     * 缩略图: public/123/2026-04-25_abc123_thumbnailpng  →  压缩图: public/123/2026-04-25_abc123.webp
     * 规则：去掉 _thumbnail{格式后缀}，补上 .{picFormat}
     */
    private String deriveCompressedKeyFromThumbnail(String thumbKey, String picFormat) {
        if (StrUtil.isBlank(thumbKey) || StrUtil.isBlank(picFormat)) return null;
        // 分离目录 + 文件名
        int lastSlash = thumbKey.lastIndexOf('/');
        String dir = lastSlash >= 0 ? thumbKey.substring(0, lastSlash + 1) : "";
        String filename = lastSlash >= 0 ? thumbKey.substring(lastSlash + 1) : thumbKey;
        // 去掉 _thumbnail{任意格式后缀}
        String baseName = filename.replaceAll("(?i)_thumbnail[a-z]+$", "");
        if (baseName.equals(filename)) return null; // 没匹配到 thumbnail 标记，不是预期格式
        return dir + baseName + "." + picFormat;
    }

    /**
     * 检查图片空间权限
     *
     * @param loginUser 登录用户
     * @param picture   图片
     */
    @Override
    public void checkPictureSpaceAuth(User loginUser, Picture picture) {
        Long spaceId = picture.getSpaceId();
        if (spaceId == null) {
            // 公共空间，只有用户本人和管理员有权限
            if (ObjUtil.notEqual(picture.getUserId(), loginUser.getId()) && !userService.isAdmin(loginUser)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "仅用户本人和管理员有图片权限");
            }
        } else {
            // 非公共空间，只有空间创建者有权限
            Space space = spaceService.getById(spaceId);
            Long userId = space.getUserId();
            if (ObjUtil.notEqual(loginUser.getId(), userId)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无该图片空间权限");
            }
        }
    }

    /**
     * 图片搜索接口 封装360图片搜索 API
     *
     * @param pictureUrl 图片 URL（COS Key 或外部 URL）
     * @return 图片搜索结果
     */
    @Override
    public List<So360ImageSearchResult> searchPictureBySo360(String pictureUrl) {
        // COS Key → 生成 3 分钟预签名 URL；外部 URL → 原样使用
        String accessibleUrl = fileAccessService.resolveAccessUrl(pictureUrl, true);
        return SoImageSearchApiFacade.searchImage(accessibleUrl, 0);
    }

    /**
     * 图片搜索接口 封装百度图片搜索 API
     *
     * @param pictureUrl 图片 URL（COS Key 或外部 URL）
     * @return 图片搜索结果
     */
    @Override
    public List<ImageSearchResult> searchPictureByBaiDu(String pictureUrl) {
        // COS Key → 生成 3 分钟预签名 URL；外部 URL → 原样使用
        String accessibleUrl = fileAccessService.resolveAccessUrl(pictureUrl, true);
        return ImageSearchApiFacade.searchImage(accessibleUrl);
    }

    /**
     * 填充图片审核信息 -- 单独给 controller 用，其他地方请用 reviewService.fillReviewInfo 避免循环依赖
     *
     * @param picture     图片
     * @param currentUser 当前用户
     */
    @Override
    public void fillReviewInfo(Picture picture, User currentUser) {
        reviewService.fillReviewInfo(picture, currentUser);
    }


    /**
     * PictureService / DocumentService / VideoService 各自实现此方法
     * 由 WorkflowEventListener.onWorkflowComplete 调用
     * <p>
     * 通过时：reviewStatus=PASS, publishTime=now, visibility 保持 SHARED
     * 拒绝时：reviewStatus=REJECT, visibility 精确回退到 prevVisibility
     *
     * @param resourceId     资源 ID
     * @param approved       是否通过
     * @param prevVisibility 申请前的可见性（拒绝时回退用，可为 null → 回退到空间默认值）
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void onShareAuditResult(Long pictureId, boolean approved, String prevVisibility) {
        Picture picture = this.getById(pictureId);
        if (picture == null) {
            log.warn("onShareAuditResult: 图片不存在，可能已被删除: pictureId={}", pictureId);
            return; // 资源已删除，静默处理
        }

        if (approved) {
            picture.setReviewStatus(ReviewStatusEnum.PASS.getValue());
            picture.setPublishTime(new Date());
            // visibility 保持 SHARED，不做修改
        } else {
            picture.setReviewStatus(ReviewStatusEnum.REJECT.getValue());
            // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
            String fallback = (prevVisibility != null)
                    ? prevVisibility
                    : reviewService.resolveDefaultVisibility(picture.getSpaceId());
            picture.setVisibility(fallback);
        }
        this.updateById(picture);
    }

    /**
     * 管理员更新图片信息
     *
     * @param picture        图片信息
     * @param userId         用户ID
     * @param prevVisibility 申请前的可见性（拒绝时回退用，可为 null → 回退到空间默认值）
     */
    @Override
    public void updatePicture(Picture picture, Long userId, String prevVisibility) {
        transactionTemplate.execute(status -> {
            boolean ok = this.updateById(picture);
            ThrowUtils.throwIf(!ok, ErrorCode.OPERATION_ERROR, "编辑图片失败");
            return true;
        });

        // ② 事务提交之后再触发工作流创建判断（内部会检查 reviewStatus 是否为 REVIEWING，非 REVIEWING 直接 no-op）
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                reviewWorkflowBridge.bridgeAfterCommit(picture, userId, prevVisibility);
            }
        });
        // 新增：失效资源信息缓存
        commonCacheManager.invalidate(
                CommonCacheManager.CACHE_RESOURCE_INFO,
                ResourceTypeEnum.PICTURE.getValue() + ":" + picture.getId(),
                CommonCacheManager.CacheLevel.LOCAL
        );
    }

    /**
     * 取消 / 撤销 分享
     *
     * @param bizId          业务ID
     * @param prevVisibility 上一次的图片可见性
     */
    @Transactional(rollbackFor = Exception.class)
    @Override
    public void onShareCancelled(Long bizId, String prevVisibility) {
        Picture picture = this.getById(bizId);
        if (picture == null) {
            log.warn("onShareCancelled: 图片不存在，可能已被删除: pictureId={}", bizId);
            return; // 资源已删除，静默处理
        }

        picture.setReviewStatus(ReviewStatusEnum.CANCELED.getValue());
        // 精确回退：优先使用申请前保存的 prevVisibility，无则退到空间默认值
        String fallback = (prevVisibility != null)
                ? prevVisibility
                : reviewService.resolveDefaultVisibility(picture.getSpaceId());
        picture.setVisibility(fallback);

        this.updateById(picture);
    }
}




