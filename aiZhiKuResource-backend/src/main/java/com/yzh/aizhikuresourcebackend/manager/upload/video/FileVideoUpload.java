package com.yzh.aizhikuresourcebackend.manager.upload.video;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoMetadata;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * MultipartFile 视频上传实现（对齐 {@link com.yzh.aizhikuresourcebackend.manager.upload.document.FileDocumentUpload}）
 *
 * <p>P0 阶段：仅算 MD5（用于秒传去重），不解析 duration/width/height/bitrate。
 * P1 阶段：按需引入 FFprobe 或 MediaInfoRequest 提取完整元数据。
 *
 * @author yzh
 * @see com.yzh.aizhikuresourcebackend.manager.upload.document.FileDocumentUpload
 * @since 2026/7/21
 */
@Component
@Slf4j
public class FileVideoUpload extends VideoUploadTemplate {

    /** 最大上传大小：500MB */
    private static final long MAX_SIZE = 500 * 1024 * 1024L;

    @Override
    protected void validVideo(Object inputSource) {
        MultipartFile file = (MultipartFile) inputSource;
        ThrowUtils.throwIf(file == null || file.isEmpty(), ErrorCode.PARAMS_ERROR, "文件不能为空");
        ThrowUtils.throwIf(file.getSize() > MAX_SIZE,
                ErrorCode.PARAMS_ERROR, "文件大小不能超过 500MB");
    }

    @Override
    protected void processVideo(Object inputSource, File tempFile) {
        try {
            ((MultipartFile) inputSource).transferTo(tempFile);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "文件写入失败");
        }
    }

    @Override
    protected String getFileSuffix(Object inputSource) {
        return FileUtil.getSuffix(((MultipartFile) inputSource).getOriginalFilename());
    }

    /**
     * P0 元数据提取：只算 MD5（对齐 FileDocumentUpload 的 SHA-256 模式）
     * P1 可在此处引入 FFprobe 或 CI MediaInfoRequest 提取 duration/width/height/bitrate
     */
    @Override
    protected VideoMetadata extractMetadata(File tempFile, String suffix) {
        String fileMd5;
        try (InputStream is = new FileInputStream(tempFile)) {
            fileMd5 = DigestUtils.md5Hex(is);
        } catch (IOException e) {
            log.warn("MD5 计算失败, file={}", tempFile.getName(), e);
            fileMd5 = IdUtil.fastSimpleUUID(); // 降级：随机串防止秒传误命中
        }
        return VideoMetadata.builder()
                .fileMd5(fileMd5)
                .duration(null)    // P1: FFprobe
                .width(null)       // P1: FFprobe
                .height(null)      // P1: FFprobe
                .bitrate(null)     // P1: FFprobe
                .codecName(null)   // P1: FFprobe
                .frameRate(null)   // P1: FFprobe
                .build();
    }
}