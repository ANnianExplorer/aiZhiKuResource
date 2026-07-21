package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.dto.video.VideoEditRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.video.VideoQueryRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.video.VideoReviewRequest;
import com.yzh.aizhikuresourcebackend.domain.dto.video.VideoUploadRequest;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoVO;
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
     * @param file 视频文件
     * @param req 上传参数
     * @param userId 用户 ID
     * @return 视频信息
     */
    VideoVO uploadVideo(MultipartFile file, VideoUploadRequest req, Long userId);

    /**
     * 获取视频信息
     *
     * @param id 视频 ID
     * @param viewerId 访问者 ID
     * @return 视频信息
     */
    VideoVO getVideoVO(Long id, Long viewerId);

    /**
     * 删除视频
     *
     * @param id 视频 ID
     * @param userId 用户 ID
     */
    void deleteVideo(Long id, Long userId);

    /**
     * 编辑视频
     *
     * @param req 编辑参数
     * @param userId 用户 ID
     */
    void editVideo(VideoEditRequest req, Long userId);

    /**
     * 获取公开视频信息
     *
     * @param request    查询请求
     * @return 视频信息
     */
    Page<VideoVO> listPublicVideoVoByPage(VideoQueryRequest request);

    /**
     * 获取视频列表
     *
     * @param request    查询请求
     * @return 视频列表
     */
    Page<Video>   listVideoByPage(VideoQueryRequest request);

    /**
     * 视频审核
     *
     * @param request    审核请求
     * @param adminId    管理员id
     */
    void doVideoReview(VideoReviewRequest request, Long adminId);


}
