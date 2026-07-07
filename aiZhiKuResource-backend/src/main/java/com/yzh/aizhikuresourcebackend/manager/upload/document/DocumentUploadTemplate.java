package com.yzh.aizhikuresourcebackend.manager.upload.document;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentMetadata;
import com.yzh.aizhikuresourcebackend.domain.vo.document.UploadDocumentResult;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.Date;

/**
 * 文档上传模板（延续 PictureUploadTemplate 的模板方法模式）
 * ⚠️ 本类的 uploadDocument 方法必须在事务外调用（外部 IO），参见 §17.1 事务边界原则
 *
 * @author yzh
 * @since 2026/7/7
 */
@Slf4j
public abstract class DocumentUploadTemplate {

    @Resource
    private CosManager cosManager;

    @Resource
    private CosClientConfig cosClientConfig;  // getHost() 从 cosClientConfig 拿，与 PictureUploadTemplate 保持一致

    /**
     * 文档上传
     * @param inputSource     文件源（MultipartFile、InputStream、URL 等）
     * @param uploadPathPrefix 上传路径前缀（如空间名/用户ID/）
     * @return 上传结果（包含 URL、COS Key、缩略图 URL、文件大小、格式、页数、字数、SHA256 等）
     */
    public UploadDocumentResult uploadDocument(Object inputSource, String uploadPathPrefix) {
        // 1. 校验（validDocument 内部应包含文件大小、MIME 检查）
        validDocument(inputSource);

        // 2. 获取文件后缀，校验后缀白名单（防止上传exe，bat，html 等文件）
        String suffix = getFileSuffix(inputSource).toLowerCase();
        ThrowUtils.throwIf(!FileConstant.FILE_TYPE_LIST.contains(suffix), ErrorCode.PARAMS_ERROR, "文件类型不支持");

        // 3. 路径规范化（防路径穿越，去掉../ 以及多余的斜杠）
        // \\.{2,} 匹配两个或以上的点，替换为空字符串，避免路径穿越
        String safePrefix = StrUtil.removeSuffix(uploadPathPrefix.replaceAll("\\.{2,}", ""), "/");
        String path = safePrefix + "/document/"
                + DateUtil.format(new Date(), "yyyyMMdd") + "_"
                + IdUtil.fastSimpleUUID() + "." + suffix;

        // 4. 创建临时文件
        File tmpFile = null;
        try {
            tmpFile = File.createTempFile("doc_upload_", ".tmp");

            // 5. 上传到 COS （同步阻塞，纯 IO 操作，事务外调用）
            processDocument(inputSource, tmpFile);
            cosManager.putObject(path, tmpFile);

            // 6. 提取文档元信息（如页数、标题、作者等）
            DocumentMetadata metadata = extractMetadata(tmpFile, suffix);

            // 7. 封装返回
            String thumbnailUrl = null;
            if (FileConstant.FILE_THUMBNAIL_TYPE_LIST.contains(suffix)) {
                // 生成缩略图 URL（仅对支持的文档类型生成缩略图）
                thumbnailUrl = generateDocThumbnail(path);
            }

            return UploadDocumentResult.builder()
                    .url(cosClientConfig.getHost() + "/" + path)
                    .cosKey(path)                        // 存 key 便于清理时无需再解析
                    .thumbnailUrl(thumbnailUrl)
                    .fileSize(tmpFile.length())
                    .fileFormat(suffix)
                    .pageCount(metadata.getPageCount())
                    .wordCount(metadata.getWordCount())
                    .sha256(metadata.getSha256())        // 用于秒传去重（§15.1）
                    .build();

        } catch (Exception e) {
            log.error("文档上传失败, path={}", path, e);
            // 主动补偿：COS 可能已上传部分对象，静默删除避免残留
            cosManager.deleteObjectQuietly(path);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传文档失败");
        } finally {
            deleteTempFile(tmpFile); // 复用 PictureUploadTemplate 的 deleteTempFile 模式
        }
    }

    /**
     * 生成文档缩略图
     */
    private String generateDocThumbnail(String path) {
        return cosManager.generateDocPreviewUrl(path);
    }

    /**
     * 删除临时文件
     */
    public void deleteTempFile(File file) {
        if (file == null) {
            return;
        }
        // 删除临时文件
        boolean deleteResult = file.delete();
        if (!deleteResult) {
            log.error("file delete error, filepath = {}", file.getAbsolutePath());
        }
    }

    protected abstract void validDocument(Object inputSource);
    protected abstract void processDocument(Object inputSource, File file);
    protected abstract String getFileSuffix(Object inputSource);
    protected abstract DocumentMetadata extractMetadata(File tempFile, String suffix);

}
