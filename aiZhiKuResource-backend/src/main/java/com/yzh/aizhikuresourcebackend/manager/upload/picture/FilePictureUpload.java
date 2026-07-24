package com.yzh.aizhikuresourcebackend.manager.upload.picture;

import cn.hutool.core.io.FileUtil;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;

/**
 * 本地图片文件上传
 *
 * @author yzh
 * @since 2026/4/21
 **/

@Service
public class FilePictureUpload extends PictureUploadTemplate {
    @Override
    protected void validPicture(Object inputSource) {
        MultipartFile multipartFile = (MultipartFile) inputSource;
        // 1. 校验文件是否为空
        if (multipartFile == null || multipartFile.isEmpty()) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "文件不能为空");
        }
        // 2. 校验文件大小
        long size = multipartFile.getSize();
        final long MAX_SIZE = 10 * 1024 * 1024;// 10MB
        ThrowUtils.throwIf(size > MAX_SIZE, ErrorCode.PARAMS_ERROR, "文件大小不能超过 10MB");
        // 3. 校验文件后缀
        String suffix = FileUtil.getSuffix(multipartFile.getOriginalFilename());
        ThrowUtils.throwIf(!FileConstant.PIC_TYPE_LIST.contains(suffix), ErrorCode.PARAMS_ERROR, "文件类型不合法");
    }

    @Override
    protected String getOriginFilename(Object inputSource) {
        MultipartFile multipartFile = (MultipartFile) inputSource;
        return multipartFile.getOriginalFilename();
    }

    @Override
    protected void processPicture(Object inputSource, File file) throws Exception {
        MultipartFile multipartFile = (MultipartFile) inputSource;
        // 将 MultipartFile 转换为 File
        multipartFile.transferTo(file);
    }
}
