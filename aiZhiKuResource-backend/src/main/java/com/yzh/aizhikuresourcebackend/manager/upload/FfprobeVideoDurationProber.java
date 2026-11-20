package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.concurrent.TimeUnit;

/**
 * 使用 ffprobe 在本地临时文件阶段核实时长。
 *
 * <p>ffprobe 路径优先从 {@code video.ffmpeg.path} 推导（ffmpeg → ffprobe），
 * 找不到时回退 PATH 中的 {@code ffprobe}。探测超时、无法解析、进程失败都退回，
 * 不允许把无法核实时长的视频送入转码与审核。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Component
@Slf4j
public class FfprobeVideoDurationProber implements VideoDurationProber {

    @Resource
    private ResourceAdmissionProperties properties;

    @Value("${video.ffmpeg.path:}")
    private String ffmpegPath;

    @Override
    public Long probeSeconds(MultipartFile file) {
        File tempFile = null;
        try {
            tempFile = File.createTempFile("video_probe_", ".mp4");
            // 不能用 MultipartFile.transferTo(File)：Tomcat 会“移动”multipart 临时文件，
            // 导致后续业务再次读取同一个 MultipartFile 时拿到空流。这里只复制，不动原文件。
            try (InputStream input = file.getInputStream();
                 OutputStream output = Files.newOutputStream(tempFile.toPath())) {
                input.transferTo(output);
            }
            String probe = resolveProbePath();
            Process process = new ProcessBuilder(
                    probe,
                    "-v", "error",
                    "-show_entries", "format=duration",
                    "-of", "default=noprint_wrappers=1:nokey=1",
                    tempFile.getAbsolutePath())
                    .redirectErrorStream(true)
                    .start();
            boolean finished = process.waitFor(properties.getVideo().getProbeTimeoutSeconds(), TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                throw new UploadAdmissionException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                        "视频时长检测超时，已退回", null);
            }
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (process.exitValue() != 0 || !StringUtils.hasText(output)) {
                throw new UploadAdmissionException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                        "无法识别视频时长，已退回", null);
            }
            String firstLine = output.split("\\s+")[0];
            double seconds = Double.parseDouble(firstLine);
            if (seconds <= 0) {
                throw new UploadAdmissionException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                        "视频时长异常，已退回", null);
            }
            return (long) Math.ceil(seconds);
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UploadAdmissionException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "视频时长检测被中断，请稍后重试", null);
        } catch (Exception e) {
            log.error("ffprobe 时长探测失败", e);
            throw new UploadAdmissionException(HttpStatus.SERVICE_UNAVAILABLE, ErrorCode.SERVICE_UNAVAILABLE,
                    "视频时长检测暂不可用，请稍后重试", null);
        } finally {
            if (tempFile != null && !tempFile.delete()) {
                log.warn("视频探测临时文件删除失败: {}", tempFile.getAbsolutePath());
            }
        }
    }

    /**
     * 从 ffmpeg 路径推导 ffprobe；不存在时回退 PATH。
     */
    private String resolveProbePath() {
        if (StringUtils.hasText(ffmpegPath)) {
            String candidate = ffmpegPath.replaceAll("(?i)ffmpeg(\\.exe)?$", "ffprobe$1");
            if (new File(candidate).exists()) {
                return candidate;
            }
        }
        return "ffprobe";
    }
}
