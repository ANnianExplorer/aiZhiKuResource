package com.yzh.aizhikuresourcebackend.manager.upload.video;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.manager.upload.video.model.VideoUploadCredential;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;

import java.io.File;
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
            try {
                transcodeToHls(video);
                video.setTranscodeStatus("completed");
            } catch (Exception e) {
                log.error("FFmpeg转码失败: videoId={}", video.getId(), e);
                handleTranscodeFailure(video);
            } finally {
                videoMapper.updateById(video);
            }
        });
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
     * 3. 上传 m3u8 + ts 回 COS
     * 4. 截封面图
     * 5. 清理本地临时文件
     */
    private void transcodeToHls(Video video) throws Exception {
        // 1. 从 COS 下载原始文件到本地临时目录（CosManager.downloadToFile 参见 §〇.1）
        File localInput = cosManager.downloadToFile(video.getUrl());
        File outputDir = null;
        try {
            // 2. 准备输出目录
            outputDir = new File(localInput.getParent(), "hls_" + video.getId());
            outputDir.mkdirs();
            String m3u8Path = new File(outputDir, "index.m3u8").getAbsolutePath();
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

            // 读取 FFmpeg 输出日志（避免子进程阻塞）
            String ffmpegLog = new String(process.getInputStream().readAllBytes());
            int exitCode = process.waitFor();
            if (exitCode != 0) {
                throw new RuntimeException("FFmpeg 转码失败, exitCode=" + exitCode
                        + "\n" + ffmpegLog);
            }
            log.info("FFmpeg 转码完成: videoId={}, output={}", video.getId(), m3u8Path);

            // 4. 提取封面图（第 1 秒帧）—— 检查 exitCode
            String coverPath = new File(outputDir, "cover.jpg").getAbsolutePath();
            Process coverProcess = new ProcessBuilder(ffmpegPath,
                    "-i", localInput.getAbsolutePath(),
                    "-ss", "00:00:01", "-vframes", "1",
                    coverPath
            ).redirectErrorStream(true).start();
            int coverExitCode = coverProcess.waitFor();
            if (coverExitCode != 0) {
                log.warn("封面截帧失败（非致命）: videoId={}, exitCode={}", video.getId(), coverExitCode);
                // 不抛异常——封面缺失不影响视频播放
            }

            // 5. 提取视频元数据（FFprobe：时长/宽高/码率）
            extractMetadata(video, localInput);

            // 6. 上传 HLS + 封面到 COS
            String hlsPrefix = "video/hls/" + video.getId() + "/";
            for (File f : Objects.requireNonNull(outputDir.listFiles())) {
                if (f.isFile()) {
                    cosManager.putObject(hlsPrefix + f.getName(), f);
                }
            }

            // 7. 更新 DB
            video.setHlsUrl(hlsPrefix + "index.m3u8");
            if (new File(coverPath).exists()) {
                video.setThumbnailUrl(hlsPrefix + "cover.jpg");
            }
            video.setTranscodeStatus("completed");

        } finally {
            // 8. 清理本地临时文件（finally 确保即使异常也清理）
            if (localInput != null && localInput.exists()) localInput.delete();
            if (outputDir != null && outputDir.exists()) {
                for (File f : Objects.requireNonNull(outputDir.listFiles())) f.delete();
                outputDir.delete();
            }
        }

        log.info("FFmpeg 转码全部完成: videoId={}, hlsUrl={}", video.getId(), video.getHlsUrl());
    }

    /**
     * 通过 FFprobe 提取视频元数据：时长、宽度、高度、码率。
     * 失败时仅打 warn 日志，不中断主流程。
     */
    private void extractMetadata(Video video, File videoFile) {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                    ffmpegPath.replace("ffmpeg", "ffprobe"),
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
        if (!"completed".equals(video.getTranscodeStatus())
                || StrUtil.isBlank(video.getHlsUrl())) {
            return null;  // 转码未完成，前端展示处理中状态
        }
        boolean isPublic = "shared".equals(video.getVisibility())
                && video.getReviewStatus() != null
                && video.getReviewStatus() == 1;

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
    private void handleTranscodeFailure(Video video) {
        int retry = Optional.ofNullable(video.getRetryCount()).orElse(0);
        if (retry >= 3) {
            video.setTranscodeStatus("failed");
            log.error("转码多次失败（共 {} 次），标记为 failed: videoId={}",
                    retry + 1, video.getId());
        } else {
            video.setRetryCount(retry + 1);
            video.setTranscodeStatus("pending"); // 回退，等待定时任务重试
            log.warn("FFmpeg 转码失败第 {} 次: videoId={}", retry + 1, video.getId());
        }
    }
}