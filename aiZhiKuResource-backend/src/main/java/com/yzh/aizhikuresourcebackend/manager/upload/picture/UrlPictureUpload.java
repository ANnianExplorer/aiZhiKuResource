package com.yzh.aizhikuresourcebackend.manager.upload.picture;

import cn.hutool.core.io.FileUtil;
import cn.hutool.http.*;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.yzh.aizhikuresourcebackend.config.ResourceAdmissionProperties;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import com.yzh.aizhikuresourcebackend.exception.UploadAdmissionException;
import com.yzh.aizhikuresourcebackend.manager.upload.UploadBoundedStreams;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.file.Files;
import java.util.List;

/**
 * URL图片文件上传
 *
 * @author yzh
 * @since 2026/4/21
 **/

@Service
@Slf4j
public class UrlPictureUpload extends PictureUploadTemplate {

    @Resource
    private ResourceAdmissionProperties properties;

    @Override
    protected void validPicture(Object inputSource) {
        String fileUrl = (String) inputSource;

        // 1. 校验链接URL是否为空
        ThrowUtils.throwIf(StringUtils.isBlank(fileUrl), ErrorCode.PARAMS_ERROR, "图片链接不能为空");

        // 2. 校验链接URL是否合法
        try {
            new URL(fileUrl);// 校验格式
        } catch (MalformedURLException e) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "图片链接不合法");
        }
        // 3. 校验 URL 协议
        ThrowUtils.throwIf(!fileUrl.startsWith("http://") && !fileUrl.startsWith("https://")
                , ErrorCode.PARAMS_ERROR, "图片仅支持 HTTP 或 HTTPS 协议");
        // 4. 发送 HEAD 请求以验证图片是否存在
        HttpResponse httpResponse = null;
        try {
            httpResponse = HttpUtil.createRequest(Method.HEAD, fileUrl)
            // 添加 .setFollowRedirects(true) 让 Hutool 自动跟随 301/302 重定向，这样就能获取到最终的图片信息和正确的 Content-Type。
                    .setFollowRedirects(true)
                    .execute();
            // 说明没有 HEAD 请求，则是非正常返回，就不需要执行后续的校验逻辑了
            // 有些 URL 地址可能不支持通过 HEAD 请求访问，为了提高导入成功率，
            // 即使 HEAD 请求访问失败，也不会报错，并且不用执行后续的校验。**仅对能获取到的信息进行校验。**
            if (httpResponse.getStatus() != cn.hutool.http.HttpStatus.HTTP_OK) {
                log.warn("HEAD 请求失败，状态码: {}, 跳过校验直接下载", httpResponse.getStatus());
                return;
            }
            // 5. 校验图片后缀
            String contentType = httpResponse.header("Content-Type");
            log.info("filePicture Content-Type: {}", contentType);
            if (StringUtils.isNotBlank(contentType)) {
                // 如果我还是想要用常量来写呢？
                // 允许的图片类型
                List<String> ALLOW_TYPE = FileConstant.PIC_TYPE_LIST.stream()
                        .map(suffix -> {
                            return "image/" + suffix;
                        }).toList();
                ThrowUtils.throwIf(!ALLOW_TYPE.contains(contentType.toLowerCase()),
                        ErrorCode.PARAMS_ERROR, "文件类型错误");
            }
            // 6. 校验图片大小（首发上限 5 MiB；请求头不可信时由 processPicture 流式截断兜底）
            String contentLength = httpResponse.header("Content-Length");
            long maxBytes = properties.getLimits().getPictureMaxBytes();
            ThrowUtils.throwIf(StringUtils.isNotBlank(contentLength) && Long.parseLong(contentLength) > maxBytes,
                    ErrorCode.PARAMS_ERROR, "图片大小不能超过 " + (maxBytes / 1024 / 1024) + " MiB");

        } finally {
            // 不要忘记关闭资源，避免内存泄漏
            if (httpResponse != null) {
                httpResponse.close();
            }
        }
    }

    @Override
    protected String getOriginFilename(Object inputSource) {
        String fileUrl = (String) inputSource;
    // 针对ai扩图进行获取文件名称
        if (fileUrl.contains("result-") && fileUrl.contains("OSSAccessKeyId")) {
            int start = fileUrl.indexOf("result-");
            int end = fileUrl.indexOf("?OSSAccessKeyId");
            return fileUrl.substring(start, end);
        }
        return FileUtil.getName(fileUrl);
    }

/*    @Override
    protected void processPicture(Object inputSource, File file) throws Exception {
        String fileUrl = (String) inputSource;
        HttpUtil.downloadFile(fileUrl, file);
    }*/
    @Override
    protected void processPicture(Object inputSource, File file) {
        String fileUrl = (String) inputSource;
        // 流式下载：请求长度未知或伪造 Content-Length 时，最多只读到单张上限 + 1 字节。
        HttpResponse response = null;
        try {
            response = HttpUtil.createRequest(Method.GET, fileUrl)
                    .setFollowRedirects(true)
                    .timeout(30_000)
                    .execute();
            if (!response.isOk()) {
                throw new RuntimeException("下载文件失败，URL: " + fileUrl + "，状态码: " + response.getStatus());
            }
            long maxBytes = properties.getLimits().getPictureMaxBytes();
            try (InputStream input = response.bodyStream();
                 OutputStream output = Files.newOutputStream(file.toPath())) {
                UploadBoundedStreams.CopyResult result = UploadBoundedStreams.copy(input, output, maxBytes);
                if (result.exceeded()) {
                    throw new UploadAdmissionException(HttpStatus.PAYLOAD_TOO_LARGE, ErrorCode.PAYLOAD_TOO_LARGE,
                            "图片大小不能超过 " + (maxBytes / 1024 / 1024) + " MiB", null);
                }
            }
        } catch (UploadAdmissionException e) {
            throw e;
        } catch (HttpException e) {
            // 处理HTTP异常，包括状态码567
            throw new RuntimeException("下载文件失败，URL: " + fileUrl + "，错误码: " + e.getMessage(), e);
        } catch (Exception e) {
            // 处理其他异常
            throw new RuntimeException("下载文件时发生未知错误，URL: " + fileUrl, e);
        } finally {
            if (response != null) {
                response.close();
            }
        }
    }
}
