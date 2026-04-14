package com.yzh.aizhikuresourcebackend.manager;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.qcloud.cos.utils.DateUtils;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.util.Date;

/**
 * 通用的文件管理类
 * 该服务提供一个上传图片并返回图片解析信息的方法
 * // todo 待完善 后续添加其他文件上传、下载、解析等功能，比如pdf、word、markdown，会用到一个解析框架 如Apache Tika等
 * @author yzh
 * @since 2026/4/14
 **/
@Service
@Slf4j
public class FileManager {

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private CosManager cosManager;


    /**
     * 上传图片并返回图片解析信息
     * @param multipartFile  文件
     * @param uploadPathPrefix 上传路径前缀
     * @return 图片解析信息
     */
    public UploadPictureResultParsing uploadPicture(MultipartFile multipartFile, String uploadPathPrefix) {
        // 0. 校验图片
        validatePicture(multipartFile);
        // 1. 获取文件路径
        // 为了保证文件名相同情况下上传存储不会冲突，可以在文件名前添加一个随机字符串或者时间戳
        String uuid = RandomUtil.randomString(16);
        String originalFilename = multipartFile.getOriginalFilename();
        // 拼接文件名称，避免用户文件名称冲突
        String uploadFileName = String.format(
                "%s_%s.%s",
                DateUtil.formatDate(new Date()),
                uuid,
                FileUtil.getSuffix(originalFilename));
        String uploadPath = String.format("%s/%s", uploadPathPrefix, uploadFileName);
        // 2. 临时文件
        File tempFile = null;
        try {
            // 3. 将MultipartFile 转为 File
            tempFile = File.createTempFile(uploadPath, null);
            multipartFile.transferTo(tempFile);
            // 4. 上传文件
            PutObjectResult putPictureObject = cosManager.putPictureObject(uploadPath, tempFile);
            // 5. 解析图片信息 -> 封装
            ImageInfo imageInfo = putPictureObject.getCiUploadResult().getOriginalInfo().getImageInfo();
            UploadPictureResultParsing uploadPictureResultParsing = new UploadPictureResultParsing();
            uploadPictureResultParsing.setUrl(cosClientConfig.getHost() + "/" + uploadPath);
            uploadPictureResultParsing.setPicName(FileUtil.mainName(originalFilename));
            int picWidth = imageInfo.getWidth();
            int picHeight = imageInfo.getHeight();
            double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();
            uploadPictureResultParsing.setPicWidth(picWidth);
            uploadPictureResultParsing.setPicHeight(picHeight);
            uploadPictureResultParsing.setPicScale(picScale);
            uploadPictureResultParsing.setPicSize(FileUtil.size(tempFile));

            // 存的是解析之后的格式，而不是原始的图片后缀
            uploadPictureResultParsing.setPicFormat(imageInfo.getFormat());

            // 6. 返回图片解析信息
            return uploadPictureResultParsing;

        } catch (Exception e) {
            log.error("上传图片失败，uploadPath = {}", uploadPath, e);
            throw  new BusinessException(ErrorCode.SYSTEM_ERROR, "上传图片失败");
        } finally {
            // 7. 删除临时文件
            deleteTempFile(tempFile);
        }
    }

    // todo 可以用枚举类（FileUploadBizEnum）支持根据业务场景区分文件上传路径、校验规则等，从而复用 FileManager。

    /**
     * 校验图片
     *
     * @param multipartFile 文件
     */
    private void validatePicture(MultipartFile multipartFile) {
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
}
