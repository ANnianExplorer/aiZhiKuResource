package com.yzh.aizhikuresourcebackend.manager.upload;

import cn.hutool.core.util.StrUtil;
import com.yzh.aizhikuresourcebackend.config.CosClientConfig;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 文件访问服务 — 统一管理资源 URL 生成策略（依赖 §17.2 补齐的 CosManager 方法）
 *
 * @author yzh
 * @since 2026/7/7
 */
@Service
@Slf4j
public class FileAccessService {

    @Resource
    private CosManager cosManager;

    @Resource
    private CosClientConfig cosClientConfig;

    @Value("${cos.cdn-host:}")
    private String cdnHost;   // 从配置读取，未配置时降级为 COS Host

    /**
     * 获取资源访问 URL
     * 公开资源 → CDN 加速 URL；私有资源 → 预签名 URL（2 小时有效期）
     *
     * @param storedUrl COS 完整存储 URL 或纯 object key（两种格式均兼容）
     * @param isPublic  是否为公开资源，须由服务端 ACL 判定（见 DocumentPreviewService.isDocumentPublic），
     *                  审核通过且 visibility=shared；禁止透传前端参数
     */
    public String getAccessUrl(String storedUrl, boolean isPublic) {
        if (StrUtil.isBlank(storedUrl)) return null;
        String cosKey = toCosKey(storedUrl);

        if (isPublic) {
            // 公开资源：固定拼接 CDN 域名
            String host = StrUtil.blankToDefault(cdnHost, cosClientConfig.getHost())
                    .replaceAll("/$", "");
            return host + "/" + StrUtil.removePrefix(cosKey, "/");
        }
        // 私有资源：预签名 URL，2 小时有效
        return cosManager.generatePresignedUrl(cosKey, Duration.ofHours(2));
    }

    /**
     * 获取文档 COS CI 预览 URL（dstType=html，可嵌入 iframe）
     * 统一走 COS 预签名 + CI 参数；CDN 直链通常不支持 ci-process
     */
    public String getDocPreviewUrl(String storedUrl) {
        if (StrUtil.isBlank(storedUrl)) return null;
        return cosManager.generateDocPreviewUrl(toCosKey(storedUrl));
    }

    /**
     * 获取文档预览 URL（更短有效期，30 分钟）
     */
    public String getPreviewUrl(String storedUrl) {
        if (StrUtil.isBlank(storedUrl)) return null;
        return cosManager.generatePresignedUrl(toCosKey(storedUrl), Duration.ofMinutes(30));
    }

    /**
     * 将存储的 URL 或 object key 统一解析为纯 object key
     * 兼容：完整 URL / 带协议 URL / 纯 key 三种格式
     * ⚠️ public 方法（供 Service 层复用），因为删除时也要拿到 cosKey
     */
    public String toCosKey(String storedUrl) {
        if (StrUtil.isBlank(storedUrl)) return storedUrl;
        // 去查询串（?ci-process=... 等参数不属于 key）
        int q = storedUrl.indexOf('?');
        String cleanUrl = q > 0 ? storedUrl.substring(0, q) : storedUrl;

        String cosHost = cosClientConfig.getHost().replaceAll("/$", "");
        String cdn = StrUtil.blankToDefault(cdnHost, "").replaceAll("/$", "");

        if (cleanUrl.startsWith(cosHost)) {
            return StrUtil.removePrefix(cleanUrl.substring(cosHost.length()), "/");
        }
        if (StrUtil.isNotBlank(cdn) && cleanUrl.startsWith(cdn)) {
            return StrUtil.removePrefix(cleanUrl.substring(cdn.length()), "/");
        }
        // 已经是纯 key 格式（不以 http 开头）
        if (!cleanUrl.startsWith("http")) {
            return StrUtil.removePrefix(cleanUrl, "/");
        }
        // 兜底：其他外部域名（不应该发生，打日志便于排查）
        log.warn("未识别的 URL 格式: {}", storedUrl);
        return cleanUrl;
    }
}