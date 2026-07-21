package com.yzh.aizhikuresourcebackend.manager.upload.video;

import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.video.model.VideoUploadCredential;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;

/**
 * FFmpeg 视频处理策略
 *
 * @author yzh
 * @since 2026/7/21
 */
@Slf4j
public class FfmpegVideoProcessingStrategy implements VideoProcessingStrategy {

    private final String ffmpegPath;
    private final String cdnAuthKey;            // CDN Type-D 鉴权密钥（yaml 配置）
    private final TaskExecutor executor;
    private final CosManager cosManager;
    private final VideoMapper videoMapper;
    private final FileAccessService fileAccessService;  // 统一 URL 路由（CDN / 预签名）

    public FfmpegVideoProcessingStrategy(
            String ffmpegPath,
            String cdnAuthKey,
            TaskExecutor executor,
            CosManager cosManager,
            VideoMapper videoMapper,
            FileAccessService fileAccessService) {
        this.ffmpegPath = ffmpegPath;
        this.cdnAuthKey = cdnAuthKey;
        this.executor = executor;
        this.cosManager = cosManager;
        this.videoMapper = videoMapper;
        this.fileAccessService = fileAccessService;
    }

    @Override
    public VideoUploadCredential generateUploadCredential(Long userId) {
        return null;
    }

    @Override
    public void triggerTranscode(Video video) {

    }

    @Override
    public String generatePlayUrl(Video video) {
        return "";
    }

    @Override
    public void deleteMediaAsync(Video video) {

    }
}
