package com.yzh.aizhikuresourcebackend.manager.upload.video;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.vo.video.UploadVideoResult;
import com.yzh.aizhikuresourcebackend.domain.vo.video.VideoMetadata;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.Date;

/**
 * 视频上传模板（对齐 {@link com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentUploadTemplate} 的模板方法模式）
 *
 * <p>骨架算法（final，子类不可覆写）：
 * <ol>
 *   <li>validVideo(inputSource)     — 校验</li>
 *   <li>getFileSuffix(inputSource)  — 获取后缀 + 白名单校验</li>
 *   <li>规范化路径 + 创建临时文件</li>
 *   <li>processVideo(inputSource, tmpFile) — 将输入源写入临时文件</li>
 *   <li>COS putObject</li>
 *   <li>extractMetadata(tmpFile, suffix)   — 提取元数据</li>
 *   <li>封装 UploadVideoResult 返回</li>
 * </ol>
 *
 * <p>⚠️ 本类的 uploadVideo 方法必须在事务外调用（外部 IO），事务边界由 VideoServiceImpl 控制。
 *
 * @author yzh
 * @see com.yzh.aizhikuresourcebackend.manager.upload.document.DocumentUploadTemplate
 * @since 2026/7/21
 */
@Slf4j
public abstract class VideoUploadTemplate {

    @Resource
    protected CosManager cosManager;

    @Resource
    protected CosClientConfig cosClientConfig;

    /**
     * 视频上传（模板方法，final 防止子类破坏骨架）
     *
     * @param inputSource      文件源（MultipartFile / InputStream / URL 等）
     * @param uploadPathPrefix 上传路径前缀（如 "public/123" / "teamSpace/456"）
     * @return UploadVideoResult（含 url / cosKey / fileSize / fileFormat / metadata）
     */
    public final UploadVideoResult uploadVideo(Object inputSource, String uploadPathPrefix) {
        // 1. 校验（子类实现：文件非空、大小限制等）
        validVideo(inputSource);

        // 2. 获取文件后缀 + 白名单校验（对齐 DocumentUploadTemplate）
        String suffix = getFileSuffix(inputSource).toLowerCase();
        ThrowUtils.throwIf(!FileConstant.VIDEO_TYPE_LIST.contains(suffix),
                ErrorCode.PARAMS_ERROR, "不支持的视频格式: " + suffix);

        // 3. 路径规范化（防路径穿越）
        String safePrefix = StrUtil.removeSuffix(
                uploadPathPrefix.replaceAll("\\.{2,}", ""), "/");
        String path = safePrefix + "/video/"
                + DateUtil.format(new Date(), "yyyyMMdd") + "_"
                + IdUtil.fastSimpleUUID() + "." + suffix;

        // 4. 创建临时文件 → 处理 → 上传 COS（同步阻塞 IO，事务外调用）
        File tmpFile = null;
        try {
            tmpFile = File.createTempFile("video_upload_", "." + suffix);
            processVideo(inputSource, tmpFile);
            cosManager.putObject(path, tmpFile);

            // 5. 提取视频元数据（子类实现：MD5 必填，宽高等可选）
            VideoMetadata metadata = extractMetadata(tmpFile, suffix);

            // 6. 封装返回（对齐 UploadDocumentResult）
            return UploadVideoResult.builder()
                    .url(path)  // 存 COS key（非完整 URL），CosManager 所有方法都接受 key
                    .cosKey(path)
                    .thumbnailUrl(null)      // 转码完成后由 strategy 填充封面图
                    .fileSize(tmpFile.length())
                    .fileFormat(suffix)
                    .metadata(metadata)
                    .build();

        } catch (Exception e) {
            log.error("视频上传失败, path={}", path, e);
            cosManager.deleteObjectQuietly(path); // 补偿清理 COS 残留
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传视频失败");
        } finally {
            deleteTempFile(tmpFile);
        }
    }

    // ─── 抽象方法（子类实现变体部分）───

    /** 校验输入源（大小、非空等） */
    protected abstract void validVideo(Object inputSource);

    /** 将输入源写入临时文件 */
    protected abstract void processVideo(Object inputSource, File tempFile);

    /** 获取文件后缀 */
    protected abstract String getFileSuffix(Object inputSource);

    /** 提取视频元数据（MD5 必填，duration/width/height/bitrate 可选） */
    protected abstract VideoMetadata extractMetadata(File tempFile, String suffix);

    // ─── 公共方法 ───

    /** 删除临时文件（对齐 DocumentUploadTemplate.deleteTempFile） */
    private void deleteTempFile(File file) {
        if (file == null) return;
        if (!file.delete()) {
            log.error("临时文件删除失败: {}", file.getAbsolutePath());
        }
    }
}