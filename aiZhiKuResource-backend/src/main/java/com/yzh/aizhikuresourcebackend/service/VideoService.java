package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.video.*;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoVO;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadAdmission;
import org.springframework.web.multipart.MultipartFile;

/**
 * @author yzh
 * @description 针对表【video(视频资源表)】的数据库操作Service
 * @createDate 2026-07-07 17:46:17
 */
public interface VideoService extends IService<Video> {

    /**
     * 上传视频
     *
     * @param file      视频文件
     * @param req       上传参数
     * @param userId    用户 ID
     * @param admission 上传额度准入凭证（controller 已预占；传 null 视为不限制）
     * @return 视频信息
     */
    VideoVO uploadVideo(MultipartFile file, VideoUploadRequest req, Long userId, UploadAdmission admission);

    /**
     * 获取视频信息
     *
     * @param video    视频
     * @param viewerId 访问者 ID
     * @return 视频信息
     */
    VideoVO getVideoVO(Video video, Long viewerId);

    /**
     * 删除视频
     *
     * @param id     视频 ID
     * @param userId 用户 ID
     */
    void deleteVideo(Long id, Long userId);

    /**
     * 编辑视频
     *
     * @param req      编辑参数
     * @param userId   用户 ID
     * @param clientIp 可信客户端 IP（编辑转公开时参与频控）
     */
    void editVideo(VideoEditRequest req, Long userId, String clientIp);

    /**
     * 获取公开视频信息
     *
     * @param request 查询请求
     * @return 视频信息
     */
    Page<VideoVO> listPublicVideoVoByPage(VideoQueryRequest request);

    /**
     * 获取视频列表
     *
     * @param request 查询请求
     * @return 视频列表
     */
    Page<Video> listVideoByPage(VideoQueryRequest request);

    /**
     * 视频审核
     *
     * @param request 审核请求
     * @param adminId 管理员id
     */
    void doVideoReview(VideoReviewRequest request, Long adminId);

    /**
     * 更新视频
     *
     * @param videoUpdateRequest 更新参数
     * @param userId             用户 ID
     */
    void updateVideo(VideoUpdateRequest videoUpdateRequest, Long userId);

    /**
     * 判断视频是否公开
     *
     * @param video 视频
     * @return 是否公开
     */
    boolean isVideoPublic(Video video);


    /**
     * 分享文档审核结果
     * @param videoId 视频ID
     * @param approved 审核结果
     * @param prevVisibility 上一次的视频可见性
     */
    void onShareAuditResult(Long videoId, boolean approved, String prevVisibility);

    /**
     * 取消 / 撤销 分享
     * @param bizId 业务ID
     * @param prevVisibility 上一次的视频可见性
     */
    void onShareCancelled(Long bizId, String prevVisibility);
}
