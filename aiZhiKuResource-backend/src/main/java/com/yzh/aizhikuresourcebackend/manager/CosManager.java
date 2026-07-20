package com.yzh.aizhikuresourcebackend.manager;

import cn.hutool.core.io.FileUtil;
import com.qcloud.cos.COSClient;
import com.qcloud.cos.http.HttpMethodName;
import com.qcloud.cos.model.*;
import com.qcloud.cos.model.ciModel.persistence.PicOperations;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/**
 * 腾讯云COS 管理类，负责处理COS相关的业务逻辑，如文件上传、下载、删除等操作
 * @author yzh
 * @since 2026/4/14
 **/
@Component
@Slf4j
public class CosManager {

    @Resource
    private CosClientConfig cosClientConfig;

    @Resource
    private COSClient cosClient;

    // ... 一些操作 COS 的方法
    /**
     * 上传对象
     *
     * @param key  唯一键
     * @param file 文件
     */
    public PutObjectResult putObject(String key, File file) {
        PutObjectRequest putObjectRequest = new PutObjectRequest(cosClientConfig.getBucket(), key, file);
        return cosClient.putObject(putObjectRequest);
    }

    /**
     * 下载对象
     *
     * @param key 唯一键
     */
    public COSObject getObject(String key) {
        GetObjectRequest getObjectRequest = new GetObjectRequest(cosClientConfig.getBucket(), key);
        return cosClient.getObject(getObjectRequest);
    }

    /**
     * 删除对象
     *
     * @param key 唯一键
     */
    public void deleteObject(String key) {
        cosClient.deleteObject(cosClientConfig.getBucket(), key);
    }

    /**
     * 获取域名URL
     */
    public String getObjectUrl() {
        return cosClientConfig.getBucket();
    }

    /**
     * 通用上传图片对象
     *
     * @param key  唯一键 (图片的存储路径)
     * @param file 文件
     */
    public PutObjectResult putPictureObject(String key, File file) {
        PutObjectRequest putObjectRequest = new PutObjectRequest(cosClientConfig.getBucket(), key, file);
        // 可以在这里添加一些图片相关的处理逻辑，比如压缩、裁剪等
        PicOperations picOperations = new PicOperations();
        // 1 表示返回的是原图
        picOperations.setIsPicInfo(1);
        // 设置图片处理 才能使用数据万象功能，不然会报错 "No pic operations specified"

        List<PicOperations.Rule> rules = new ArrayList<>();// 创建规则列表
        // 2.1 图片压缩 为webp格式
        String webpKey = FileUtil.mainName(key) + ".webp";
        PicOperations.Rule compressRule = new PicOperations.Rule();// 压缩规则
        compressRule.setRule("imageMogr2/format/webp");
        compressRule.setBucket(cosClientConfig.getBucket());
        compressRule.setFileId(webpKey);
        rules.add(compressRule);

        // 2.2 图片压缩 缩略图
        if (file.length() > 20 * 1024) { // 为了避免缩略图比原图还大的情况，这里设置一个阈值，只有当图片大于20KB时才生成缩略图，当然这个阈值可以根据实际情况调整
            String thumbnailKey = FileUtil.mainName(key) + "_thumbnail" + FileUtil.getSuffix(key);
            PicOperations.Rule thumbnailRule = new PicOperations.Rule();// 压缩规则

            // 缩放规则 /thumbnail/<Width>x<Height>>（如果大于原图宽高，则不处理）
            thumbnailRule.setRule(String.format("imageMogr2/thumbnail/%sx%s>", 128, 128));
            thumbnailRule.setBucket(cosClientConfig.getBucket());
            thumbnailRule.setFileId(thumbnailKey);
            rules.add(thumbnailRule);
        }
        // 构造处理参数
        picOperations.setRules(rules);

        putObjectRequest.setPicOperations(picOperations);
        return cosClient.putObject(putObjectRequest);
    }

    /** 委托 CosClientConfig.getHost()，避免调用方到处 @Resource 两个 Bean */
    public String getHost() {
        return cosClientConfig.getHost();
    }

    /**
     * 静默删除：try-catch 吞异常，仅打日志。
     * 用于事务回滚补偿、失败清理场景，不能因清理异常影响主流程。
     */
    public void deleteObjectQuietly(String key) {
        try {
            cosClient.deleteObject(cosClientConfig.getBucket(), key);
        } catch (Exception e) {
            log.warn("COS 静默删除失败, key={}", key, e);
        }
    }

    /**
     * 异步删除：交给线程池，主流程立即返回。带 3 次重试。
     * 3 次都失败时仅记录 ERROR 日志（后续可接入告警/巡检脚本手动处理）。
     * 若后续需要"待补偿表 + 定时重放"能力，请引入 OutboxService 并在这里替换 log.error。
     *
     * 使用 Spring Boot 自动装配的默认 applicationTaskExecutor；
     * 建议在 AsyncConfig 里为该场景单独配置 cosCleanupExecutor 线程池并改回 @Async("cosCleanupExecutor")。
     */
    @Async
    public void deleteObjectAsync(String key) {
        for (int i = 0; i < 3; i++) {
            try {
                cosClient.deleteObject(cosClientConfig.getBucket(), key);
                return;
            } catch (Exception e) {
                log.warn("COS 异步删除第 {} 次失败, key={}", i + 1, key, e);
                if (i == 2) {
                    // 3 次仍失败：打 ERROR 日志便于监控告警；生产可接入 Outbox 待补偿表
                    log.error("COS 异步删除彻底失败, 需要人工介入, key={}", key);
                }
            }
        }
    }

    /**
     * 生成预签名 URL — 私有资源访问的核心方法。
     * 注意：Referer 防盗链应通过 cosClient.setBucketRefererConfiguration(...) 在存储桶级别配置，
     * 不需要（也不应该）在这里塞 Referer 请求头；COS 服务端会用桶配置的白名单校验客户端携带的 Referer。
     *
     * @param key        COS 对象路径
     * @param expiration 有效期（推荐 30 分钟 ~ 2 小时）
     */
    public String generatePresignedUrl(String key, Duration expiration) {
        GeneratePresignedUrlRequest req = new GeneratePresignedUrlRequest(
                cosClientConfig.getBucket(), stripQuery(key), HttpMethodName.GET);
        req.setExpiration(new Date(System.currentTimeMillis() + expiration.toMillis()));
        return cosClient.generatePresignedUrl(req).toString();
    }

    /**
     * COS CI 文档预览 URL（dstType=html，可嵌入 iframe）
     * ci-process 必须作为 URL 查询参数参与签名，不能拼进 object key
     */
    public String generateDocPreviewUrl(String key) {
        GeneratePresignedUrlRequest req = new GeneratePresignedUrlRequest(
                cosClientConfig.getBucket(), stripQuery(key), HttpMethodName.GET);
        req.setExpiration(new Date(System.currentTimeMillis() + Duration.ofMinutes(30).toMillis()));
        req.addRequestParameter("ci-process", "doc-preview");
        req.addRequestParameter("dstType", "html");
        return cosClient.generatePresignedUrl(req).toString();
    }

    private static String stripQuery(String key) {
        if (key == null) {
            return null;
        }
        int q = key.indexOf('?');
        return q > 0 ? key.substring(0, q) : key;
    }

    /**
     * 大文件分片上传初始化
     */
    public String initMultipartUpload(String key) {
        InitiateMultipartUploadRequest req = new InitiateMultipartUploadRequest(
                cosClientConfig.getBucket(), key);
        return cosClient.initiateMultipartUpload(req).getUploadId();
    }

    /**
     * 上传单个分片
     */
    public PartETag uploadPart(String key, String uploadId, int partNumber, byte[] data) {
        UploadPartRequest req = new UploadPartRequest();
        req.setBucketName(cosClientConfig.getBucket());
        req.setKey(key);
        req.setUploadId(uploadId);
        req.setPartNumber(partNumber);
        req.setInputStream(new ByteArrayInputStream(data));
        req.setPartSize(data.length);
        return cosClient.uploadPart(req).getPartETag();
    }

    /**
     * 合并分片，完成上传
     */
    public void completeMultipartUpload(String key, String uploadId, List<PartETag> parts) {
        cosClient.completeMultipartUpload(new CompleteMultipartUploadRequest(
                cosClientConfig.getBucket(), key, uploadId, parts));
    }

}
