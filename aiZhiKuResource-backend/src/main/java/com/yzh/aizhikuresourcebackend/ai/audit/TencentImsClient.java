package com.yzh.aizhikuresourcebackend.ai.audit;

import com.tencentcloudapi.common.Credential;
import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.tencentcloudapi.common.profile.ClientProfile;
import com.tencentcloudapi.common.profile.HttpProfile;
import com.tencentcloudapi.ims.v20201229.ImsClient;
import com.tencentcloudapi.ims.v20201229.models.ImageModerationRequest;
import com.tencentcloudapi.ims.v20201229.models.ImageModerationResponse;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 腾讯云天御内容安全 IMS 薄封装（调研确认版：API v20201229，专用模块 tencentcloud-sdk-java-ims）
 * <p>
 * 主通道：图片审核（ImageModeration 同步接口）。视频帧/封面逐帧调用。
 * ⚠️ ImsClient 不支持多线程共享 —— 每次调用新建实例（同步接口 QPS 100/秒，够用）。
 * 失败抛异常，由调用方（ImageModerateTool）触发降级/熔断。
 *
 * @author yzh
 * @since 2026/8/5
 */
@Component
@Slf4j
public class TencentImsClient {

    @Value("${aizhiku.ai.ims.secret-id:}")
    private String secretId;

    @Value("${aizhiku.ai.ims.secret-key:}")
    private String secretKey;

    @Value("${aizhiku.ai.ims.region:}")
    private String region;

    /**
     * 图片审核：返回 IMS 结果（label/score/建议）。TencentCloudSDKException 为受检异常，上抛由降级层处理
     *
     * @param url 图片 URL
     * @return ImsResult
     */
    public ImsResult checkImage(String url) throws TencentCloudSDKException {

        // 1. 创建 ImsClient，每次调用新建实例（官方说明不支持多线程共享）
        Credential cred = new Credential(secretId, secretKey);

        // 2. 创建 ClientProfile，设置请求参数
        HttpProfile httpProfile = new HttpProfile();
        httpProfile.setEndpoint("ims.tencentcloudapi.com");
        httpProfile.setConnTimeout(3000);    // 连接超时 3s
        httpProfile.setReadTimeout(5000);    // 读超时 5s（IMS 单图审核通常 <2s）

        // 3. 创建 ClientProfile，设置 HttpProfile
        ClientProfile clientProfile = new ClientProfile();
        clientProfile.setHttpProfile(httpProfile);

        // 4. 线程安全：每次调用新建 ImsClient（官方说明不支持多线程共享）
        ImsClient client = new ImsClient(cred, region, clientProfile);

        // 5. 创建 ImageModerationRequest，用于设置图片 URL
        ImageModerationRequest req = new ImageModerationRequest();
        req.setFileUrl(url);            // 与 setFileContent(Base64) 二选一必填

        // 6. 发送请求，调用 ImageModeration 接口，获取响应
        ImageModerationResponse resp = client.ImageModeration(req);

        // 7. 解析响应，封装为 ImsResult 对象
        ImsResult result = new ImsResult();
        result.setSuggestion(resp.getSuggestion());   // Pass / Review / Block
        result.setLabel(resp.getLabel());             // Normal / Porn / Abuse / Ad 等
        // ⚠️ 审查修正：getScore() 返回 Long，可能为 null，需兜底（null / 100d 会 NPE）
        Long score = resp.getScore();
        result.setScore(score != null ? score / 100d : 0d);   // 0-100 → 0~1
        result.setSubLabel(resp.getSubLabel());
        result.setRequestId(resp.getRequestId());   // resp 是 ImageModerationResponse

        log.info("腾讯云天御内容安全 IMS 检测结果：{}", result);
        // 8. 返回结果
        return result;
    }

    /**
     * 视频帧审核：与 checkImage 同语义（逐帧调用）
     */
    public ImsResult checkFrame(String url) throws TencentCloudSDKException {
        return checkImage(url);
    }

    /**
     * 审核结果
     */
    @Data
    public static class ImsResult {
        private String suggestion;   // Pass / Review / Block
        private String label;        // 违规标签
        private String subLabel;     // 子标签明细
        private Double score;        // 0~1
        private String requestId;   // 腾讯云请求 ID（用于排查问题）
    }
}