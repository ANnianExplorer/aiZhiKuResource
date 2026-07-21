package com.yzh.aizhikuresourcebackend.manager.upload.video.config;

import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.video.FfmpegVideoProcessingStrategy;
import com.yzh.aizhikuresourcebackend.manager.upload.video.VideoProcessingStrategy;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 视频处理策略配置类
 * <p>
 * 策略模式装配：按 video.mode 决定注入 Ffmpeg / Vod / CosCi 策略。
 * 其中 ffmpegExecutor 由 FfmpegConfig 提供，通过 @Qualifier 精确注入，
 * 不干扰 Spring 自动装配的 applicationTaskExecutor / taskScheduler。
 *
 * @author yzh
 * @since 2026/7/21
 */
@Configuration
public class VideoStrategyConfig {

    @Bean
    @ConditionalOnProperty(name = "video.mode", havingValue = "ffmpeg")
    public VideoProcessingStrategy ffmpegStrategy(
            @Value("${video.ffmpeg.path}") String ffmpegPath,
            @Value("${video.ffmpeg.cdn-auth-key}") String cdnAuthKey,
            @Qualifier("ffmpegExecutor") ThreadPoolTaskExecutor executor,
            CosManager cosManager,
            VideoMapper videoMapper,
            FileAccessService fileAccessService) {
        return new FfmpegVideoProcessingStrategy(ffmpegPath, cdnAuthKey,
                executor, cosManager, videoMapper, fileAccessService);
    }

    //    @Bean
    //    @ConditionalOnProperty(name = "video.mode", havingValue = "vod")
    //    public VideoProcessingStrategy vodStrategy(
    //            @Value("${video.vod.app-id}") Long appId,
    //            @Value("${video.vod.secret-id}") String secretId,
    //            @Value("${video.vod.secret-key}") String secretKey,
    //            @Value("${video.vod.notify-key}") String notifyKey) {
    //        return new VodVideoProcessingStrategy(appId, secretId, secretKey, notifyKey);
    //    }

    //    @Bean
    //    @ConditionalOnProperty(name = "video.mode", havingValue = "cos-ci")
    //    public VideoProcessingStrategy cosCiStrategy(
    //            @Value("${video.cos-ci.template-id}") String templateId,
    //            @Value("${video.cos-ci.region}") String region) {
    //        return new CosCiVideoProcessingStrategy(templateId, region);
    //    }
}