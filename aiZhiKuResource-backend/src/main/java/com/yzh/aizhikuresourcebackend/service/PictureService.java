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
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.transaction.annotation.Transactional;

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
     * @param inputResource 文件或 URL
     * @param pictureUploadRequest 上传图片请求
     * @param loginUser  当前登录用户
     * @param admission  上传额度准入凭证（controller 已预占；传 null 视为不限制）
     * @return 图片信息
     */
    PictureVO uploadPicture(/*MultipartFile multipartFile*/
                            Object inputResource,
                            PictureUploadRequest pictureUploadRequest,
                            User loginUser,
                            UploadAdmission admission) throws InterruptedException;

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
    void editPicture(PictureEditRequest pictureEditRequest, User loginUser) throws InterruptedException;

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
     * 批量抓取和创建图片
     *
     * @param pictureUploadByBatchRequest 批量上传请求
     * @param loginUser                   当前登录用户
     * @param requestId                   父请求 ID（每个子项派生独立 ID）
     * @param clientIp                    可信客户端 IP
     * @return 成功创建的图片数
     */
    Integer uploadPictureByBatch(
            PictureUploadByBatchRequest pictureUploadByBatchRequest,
            User loginUser,
            String requestId,
            String clientIp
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

    /**
     * 填充图片审核信息
     * @param picture 图片
     * @param currentUser 当前用户
     */
    void fillReviewInfo(Picture picture, User currentUser);

    /**
     * 分享图片审核结果
     * @param pictureId 图片ID
     * @param approved 审核结果
     * @param prevVisibility 上一次的图片可见性
     */
    void onShareAuditResult(Long pictureId, boolean approved, String prevVisibility);

    /**
     * 更新 图片
     * @param picture  图片
     * @param userId 用户ID
     * @param prevVisibility 上一次的图片可见性
     */
    void updatePicture(Picture picture, Long userId, String prevVisibility);

    /**
     * 取消 / 撤销 分享
     * @param bizId 业务ID
     * @param prevVisibility 上一次的图片可见性
     */
    void onShareCancelled(Long bizId, String prevVisibility);
}
