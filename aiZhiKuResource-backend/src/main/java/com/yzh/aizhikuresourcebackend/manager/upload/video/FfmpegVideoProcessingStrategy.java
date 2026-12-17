package com.yzh.aizhikuresourcebackend.manager.upload.video;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.ResourceVisibilityEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.ReviewStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.enums.TranscodeStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.VideoTranscodeCompletedEvent;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.video.model.VideoUploadCredential;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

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


    @Resource
    private ApplicationEventPublisher eventPublisher;

    @Resource
    private PlatformTransactionManager transactionManager;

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

    /**
     * FFmpeg/CI 模式：服务端单步上传，前端直接 POST file 到后端 /video/upload。
     * uploadUrl 供前端统一发现上传端点（不用硬编码 URL）。
     * VOD 模式则返回 signature + null uploadUrl（前端直传 VOD 服务器）。
     */
    @Override
    public VideoUploadCredential generateUploadCredential(Long userId) {
        return VideoUploadCredential.builder()
                .signature(null)            // FFmpeg 模式无签名
                .uploadUrl("/api/video/upload")
                .expireTime(System.currentTimeMillis() / 1000 + 300) // 5min
                .build();
    }

    // ─── 触发转码 ───
    @Override
    public void triggerTranscode(Video video) {
        executor.execute(() -> {
            String sourceKey = video.getUrl();
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            // 线程池饱和时任务可能在上传事务的 afterCommit 回调中执行，完成状态仍需独立提交。
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

            Integer claimed = transaction.execute(status -> videoMapper.update(null, new LambdaUpdateWrapper<Video>()
                    .eq(Video::getId, video.getId())
                    .eq(Video::getUrl, sourceKey)
                    .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PENDING.getValue())
                    .set(Video::getTranscodeStatus, TranscodeStatusEnum.PROCESSING.getValue())));
            if (!Integer.valueOf(1).equals(claimed)) {
                return;
            }

            try {
                List<String> frames = transcodeToHls(video);
                transaction.executeWithoutResult(status -> persistCompletion(video, sourceKey, frames));
            } catch (Exception e) {
                log.error("FFmpeg转码失败: videoId={}", video.getId(), e);
                transaction.executeWithoutResult(status -> handleTranscodeFailure(video, sourceKey));
                return;
            }

            // 保留源文件直到完成事务提交成功，落库失败仍可使用原文件重试。
            try {
                cosManager.deleteObjectAsync(sourceKey);
            } catch (RuntimeException e) {
                log.warn("提交转码结果后无法调度源文件清理: videoId={}, key={}", video.getId(), sourceKey, e);
            }
        });
    }

    private void persistCompletion(Video video, String sourceKey, List<String> frames) {
        int updated = videoMapper.update(null, new LambdaUpdateWrapper<Video>()
                .eq(Video::getId, video.getId())
                .eq(Video::getUrl, sourceKey)
                .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PROCESSING.getValue())
                .setSql("metadata = JSON_SET(COALESCE(metadata, JSON_OBJECT()), '$.auditFrameKeys', CAST({0} AS JSON))",
                        JSONUtil.toJsonStr(frames))
                .set(Video::getHlsUrl, video.getHlsUrl())
                .set(Video::getThumbnailUrl, video.getThumbnailUrl())
                .set(video.getWidth() != null, Video::getWidth, video.getWidth())
                .set(video.getHeight() != null, Video::getHeight, video.getHeight())
                .set(video.getDuration() != null, Video::getDuration, video.getDuration())
                .set(video.getBitrate() != null, Video::getBitrate, video.getBitrate())
                .set(Video::getTranscodeStatus, TranscodeStatusEnum.COMPLETED.getValue())
                .set(Video::getUrl, null));
        if (updated != 1) {
            throw new IllegalStateException("未更新视频转码状态: videoId=" + video.getId());
        }

        eventPublisher.publishEvent(new VideoTranscodeCompletedEvent(
                video.getId(), video.getThumbnailUrl(), video.getHlsUrl(), frames));
    }

    /**
     * FFmpeg HLS 转码核心
     *
     * 1. COS 下载 → 本地临时文件
     * 2. ffmpeg -i input.xxx \
     *      -c:v libx264 -preset fast -b:v 1500k -s 1280x720 \
     *      -c:a aac -b:a 128k \
     *      -hls_time 10 -hls_list_size 0 \
     *      -hls_segment_filename seg_%03d.ts \
     *      index.m3u8
     * 3. 采样审核帧，首张作为封面
     * 4. 将 HLS 和去重后的 JPEG 上传至 COS
     * 5. 清理本地临时文件
     */
    private List<String> transcodeToHls(Video video) throws Exception {
        // 1. 从 COS 下载原始文件到本地临时目录（CosManager.downloadToFile 参见 §〇.1）
        File localInput = cosManager.downloadToFile(video.getUrl());
        File outputDir = null;
        try {
            // 2. 准备输出目录
            outputDir = Files.createTempDirectory(localInput.getParentFile().toPath(), "hls_" + video.getId() + "_").toFile();
            String m3u8Path = new File(outputDir, "index.m3u8").getAbsolutePath();

            // 执行 FFmpeg HLS 转码，返回 Process 对象以便读取输出日志。
            Process process = getProcess(outputDir, localInput, m3u8Path);

            // 读取 FFmpeg 输出日志（避免子进程阻塞）
            String ffmpegLog = new String(process.getInputStream().readAllBytes());
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new RuntimeException("FFmpeg 转码失败, exitCode=" + exitCode
                        + "\n" + ffmpegLog);
            }
            log.info("FFmpeg 转码完成: videoId={}, output={}", video.getId(), m3u8Path);

            List<File> frames = VideoFrameSampler.sample(ffmpegPath, localInput, outputDir);

            // 5. 提取视频元数据（FFprobe：时长/宽高/码率）
            extractMetadata(video, localInput);

            // 6. 上传 HLS + 封面到 COS
            String hlsPrefix = "video/hls/" + video.getId() + "/";
            for (File f : Objects.requireNonNull(outputDir.listFiles())) {
                if (f.isFile()) {
                    cosManager.putObject(hlsPrefix + f.getName(), f);
                }
            }

            // 7. 收集产物地址，供后续短事务写入。
            video.setHlsUrl(hlsPrefix + "index.m3u8");
            video.setThumbnailUrl(hlsPrefix + "cover.jpg");
            return frames.stream().map(file -> hlsPrefix + file.getName()).toList();

        } finally {
            // 9. 清理本地临时文件（finally 确保即使异常也清理）
            if (localInput != null && localInput.exists()) {
                // 删除临时文件
                boolean deleteResult = localInput.delete();
                if (!deleteResult) {
                    log.error("file delete error, filepath = {}", localInput.getAbsolutePath());
                }
            }
            if (outputDir != null && outputDir.exists()) {
                for (File f : Objects.requireNonNull(outputDir.listFiles())) {
                    boolean deleteResult = f.delete();
                    if (!deleteResult) {
                        log.error("file delete error, filepath = {}", f.getAbsolutePath());
                    }
                }
                boolean deleteResult = outputDir.delete();
                if (!deleteResult) {
                    log.error("file delete error, filepath = {}", outputDir.getAbsolutePath());
                }
            }
        }

    }

    /**
     * 执行 FFmpeg HLS 转码，返回 Process 对象以便读取输出日志。
     * @param outputDir 输出目录
     * @param localInput 本地临时文件
     * @param m3u8Path m3u8 文件路径
     * @return Process 对象
     * @throws IOException 创建进程失败
     */
    @NotNull
    private Process getProcess(File outputDir, File localInput, String m3u8Path) throws IOException {
        String segPattern = new File(outputDir, "seg_%03d.ts").getAbsolutePath();

        // 3. 执行 FFmpeg HLS 转码
        ProcessBuilder pb = new ProcessBuilder(
                ffmpegPath,
                "-i", localInput.getAbsolutePath(),
                "-c:v", "libx264", "-preset", "fast",
                "-b:v", "1500k", "-s", "1280x720",
                "-c:a", "aac", "-b:a", "128k",
                "-hls_time", "10",
                "-hls_list_size", "0",
                "-hls_segment_filename", segPattern,
                m3u8Path
        );
        pb.redirectErrorStream(true);
        Process process = pb.start();
        return process;
    }

    /**
     * 通过 FFprobe 提取视频元数据：时长、宽度、高度、码率。
     * 失败时仅打 warn 日志，不中断主流程。
     */
    private void extractMetadata(Video video, File videoFile) {
        try {
            // ffprobe 与 ffmpeg 在同一目录，使用 File API 拼接避免字符串替换误伤目录名
            String ffprobePath = new File(new File(ffmpegPath).getParent(),
                    ffmpegPath.endsWith(".exe") ? "ffprobe.exe" : "ffprobe").getAbsolutePath();
            ProcessBuilder pb = new ProcessBuilder(
                    ffprobePath,
                    "-v", "quiet",
                    "-print_format", "json",
                    "-show_format",
                    "-show_streams",
                    videoFile.getAbsolutePath()
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            String json = new String(process.getInputStream().readAllBytes());
            int exitCode = process.waitFor();
            if (exitCode != 0 || StrUtil.isBlank(json)) {
                log.warn("FFprobe 元数据提取失败: videoId={}, exitCode={}", video.getId(), exitCode);
                return;
            }
            JSONObject root = JSONUtil.parseObj(json);
            // 从第一个视频流提取宽高
            JSONArray streams = root.getJSONArray("streams");
            if (streams != null) {
                for (int i = 0; i < streams.size(); i++) {
                    JSONObject stream = streams.getJSONObject(i);
                    if ("video".equals(stream.getStr("codec_type"))) {
                        video.setWidth(stream.getInt("width"));
                        video.setHeight(stream.getInt("height"));
                        video.setDuration(stream.getDouble("duration") != null
                                ? (int) Math.round(stream.getDouble("duration")) : null);
                        video.setBitrate(stream.getLong("bit_rate") != null
                                ? (int) (stream.getLong("bit_rate") / 1000) : null);
                        break;
                    }
                }
            }
            // fallback: 如果 streams 中没有 duration，尝试从 format 中提取
            if (video.getDuration() == null) {
                JSONObject format = root.getJSONObject("format");
                if (format != null && format.getDouble("duration") != null) {
                    video.setDuration((int) Math.round(format.getDouble("duration")));
                }
            }
            log.info("元数据提取成功: videoId={}, {}x{}, {}s, {}kbps",
                    video.getId(), video.getWidth(), video.getHeight(),
                    video.getDuration(), video.getBitrate());
        } catch (Exception e) {
            log.warn("FFprobe 元数据提取异常（非致命）: videoId={}", video.getId(), e);
        }
    }

    // ─── 播放 URL ───
    @Override
    public String generatePlayUrl(Video video) {
        if (!TranscodeStatusEnum.COMPLETED.getValue().equals(video.getTranscodeStatus())
                || StrUtil.isBlank(video.getHlsUrl())) {
            return null;  // 转码未完成，前端展示处理中状态
        }
        boolean isPublic = (ResourceVisibilityEnum.SHARED.getValue()).equals(video.getVisibility())
                && video.getReviewStatus() != null
                && video.getReviewStatus().equals(ReviewStatusEnum.PASS.getValue());

        if (isPublic) {
            // 公开：走 FileAccessService 统一路由（CDN 直链）
            return fileAccessService.getAccessUrl(video.getHlsUrl(), true);
        } else {
            // 私有：CDN Type-D 时间戳鉴权 URL
            // 为什么不直接用 COS 预签名？
            //   HLS 的 m3u8 包含多个 ts 分片 URL，预签名只能签单个对象，
            //   ts 请求会 403 → 播放中断。CDN 层时间戳鉴权一次覆盖全部请求。
            return buildCdnAuthUrl(video.getHlsUrl());
        }
    }

    /**
     * CDN Type-D 时间戳鉴权 URL 生成
     * 算法：sign = MD5(key + path + timestamp)
     * 前置：已在 CDN 控制台配置 Type-D 鉴权密钥（与 cdnAuthKey 一致）
     *
     * 参考：https://cloud.tencent.com/document/product/228/41625
     */
    private String buildCdnAuthUrl(String cosKey) {
        // 未配置 CDN 鉴权密钥时降级为 COS 直链（需 COS 桶配 CORS + 公开读）
        if (StrUtil.isBlank(cdnAuthKey)) {
            return cosManager.getHost() + "/" + cosKey;
        }
        long timestamp = System.currentTimeMillis() / 1000 + 7200; // 2h 有效
        String path = "/" + cosKey;
        String sign = SecureUtil.md5(cdnAuthKey + path + timestamp);
        return cosManager.getHost() + path + "?sign=" + sign + "&t=" + timestamp;
    }

    // ─── 删除 ───
    @Override
    @Async
    public void deleteMediaAsync(Video video) {
        try {
            // 删原始文件（异步 + 3 次重试，复用已有方法）
            if (StrUtil.isNotBlank(video.getUrl())) {
                cosManager.deleteObjectAsync(video.getUrl());
            }
            // 删 HLS 目录（m3u8 + ts 分片 + 封面图）
            // CosManager.deleteObjectsByPrefix 参见 §〇.1
            if (StrUtil.isNotBlank(video.getHlsUrl())) {
                String hlsDir = video.getHlsUrl()
                        .substring(0, video.getHlsUrl().lastIndexOf("/") + 1);
                cosManager.deleteObjectsByPrefix(hlsDir);
            }
            log.info("视频 COS 文件清理完成: videoId={}", video.getId());
        } catch (Exception e) {
            log.error("删除视频 COS 文件失败（需人工检查）: videoId={}", video.getId(), e);
        }
    }

    // ─── 失败处理 ───
    private void handleTranscodeFailure(Video video, String sourceKey) {
        int retry = Optional.ofNullable(video.getRetryCount()).orElse(0);
        if (retry >= 3) {
            video.setTranscodeStatus(TranscodeStatusEnum.FAILED.getValue());
            log.error("转码多次失败（共 {} 次），标记为 failed: videoId={}",
                    retry + 1, video.getId());
        } else {
            video.setRetryCount(retry + 1);
            video.setTranscodeStatus(TranscodeStatusEnum.PENDING.getValue()); // 回退，等待定时任务重试
            log.warn("FFmpeg 转码失败第 {} 次: videoId={}", retry + 1, video.getId());
        }
        videoMapper.update(null, new LambdaUpdateWrapper<Video>()
                .eq(Video::getId, video.getId())
                .eq(Video::getUrl, sourceKey)
                .eq(Video::getTranscodeStatus, TranscodeStatusEnum.PROCESSING.getValue())
                .set(Video::getTranscodeStatus, video.getTranscodeStatus())
                .set(video.getRetryCount() != null, Video::getRetryCount, video.getRetryCount()));
    }
}
