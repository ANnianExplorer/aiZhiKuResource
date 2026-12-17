package com.yzh.aizhikuresourcebackend.ai.audit.tool;

import com.tencentcloudapi.common.exception.TencentCloudSDKException;
import com.yzh.aizhikuresourcebackend.ai.audit.TencentImsClient;
import com.yzh.aizhikuresourcebackend.utils.JsonUtils;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.net.URISyntaxException;
import java.util.List;
import java.util.Map;

import static com.yzh.aizhikuresourcebackend.ai.audit.ContentSafetyScanExecutor.severity;

/**
 * 内容安全工具：图片/视频帧审核（IMS 主通道，熔断时降级 qwen-vl 由 VisioModerateTool 处理）
 * ⚠️ 审查修正：删除了 build()/MethodToolCallbackProvider——Agent 配置改用 .methodTools(this) 注册
 *
 * @author yzh
 * @since 2026/8/5
 */
@Component
@Slf4j
public class ImageModerateTool {

    @Resource
    private TencentImsClient imsClient;

    @Resource
    private VisioModerateTool visioModerateTool;

    /**
     * 检测图片/视频帧是否含 NSFW、广告、暴恐等违规内容
     *
     * @param imageUrl 图片或视频帧的 URL
     * @return suggestion/score/label
     */
    @Tool(description = "检测图片/视频帧是否含 NSFW、广告、暴恐等违规内容，返回 suggestion/score/label")
    @CircuitBreaker(name = "ims", fallbackMethod = "moderateByVision")
    public String checkImageContent(@ToolParam(description = "图片或视频帧的 URL") String imageUrl) throws TencentCloudSDKException {

        TencentImsClient.ImsResult r = imsClient.checkImage(imageUrl);

        // 改用项目已有的 JsonUtils 替代原有的手工拼 JSON，label/suggestion 含引号反斜杠即非法
        return JsonUtils.toJson(Map.of(
                "suggestion", r.getSuggestion(),
                "score", r.getScore(),
                "label", r.getLabel()));
    }

    @Tool(name = "check_video_frames", description = "批量检测视频帧，返回汇总的最严重结果，检测不完整时返回 Review")
    public String checkVideoFrames(@ToolParam(description = "视频帧 URL 列表") List<String> frameUrls) {
        if (frameUrls == null || frameUrls.isEmpty() || frameUrls.size() > 12) {
            return "{\"suggestion\":\"Review\",\"score\":0,\"label\":\"InvalidFrameCount\"}";
        }
        TencentImsClient.ImsResult worst = null;
        boolean incomplete = false;
        for (String url : frameUrls) {
            try {
                TencentImsClient.ImsResult r = imsClient.checkImage(url);
                if (worst == null || severity(r.getSuggestion()) > severity(worst.getSuggestion())) worst = r;
                if ("Block".equalsIgnoreCase(r.getSuggestion())) break;   // Block 提前退出
            } catch (Exception e) {
                incomplete = true;
                log.warn("[Audit] 视频帧检测异常: {}", e.getClass().getSimpleName());
            }
        }
        return worst == null || (incomplete && severity(worst.getSuggestion()) < 1)
                ? "{\"suggestion\":\"Review\",\"score\":0,\"label\":\"IncompleteFrames\"}"
                : JsonUtils.toJson(worst);
    }

    /**
     * 熔断/失败降级：qwen-vl 视觉审核
     */
    public String moderateByVision(String imageUrl, Throwable t) throws URISyntaxException {
        log.warn("[Audit] IMS 不可用，降级 qwen-vl: {}", t.getMessage());
        return visioModerateTool.checkImageContent(imageUrl);
    }
}
