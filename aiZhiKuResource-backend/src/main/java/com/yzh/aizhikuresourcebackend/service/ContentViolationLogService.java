package com.yzh.aizhikuresourcebackend.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;

import java.util.List;

/**
* @author yzh
* @description 针对表【content_violation_log(Layer 0 内容安全违规日志)】的数据库操作Service
* @createDate 2026-08-05 17:17:54
*/
public interface ContentViolationLogService extends IService<ContentViolationLog> {
    /**
     * 异步扫描资源内容安全（Layer 0）
     * @param targetType picture / video
     * @param targetId 资源 ID
     * @param mediaUrls 待扫描的媒体 URL 列表（图片 URL 或视频封面/关键帧 URL）
     * @param scanType 扫描类型：image / video_cover / video_frame
     */
    void scanAsync(String targetType, Long targetId, List<String> mediaUrls, String scanType);

}
