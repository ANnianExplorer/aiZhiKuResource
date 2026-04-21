package com.yzh.aizhikuresourcebackend.manager;

import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.http.HttpResponse;
import cn.hutool.http.HttpStatus;
import cn.hutool.http.HttpUtil;
import cn.hutool.http.Method;
import com.baomidou.mybatisplus.core.toolkit.StringUtils;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.constant.FileConstant;
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.exception.ThrowUtils;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Date;

/**
 * 通用的文件管理类
 * 该服务提供一个上传图片并返回图片解析信息的方法
 * // todo 待完善 后续添加其他文件上传、下载、解析等功能，比如pdf、word、markdown，会用到一个解析框架 如Apache Tika等
 *
 * @author yzh
 * @since 2026/4/14
 **/
@Service
@Slf4j
@Deprecated(since = "2026-04-15", forRemoval = true) // 先标记过时，后续会删除该类，直接在 upload/ 中实现上传图片并返回图片解析信息的方法
public class FileManager {

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private CosManager cosManager;


    /**
     * 上传图片并返回图片解析信息
     *
     * @param multipartFile    文件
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
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传图片失败");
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

    public UploadPictureResultParsing uploadPictureByUrl(String fileUrl, String uploadPathPrefix) {
        // 0. 校验图片
        validatePictureByUrl(fileUrl);
        // 1. 获取文件路径
        // 为了保证文件名相同情况下上传存储不会冲突，可以在文件名前添加一个随机字符串或者时间戳
        String uuid = RandomUtil.randomString(16);
        String originFilename = FileUtil.mainName(fileUrl);
        // 拼接文件名称，避免用户文件名称冲突
        String uploadFileName = String.format(
                "%s_%s.%s",
                DateUtil.formatDate(new Date()),
                uuid,
                FileUtil.getSuffix(originFilename));
        String uploadPath = String.format("%s/%s", uploadPathPrefix, uploadFileName);
        // 2. 临时文件
        File tempFile = null;
        try {
            // 3. 将MultipartFile 转为 File
            tempFile = File.createTempFile(uploadPath, null);
            //multipartFile.transferTo(tempFile);
            HttpUtil.downloadFile(fileUrl, tempFile);
            // 4. 上传文件
            PutObjectResult putPictureObject = cosManager.putPictureObject(uploadPath, tempFile);
            // 5. 解析图片信息 -> 封装
            ImageInfo imageInfo = putPictureObject.getCiUploadResult().getOriginalInfo().getImageInfo();
            UploadPictureResultParsing uploadPictureResultParsing = new UploadPictureResultParsing();
            uploadPictureResultParsing.setUrl(cosClientConfig.getHost() + "/" + uploadPath);
            uploadPictureResultParsing.setPicName(FileUtil.mainName(originFilename));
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
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传图片失败");
        } finally {
            // 7. 删除临时文件
            deleteTempFile(tempFile);
        }
    }

    private void validatePictureByUrl(String fileUrl) {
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
            httpResponse = HttpUtil.createRequest(Method.HEAD, fileUrl).execute();
            // 说明没有 HEAD 请求，则是非正常返回，就不需要执行后续的校验逻辑了
            // 有些 URL 地址可能不支持通过 HEAD 请求访问，为了提高导入成功率，
            // 即使 HEAD 请求访问失败，也不会报错，并且不用执行后续的校验。**仅对能获取到的信息进行校验。**
            if (httpResponse.getStatus() != HttpStatus.HTTP_OK) {
                return;
            }
            // 5. 校验图片后缀
            String contentType = httpResponse.header("Content-Type");
            if (StringUtils.isNotBlank(contentType)) {
                // 如果我还是想要用常量来写呢？
                // 允许的图片类型
                FileConstant.PIC_TYPE_LIST.forEach(suffix -> {
                    ThrowUtils.throwIf(!(contentType.toLowerCase()).equals("image/" + suffix),
                            ErrorCode.PARAMS_ERROR, "文件类型错误");
                });
                /*final List<String> ALLOW_CONTENT_TYPES = Arrays.asList("image/jpeg", "image/jpg", "image/png", "image/webp");
                ThrowUtils.throwIf(!ALLOW_CONTENT_TYPES.contains(contentType.toLowerCase()),
                        ErrorCode.PARAMS_ERROR, "文件类型错误");*/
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
}
/* 原来的上传图片的业务逻辑

@Override
    public PictureVO uploadPicture(MultipartFile multipartFile, PictureUploadRequest pictureUploadRequest, User loginUser) {

        // 1. 用户是否登录
        ThrowUtils.throwIf(loginUser == null, ErrorCode.NOT_LOGIN_ERROR, "请先登录");
        // 2. 判断是否是首次上传
        Long pictureId = null;
        if (pictureUploadRequest.getId() != null) {
            pictureId = pictureUploadRequest.getId();
        }
        if (pictureId != null) {
            // 说明是更新图片，先查询数据库，判断图片是否存在
            boolean exists = this.lambdaQuery()
                    .eq(Picture::getId, pictureId)
                    .exists();
            ThrowUtils.throwIf(!exists, ErrorCode.PARAMS_ERROR, "图片不存在");
            // 增加权限校验，仅本人或管理员可以编辑更新图片
            if (!loginUser.getId().equals(this.getById(pictureId).getUserId()) && !userService.isAdmin(loginUser)) {
                throw new BusinessException(ErrorCode.NO_AUTH_ERROR, "无权限操作");
            }
        }
        // 3. 上传图片到COS
        String uploadPicPrefix = String.format("public/%s", loginUser.getId());
        UploadPictureResultParsing resultParsing = fileManager.uploadPicture(multipartFile, uploadPicPrefix);
        // 4. 保存图片信息到数据库
        // 获取图片信息
        Picture picture = getPicture(loginUser, resultParsing, pictureId);

        boolean save = this.saveOrUpdate(picture);
        ThrowUtils.throwIf(!save, ErrorCode.OPERATION_ERROR, "保存图片信息失败");

        return PictureVO.objToVo(picture);
    }
 */
