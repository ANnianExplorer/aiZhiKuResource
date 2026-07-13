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
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.*;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.aliKuoTu.CreatePictureOutPaintingTaskRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.tag.ResourceTagSetRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Category;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.Space;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.enums.PictureReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceTypeEnum;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import com.yzh.aizhikuresourcebackend.domain.vo.user.UserVO;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FilePictureUpload;
import com.yzh.aizhikuresourcebackend.manager.upload.PictureUploadTemplate;
import com.yzh.aizhikuresourcebackend.manager.upload.UrlPictureUpload;
import com.yzh.aizhikuresourcebackend.mapper.PictureMapper;
import com.yzh.aizhikuresourcebackend.service.*;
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
public class PictureServiceImpl extends ServiceImpl<PictureMapper, Picture> implements PictureService{
    @Resource
    private UserService userService;

//    @Resource
//    private FileManager fileManager;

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

    /**
     * 上传图片
     *
     * @param inputResource   文件
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser  当前登录用户
     * @return 图片信息
     */
    // 经过模板方法之后，修改的上传图片业务逻辑，同时支持本地图片上传和URL图片文件上传
    @Override
    public PictureVO uploadPicture(/*MultipartFile multipartFile*/ Object inputResource, PictureUploadRequest pictureUploadRequest, User loginUser) {
        ThrowUtils.throwIf(inputResource == null, ErrorCode.PARAMS_ERROR, "图片为空！");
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
                // 团队空间
                // 团队空间也可以再加校验
                uploadPicPrefix = String.format("teamSpace/%s", spaceId);
            }
            // 私有空间
            uploadPicPrefix = String.format("privateSpace/%s", spaceId);
        }
        // ! 要根据图片的来源分配到具体的上传逻辑
        PictureUploadTemplate pictureUploadTemplate = filePictureUpload;
        if (inputResource instanceof String) {
            // 如果是 URL 链接的方式
            pictureUploadTemplate = urlPictureUpload;
        }
        UploadPictureResultParsing pictureResultParsing = pictureUploadTemplate.uploadPicture(inputResource, uploadPicPrefix);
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

            if (finalSpaceId != null) {
                // 更新空间额度信息
                boolean update = spaceService.lambdaUpdate()
                        .eq(Space::getId, finalSpaceId)
                        .setSql("totalSize = totalSize + " + picture.getPicSize() + " - " + finalOldPictureSize)
                        .setSql("totalCount = totalCount + " + (finalOldPictureSize == 0 ? 1 : 0))
                        .update();
                ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
            }
            return true;
        });
        return PictureVO.objToVo(picture);
    }
    /**
     * 获取图片信息
     * @param loginUser 当前登录用户
     * @param resultParsing 图片上传结果解析信息
     * @param pictureId 图片id
     * @return 图片信息
     */
    public Picture getPicture(User loginUser, UploadPictureResultParsing resultParsing,
                              Long pictureId, PictureUploadRequest pictureUploadRequest,
                              Long spaceId) {
        Picture picture = new Picture();
        // 不管是不是首次上传，都要保存图片的基本信息
        String picUrl = resultParsing.getUrl();
        if (pictureUploadRequest.getFileUrl() != null) {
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
        // 添加审核信息
        fillReviewInfo(picture, loginUser);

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
        return pictureVO;
    }

    /**
     * 封装删除业务逻辑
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
            // 更新空间额度信息
            boolean update = spaceService.lambdaUpdate()
                    .eq(Space::getId, oldPicture.getSpaceId())
                    .setSql("totalSize = totalSize - " + oldPicture.getPicSize())
                    .setSql("totalCount = totalCount - 1")
                    .update();
            ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");

            // todo 更新 分类表中的资源数量，后续可以考虑优化一下
            return true;
        });
    }

    /**
     * 封装用户编辑业务逻辑
     * @param pictureEditRequest 图片编辑请求
     * @param loginUser 当前登录用户
     */
    @Override
    public void editPicture(PictureEditRequest pictureEditRequest, User loginUser) {
        // 在此处将实体类和 DTO 进行转换
        Picture picture = new Picture();
        BeanUtils.copyProperties(pictureEditRequest, picture);
        // 注意将 list 转为 string

        List<String> tags = pictureEditRequest.getTags();
        // =========== 引入了标签 功能后，编辑图片时需要将标签列表转换为 JSON 字符串 ===========
        // 只要 tags 不为 null 就调用（包括空列表） 不判断.isEmpty()
        if (tags != null) {
            ResourceTagSetRequest setResourceTagsRequest = new ResourceTagSetRequest();
            setResourceTagsRequest.setTags(tags);
            setResourceTagsRequest.setTargetId(picture.getId());
            setResourceTagsRequest.setTargetType(ResourceTypeEnum.PICTURE.getValue());
            resourceTagService.setResourceTags(setResourceTagsRequest, loginUser.getId());
        }


        picture.setTags(JSONUtil.toJsonStr(tags));
        // 如果传了 categoryId，同步更新 category 名称
        if (picture.getCategoryId() != null) {
            Category category = categoryService.getById(picture.getCategoryId());
            if (category != null) {
                picture.setCategory(category.getName());
            }
        }
        // 设置编辑时间
        picture.setEditTime(new Date());
        // 数据校验
        validPicture(picture);
        // 判断是否存在
        long id = pictureEditRequest.getId();
        Picture oldPicture = this.getById(id);
        ThrowUtils.throwIf(oldPicture == null, ErrorCode.NOT_FOUND_ERROR);
        // 权限校验，已经改为Sa-Token注解进行校验
        // checkPictureSpaceAuth(loginUser, oldPicture);
        // 添加审核信息
        this.fillReviewInfo(picture, loginUser);
        // 操作数据库
        boolean result = this.updateById(picture);

        // todo 编辑图片这里，还是和上传的地方有问题，这里没有更新空间信息，如果编辑的图片信息中包含了空间 id 的话，那么就要更新空间信息，如果没有的话，就不更新空间信息，这个逻辑有点麻烦，后续可以考虑优化一下，比如说在编辑图片的时候，不允许修改空间 id，这样就可以避免这个问题了
        if (result) {
            // 删除对象存储
            this.clearPictureFile(oldPicture);
        } else {
            log.error("编辑图片失败，id = {}", id);
            throw new BusinessException(ErrorCode.OPERATION_ERROR, "编辑图片失败");
        }
//        // 5. 通过事务控制来完成删除和空间信息的更新（如果有空间的话）
//        transactionTemplate.execute(status -> {
//            // 操作数据库
//            boolean result = this.updateById(picture);
//            if (result) {
//                log.info("编辑图片成功，id = {}", picture.getId());
//                // 删除资源
//                this.clearPictureFile(oldPicture);
//            } else {
//                log.error("编辑图片失败，id = {}", picture.getId());
//                throw new BusinessException(ErrorCode.OPERATION_ERROR, "编辑图片失败");
//            }
//            // 更新空间额度信息
//            boolean update = spaceService.lambdaUpdate()
//                    .eq(Space::getId, oldPicture.getSpaceId())
//                    .setSql("totalSize = totalSize - " + oldPicture.getPicSize() + " + " + picture.getPicSize())
//                    .update();
//            ThrowUtils.throwIf(!update, ErrorCode.OPERATION_ERROR, "更新空间信息失败");
//            return true;
//        });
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
     * @param picturePage 图片分页信息
     * @param request 请求
     * @return 图片列表
     */
    @Override
    public Page<PictureVO> getPictureVOPage(Page<Picture> picturePage, HttpServletRequest request) {
        // 定义返回值
        Page<PictureVO> pictureVOPage = new Page<>(picturePage.getCurrent(), picturePage.getSize(), picturePage.getTotal());
        // 获取列表信息
        List<Picture> pictureList = picturePage.getRecords();// 获取当前页的数据
        // 如果列表为空，直接返回
        if (CollUtil.isEmpty(pictureList)) {
            return pictureVOPage;
        }
        // 图片列表pictureList不为空
        List<PictureVO> pictureVOList = pictureList
                .stream()
                .map(PictureVO::objToVo)
                .toList(); // stream 流 + lambda表达式

        // 优化
        // 先获取userId集合（去重）
        Set<Long> userIdSet = pictureList.stream()
                .map(Picture::getUserId)
                .filter(ObjUtil::isNotNull)
                .collect(Collectors.toSet());
        // 根据userId集合查询用户信息，得到一个Map，key是userId，value是User对象
        Map<Long, List<User>> map = userService.listByIds(userIdSet)
                .stream()
                .collect(Collectors.groupingBy(User::getId, Collectors.toList()));

        // 然后根据这个Map来完成返回值的写入 即写入 userVO
        pictureVOList.forEach(
                pictureVO -> {
                    Long userId = pictureVO.getUserId();
                    User user = null;
                    if (map.containsKey(userId)) {
                        List<User> users = map.get(userId);// 得到user列表（其实就是1个）
                        user = users.get(0);
                    }
                    pictureVO.setUser(userService.getUserVO(user));
                }
        );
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
     * @param spaceId 空间id
     * @param picColor 图片颜色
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
        List<PictureVO> sortedPictures = (pictureList.stream()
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
                .toList())
                .stream()
                .map((PictureVO::objToVo))
                .toList();

        // 5. 返回结果
        return sortedPictures;
    }

    /**
     * 图片批量编辑
     *
     * @param pictureUploadByBatchRequest 图片批量编辑请求
     * @param loginUser 登录用户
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
    }

    /**
     * 创建外部绘画任务（扩图）
     *
     * @param createOutPaintingTaskRequest 创建外部绘画任务请求
     * @param loginUser 登录用户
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
        input.setImageUrl(picture.getUrl());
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
     * @param nameRule 重命名规则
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
        queryWrapper.isNull(isSpace, "reviewerName");// 私有图库，不需要审核人，则reviewerName为null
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
     * @param pictureReviewRequest 图片审核请求
     * @param loginUser 当前登录用户
     */
    @Override
    public void reviewPicture(PictureReviewRequest pictureReviewRequest, User loginUser) {
        // 1. 进行参数校验
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");

        Long pictureId = pictureReviewRequest.getId();
        Integer reviewStatus = pictureReviewRequest.getReviewStatus();
        PictureReviewStatusEnum reviewStatusEnum = PictureReviewStatusEnum.getEnumByValue(reviewStatus);
        ThrowUtils.throwIf(pictureId == null || PictureReviewStatusEnum.REVIEWING.equals(reviewStatusEnum), ErrorCode.PARAMS_ERROR, "参数错误");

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
     * 单独抽象一个审核信息封装的方法
     * @param picture  图片
     * @param loginUser  当前登录用户
     */
    @Override
    public void fillReviewInfo(Picture picture, User loginUser) {

        // 如果是私密空间的图片
        if (picture.getSpaceId() != null) {
            // 私密空间的图片默认是通过审核的
            picture.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
            picture.setReviewerId(loginUser.getId());
            picture.setReviewTime(new Date());
            //picture.setReviewerName(loginUser.getUserName()); // todo 先让他为空，为了验证图片管理的tab切换是否能行
            picture.setReviewMessage("私密空间图片自动通过");
            return;
        } else {
            // 管理员上传的图片应当是自动过审，而用户上传的图片必须是待审核
            if (userService.isAdmin(loginUser)) {
                picture.setReviewStatus(PictureReviewStatusEnum.PASS.getValue());
                picture.setReviewerId(loginUser.getId());
                picture.setReviewTime(new Date());
                picture.setReviewerName(loginUser.getUserName());
                picture.setReviewMessage("管理员上传自动通过");
            } else {
                // 用户上传的图片默认是待审核状态
                picture.setReviewStatus(PictureReviewStatusEnum.REVIEWING.getValue());
            }
        }
    }

    /**
     * 批量上传图片
     * @param pictureUploadByBatchRequest 图片上传请求
     * @param loginUser 当前登录用户
     * @return 成功创建的图片数
     */
    @Override
    public Integer uploadPictureByBatch(PictureUploadByBatchRequest pictureUploadByBatchRequest, User loginUser) {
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
        for (Element imgElement : imgElementList) {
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
                PictureVO pictureVO = this.uploadPicture(fileUrl, pictureUploadRequest, loginUser);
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
        if (count > 1) {
            return;
        }
        // 拿到key，也就是去掉域名的路径
        String host = cosManager.getObjectUrl();
        String key1 = pictureUrl.replace(host + "/", "");
        // FIXME 注意，这里的 url 包含了域名，实际上只要传 key 值（存储路径）就够了
        cosManager.deleteObject(key1);
        // 清理缩略图
        String thumbnailUrl = oldPicture.getThumbnailUrl();
        String key2 = thumbnailUrl.replace(host + "/", "");
        if (StrUtil.isNotBlank(key2)) {
            cosManager.deleteObject(key2);
        }
    }

    /**
     * 检查图片空间权限
     * @param loginUser 登录用户
     * @param picture 图片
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
}




