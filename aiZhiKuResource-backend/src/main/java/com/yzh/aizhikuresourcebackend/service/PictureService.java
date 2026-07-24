package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.CreateOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.aliyun.model.GetOutPaintingTaskResponse;
import com.yzh.aizhikuresourcebackend.api.imageSearch.baidu.model.ImageSearchResult;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.SoImageSearchApiFacade;
import com.yzh.aizhikuresourcebackend.api.imageSearch.so360.model.So360ImageSearchResult;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.*;
import com.yzh.aizhikuresourcebackend.domain.dto.picture.aliKuoTu.CreatePictureOutPaintingTaskRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Picture;
import com.yzh.aizhikuresourcebackend.domain.entity.User;
import com.yzh.aizhikuresourcebackend.domain.vo.picture.PictureVO;
import jakarta.servlet.http.HttpServletRequest;

import java.util.List;

/**
* @author yzh
* @description 针对表【picture(图片)】的数据库操作Service
* @createDate 2026-04-14 14:50:39
*/
public interface PictureService extends IService<Picture> {
    /**
     * 上传图片
     *
     * @param multipartFile   文件
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser  当前登录用户
     * @return 图片信息
     */
    PictureVO uploadPicture(/*MultipartFile multipartFile*/
                            Object inputResource,
                            PictureUploadRequest pictureUploadRequest,
                            User loginUser);

    /**
     * 封装删除业务逻辑
     * @param pictureId 图片id
     * @param loginUser 当前登录用户
     */
    void deletePicture(Long pictureId, User loginUser);

    /**
     * 封装用户编辑业务逻辑
     * @param pictureEditRequest 图片编辑请求
     * @param request 请求
     */
    void editPicture(PictureEditRequest pictureEditRequest, User loginUser);

    /**
     * 获取图片列表封装的方法，可以为原有的图片关联创建用户的信息
     * @param picturePage 图片分页信息
     * @param request 请求
     * @return 图片列表
     */
    Page<PictureVO> getPictureVOPage(Page<Picture> picturePage);

    /**
     * 校验图片信息
     *
     * @param picture 图片信息
     */
    void validPicture(Picture picture);

    /**
     * 根据查询条件构建查询条件
     *
     * @param pictureQueryRequest 查询条件
     * @return 查询条件
     */
    QueryWrapper<Picture> getQueryWrapper(PictureQueryRequest pictureQueryRequest);

    /**
     * 获取图片封装的方法，可以为原有的图片关联创建用户的信息
     * @param picture 图片
     * @param request 请求
     * @return 图片信息
     */
    PictureVO getPictureVO(Picture picture, HttpServletRequest request);


    /**
     * 图片审核
     * @param pictureReviewRequest  图片审核请求
     * @param loginUser  当前登录用户
     */
    void reviewPicture(PictureReviewRequest pictureReviewRequest, User loginUser);

    /**
     * 单独抽象一个审核信息封装的方法
     * @param picture  图片
     * @param loginUser  当前登录用户
     */
    public void fillReviewInfo(Picture picture, User loginUser);


    /**
     * 批量抓取和创建图片
     *
     * @param pictureUploadByBatchRequest
     * @param loginUser
     * @return 成功创建的图片数
     */
    Integer uploadPictureByBatch(
            PictureUploadByBatchRequest pictureUploadByBatchRequest,
            User loginUser
    );

    /**
     * 删除图片文件 （删除的是COS中的文件）
     *
     * @param oldPicture
     */
    void clearPictureFile(Picture oldPicture);

    /**
     * 校验图片空间权限
     * @param loginUser  当前登录用户
     * @param picture 图片信息
     *
     */
    void checkPictureSpaceAuth(User loginUser, Picture picture);

    /**
     * 根据图片颜色搜索图片
     * @param spaceId 图片空间id
     * @param picColor 图片颜色
     * @param loginUser  当前登录用户
     * @return 图片列表
     */
    List<PictureVO> searchPictureByColor(Long spaceId, String picColor, User loginUser);

    /**
     * 批量编辑图片
     * @param pictureEditByBatchRequest 图片批量编辑请求
     * @param loginUser  当前登录用户
     */
    void editPictureByBatch(PictureEditByBatchRequest pictureEditByBatchRequest, User loginUser);

    /**
     * 创建图像外扩任务
     * @param createOutPaintingTaskRequest 创建图像外扩任务请求
     * @param loginUser  当前登录用户
     * @return 创建图像外扩任务响应
     */
    CreateOutPaintingTaskResponse createOutPaintingTask(CreatePictureOutPaintingTaskRequest createPictureOutPaintingTaskRequest, User loginUser);

    /**
     * 获取图像外扩任务
     * @param taskId 任务id
     * @return 获取图像外扩任务响应
     */
    GetOutPaintingTaskResponse getOutPaintingTask(String taskId);

    /**
     * 判断图片是否公开
     * @param picture 图片信息
     * @return 是否公开
     */
    boolean isPicturePublic(Picture picture);


    // 以图搜图的两个方法抽象到 service 层，方便后续扩展

    /**
     * 360 图片搜索
     * @param pictureUrl
     * @return 图片搜索结果列表
     */
    List<So360ImageSearchResult> searchPictureBySo360(String pictureUrl);

    /**
     * 百度图片搜索
     * @param pictureUrl
     * @return 图片搜索结果列表
     */
    List<ImageSearchResult> searchPictureByBaiDu(String pictureUrl);
}
