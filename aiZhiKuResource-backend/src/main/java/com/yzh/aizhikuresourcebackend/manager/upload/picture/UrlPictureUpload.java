package com.yzh.aizhikuresourcebackend.manager.upload.picture;

import cn.hutool.core.io.FileUtil;
import cn.hutool.http.*;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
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
            if (httpResponse.getStatus() != HttpStatus.HTTP_OK) {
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
            // 6. 校验图片大小
            String contentLength = httpResponse.header("Content-Length");
            ThrowUtils.throwIf(StringUtils.isNotBlank(contentLength) && Long.parseLong(contentLength) > 10 * 1024 * 1024,
                    ErrorCode.PARAMS_ERROR, "文件大小不能超过 10MB");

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
        // 下载文件到临时目录
        try {
            // 下载文件到临时目录
            HttpUtil.downloadFile(fileUrl, file);
        } catch (HttpException e) {
            // 处理HTTP异常，包括状态码567
            throw new RuntimeException("下载文件失败，URL: " + fileUrl + "，错误码: " + e.getMessage(), e);
        } catch (Exception e) {
            // 处理其他异常
            throw new RuntimeException("下载文件时发生未知错误，URL: " + fileUrl, e);
        }
    }
}
