package com.yzh.aizhikuresourcebackend.manager.upload;

import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;

/**
 * 上传文件指纹：同一请求 ID 只能绑定同一份内容。
 *
 * <p>文件取 SHA-256；URL 导入取 URL 文本的 SHA-256。
 *
 * @author yzh
 * @since 2026/11/20
 */
public final class UploadFingerprints {

    private UploadFingerprints() {
    }

    public static String of(MultipartFile file) {
        if (file == null) {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "文件不能为空", null);
        }
        try (InputStream inputStream = file.getInputStream()) {
            return DigestUtils.sha256Hex(inputStream);
        } catch (IOException e) {
            throw new UploadAdmissionException(HttpStatus.BAD_REQUEST, ErrorCode.PARAMS_ERROR,
                    "读取上传文件失败", null);
        }
    }

    public static String ofText(String text) {
        return DigestUtils.sha256Hex(text == null ? "" : text);
    }
}
