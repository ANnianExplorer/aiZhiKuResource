package com.yzh.aizhikuresourcebackend.manager.upload.picture;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.date.DateUtil;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.RandomUtil;
import com.qcloud.cos.model.PutObjectResult;
import com.qcloud.cos.model.ciModel.persistence.CIObject;
import com.qcloud.cos.model.ciModel.persistence.ImageInfo;
import com.qcloud.cos.model.ciModel.persistence.ProcessResults;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.domain.dto.parsing.UploadPictureResultParsing;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.util.Date;
import java.util.List;

/**
 * 图片上传模板类
 * 模版方法的设计模式：因为现在有两种上传图片的方式，分别是本地上传文件和URL获取图片的方式，有很多的方法和内容可以复用，
 * 所以将公共的方法抽象出来，子类继承该类，实现抽象方法，从而实现图片上传功能
 *
 * @author yzh
 * @since 2026/4/21
 **/

@Slf4j
public abstract class PictureUploadTemplate {



    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private CosManager cosManager;


    /**
     * 上传图片并返回图片解析信息
     *
     * @param inputSource    文件
     * @param uploadPathPrefix 上传路径前缀
     * @return 图片解析信息
     */
    public UploadPictureResultParsing uploadPicture(Object inputSource, String uploadPathPrefix) {
        // 0. 校验图片
        validPicture(inputSource);
        // 1. 获取文件路径
        // 为了保证文件名相同情况下上传存储不会冲突，可以在文件名前添加一个随机字符串或者时间戳
        String uuid = RandomUtil.randomString(16);
        String originalFilename = getOriginFilename(inputSource);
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
            // 3. 创建临时文件
            tempFile = File.createTempFile(uploadPath, null);
            // 获取图片来源
            processPicture(inputSource, tempFile);
            // 4. 上传文件
            PutObjectResult putPictureObject = cosManager.putPictureObject(uploadPath, tempFile);
            // 5. 解析图片信息 -> 封装
            ImageInfo imageInfo = putPictureObject.getCiUploadResult().getOriginalInfo().getImageInfo();

            // 5.1 图片处理
            // 5.1.1 图片压缩成webp格式，获取压缩后的图片信息
            ProcessResults processResults = putPictureObject.getCiUploadResult().getProcessResults();
            List<CIObject> ciObjectList = processResults.getObjectList();// 获取图片处理结果
            if (CollUtil.isNotEmpty(ciObjectList)) {
                CIObject compressCiObject = ciObjectList.get(0);// 获取压缩后的图片处理结果
                CIObject thumbnailCiObject = compressCiObject;// 如果没有缩略图，默认使用压缩后的图片处理结果
                if (ciObjectList.size() > 1) {
                    thumbnailCiObject = ciObjectList.get(1);// 获取缩略图处理结果
                }
                // todo 其实这里可以加一些逻辑，比如保存原图的地址到数据中，那么也就是说要对数据库增加原图rul字段以及UploadPictureResultParsing也要改
                // 目前为了保证文件空间，暂时做把原图删除的操作，后续如果有需要再改成保存原图地址的方式
                cosManager.deleteObject(uploadPath);

                return buildResult(originalFilename, compressCiObject, thumbnailCiObject, imageInfo);
            }

            // 6. 返回图片解析信息（没有压缩）
            return buildResult(uploadPath, originalFilename, imageInfo, tempFile);

        } catch (BusinessException e) {
            // 保留上传准入等业务异常（如 URL 导入超出 5 MiB 的 413），不要统一改写成系统错误
            throw e;
        } catch (Exception e) {
            log.error("上传图片失败，uploadPath = {}", uploadPath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "上传图片失败");
        } finally {
            // 7. 删除临时文件
            deleteTempFile(tempFile);
        }
    }

    /**
     * 校验输入源（本地文件或 URL）
     */
    protected abstract void validPicture(Object inputSource);

    /**
     * 获取输入源的原始文件名
     */
    protected abstract String getOriginFilename(Object inputSource);

    /**
     * 处理输入源并生成本地临时文件
     */
    protected abstract void processPicture(Object inputSource, File file) throws Exception;


    /**
     * 返回图片解析信息
     * @param uploadPath 上传路径
     * @param originalFilename 原始文件名
     * @param imageInfo 图片信息
     * @param tempFile 临时文件
     * @return 图片解析信息
     */
    private UploadPictureResultParsing buildResult(String uploadPath, String originalFilename, ImageInfo imageInfo, File tempFile) {
        UploadPictureResultParsing uploadPictureResultParsing = new UploadPictureResultParsing();
//        uploadPictureResultParsing.setUrl(cosClientConfig.getHost() + "/" + uploadPath);
        uploadPictureResultParsing.setUrl(uploadPath);
        uploadPictureResultParsing.setPicName(FileUtil.mainName(originalFilename));
        int picWidth = imageInfo.getWidth();
        int picHeight = imageInfo.getHeight();
        double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();
        uploadPictureResultParsing.setPicWidth(picWidth);
        uploadPictureResultParsing.setPicHeight(picHeight);
        uploadPictureResultParsing.setPicScale(picScale);
        uploadPictureResultParsing.setPicSize(FileUtil.size(tempFile));

        // 获取图片颜色
        uploadPictureResultParsing.setPicColor(imageInfo.getAve());

        // 存的是解析之后的格式，而不是原始的图片后缀
        uploadPictureResultParsing.setPicFormat(imageInfo.getFormat());
        return uploadPictureResultParsing;
    }
    /**
     * 构建图片解析信息
     * @param originalFilename 原始文件名
     * @param compressCiObject 压缩后的图片处理结果
     * @param thumbnailCiObject 缩略图处理结果
     * @return 图片解析信息
     */
    private UploadPictureResultParsing buildResult(String originalFilename, CIObject compressCiObject, CIObject thumbnailCiObject, ImageInfo imageInfo) {
        UploadPictureResultParsing uploadPictureResultParsing = new UploadPictureResultParsing();

        // === 旧：key 是图片处理之后的路径，包含了上传路径前缀和文件名称（不包含域名），所以拼接成完整的 URL 时需要加上域名
        // === 新： 这里不拼接域名，直接返回 key
//        uploadPictureResultParsing.setUrl(cosClientConfig.getHost() + "/" + compressCiObject.getKey());
        uploadPictureResultParsing.setUrl(compressCiObject.getKey());
        uploadPictureResultParsing.setPicName(FileUtil.mainName(originalFilename));
        int picWidth = compressCiObject.getWidth();
        int picHeight = compressCiObject.getHeight();
        double picScale = NumberUtil.round(picWidth * 1.0 / picHeight, 2).doubleValue();
        uploadPictureResultParsing.setPicWidth(picWidth);
        uploadPictureResultParsing.setPicHeight(picHeight);
        uploadPictureResultParsing.setPicScale(picScale);
        uploadPictureResultParsing.setPicSize(compressCiObject.getSize().longValue());
//        uploadPictureResultParsing.setThumbnailUrl(cosClientConfig.getHost() + "/" + thumbnailCiObject.getKey());
        uploadPictureResultParsing.setThumbnailUrl(thumbnailCiObject.getKey());

        // 获取图片颜色
        uploadPictureResultParsing.setPicColor(imageInfo.getAve());

        // 存的是解析之后的格式，而不是原始的图片后缀
        uploadPictureResultParsing.setPicFormat(compressCiObject.getFormat());
        return uploadPictureResultParsing;
    }

    // todo 可以用枚举类（FileUploadBizEnum）支持根据业务场景区分文件上传路径、校验规则等，从而复用 FileManager。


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