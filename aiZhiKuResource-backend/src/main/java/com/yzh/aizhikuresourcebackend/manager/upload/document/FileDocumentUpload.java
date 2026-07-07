package com.yzh.aizhikuresourcebackend.manager.upload.document;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import com.yzh.aizhikuresourcebackend.domain.vo.document.DocumentMetadata;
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
 * FilePictureUpload 的文档版本（实现 DocumentUploadTemplate 的抽象方法）
 * P0 阶段：只算 SHA-256，不解析页数/字数
 */
@Component
@Slf4j
public class FileDocumentUpload extends DocumentUploadTemplate {


    /**
     * 文档校验
     */
    @Override
    protected void validDocument(Object inputSource) {
        MultipartFile file = (MultipartFile) inputSource;
        ThrowUtils.throwIf(file == null || file.isEmpty(), ErrorCode.PARAMS_ERROR, "文件不能为空");
        ThrowUtils.throwIf(file.getSize() > 50 * 1024 * 1024L,
                ErrorCode.PARAMS_ERROR, "文件大小不能超过 50MB");
    }

    /**
     * 将 MultipartFile 转换为 File
     * @param inputSource MultipartFile
     * @param tempFile 临时文件
     */
    @Override
    protected void processDocument(Object inputSource, File tempFile) {
        try {
            ((MultipartFile) inputSource).transferTo(tempFile);
        } catch (IOException e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "文件写入失败");
        }
    }

    /**
     * 获取文件后缀
     */
    @Override
    protected String getFileSuffix(Object inputSource) {
        return FileUtil.getSuffix(((MultipartFile) inputSource).getOriginalFilename());
    }
    /**
     * P0 元数据提取：只算 SHA-256，不引入任何解析库
     * P1 可在此处按 suffix 分支引入 pdfbox（PDF页数）等
     */
    @Override
    protected DocumentMetadata extractMetadata(File tempFile, String suffix) {
        String sha256;
        // 语法糖：try-with-resources 自动关闭流，避免内存泄漏
        try (InputStream is = new FileInputStream(tempFile)) {
            // commons-codec 已在 pom.xml §17.11 中声明，无需额外引入
            // sha-256: 指的是 SHA-256，是一种哈希算法，用于计算文件的 SHA-256 值
            sha256 = DigestUtils.sha256Hex(is);
        } catch (IOException e) {
            log.warn("SHA-256 计算失败, file={}", tempFile.getName(), e);
            sha256 = IdUtil.fastSimpleUUID(); // 降级：随机串防止秒传误命中
        }
        return DocumentMetadata.builder()
                .sha256(sha256)
                .pageCount(null)   // P1 按需扩展
                .wordCount(null)   // P1 按需扩展
                .build();
    }
}