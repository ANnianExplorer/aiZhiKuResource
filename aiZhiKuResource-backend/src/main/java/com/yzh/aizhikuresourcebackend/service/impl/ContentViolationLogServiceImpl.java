package com.yzh.aizhikuresourcebackend.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.yzh.aizhikuresourcebackend.ai.audit.ContentSafetyScanExecutor;
import com.yzh.aizhikuresourcebackend.domain.entity.ContentViolationLog;
import com.yzh.aizhikuresourcebackend.mapper.ContentViolationLogMapper;
import com.yzh.aizhikuresourcebackend.service.ContentViolationLogService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * @author yzh
 * @description 针对表【content_violation_log(Layer 0 内容安全违规日志)】的数据库操作Service实现
 * @createDate 2026-08-05 17:17:54
 */
@Service
@Slf4j
public class ContentViolationLogServiceImpl extends ServiceImpl<ContentViolationLogMapper, ContentViolationLog>
        implements ContentViolationLogService {

    @Resource
    private ContentSafetyScanExecutor contentSafetyScanExecutor;

    /**
     * IMS 内容审核（薄壳：imsEnabled 门控与熔断保护统一在 ContentSafetyScanExecutor.executeScan 内）
     *
     * @param targetType picture / video (document 后续再完善)
     * @param targetId   资源 ID
     * @param mediaUrls  待扫描的媒体 URL 列表（图片 URL 或视频封面/关键帧 URL）
     * @param scanType   扫描类型：image / video_cover / video_frame
     */
    @Override
    @Async("contentSafetyExecutor")
    public void scanAsync(String targetType, Long targetId, List<String> mediaUrls, String scanType) {
        if (mediaUrls == null || mediaUrls.isEmpty()) return;
        contentSafetyScanExecutor.executeScan(targetType, targetId, mediaUrls, scanType);  // 跨 Bean → @CircuitBreaker 代理生效
    }
}




