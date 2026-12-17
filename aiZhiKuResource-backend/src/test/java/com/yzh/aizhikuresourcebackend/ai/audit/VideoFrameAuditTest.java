package com.yzh.aizhikuresourcebackend.ai.audit;

import com.yzh.aizhikuresourcebackend.ai.audit.model.AuditContext;
import com.yzh.aizhikuresourcebackend.ai.audit.tool.ImageModerateTool;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class VideoFrameAuditTest {
    private final FileAccessService access = new FileAccessService() {
        @Override
        public String resolveAccessUrl(String key, boolean isPublic) {
            return (isPublic ? "cdn/" : "signed/") + key;
        }
    };

    @Test
    void rebuildsOnlyOwnFramesWithFreshUrlsAndNoDuplicateCover() {
        Video video = new Video();
        video.setId(42L);
        video.setThumbnailUrl("video/hls/42/cover.jpg");
        assertEquals(List.of("signed/video/hls/42/cover.jpg"), access.resolveVideoFrames(video, null, false));
        video.setMetadata("""
                {"codec":"h264","auditFrameKeys":["video/hls/42/cover.jpg","video/hls/42/audit_02.jpg",
                "video/hls/41/audit_03.jpg","video/hls/42/../other.jpg","https://example.org/foreign.jpg"]}
                """);
        List<String> frames = access.resolveVideoFrames(video, null, false);
        assertEquals(List.of("signed/video/hls/42/cover.jpg", "signed/video/hls/42/audit_02.jpg"), frames);
        assertEquals(frames, access.resolveVideoFrames(video,
                List.of("video/hls/42/cover.jpg", "video/hls/42/audit_02.jpg"), false));
        AuditContext context = new AuditContext();
        context.setExtraFrameUrls(frames);
        String prompt = MultiAgentAuditOrchestrator.buildSafetyPrompt(context, "审核");
        assertTrue(prompt.contains("check_video_frames"));
        assertTrue(prompt.contains(frames.get(1)));
    }

    @Test
    void stopsAtFirstBlockAndNeverPassesIncompleteBatch() throws Exception {
        TencentImsClient ims = mock(TencentImsClient.class);
        ImageModerateTool tool = new ImageModerateTool();
        ReflectionTestUtils.setField(tool, "imsClient", ims);
        when(ims.checkImage("ok")).thenReturn(result("Pass"));
        when(ims.checkImage("error")).thenThrow(new IllegalStateException());
        when(ims.checkImage("risk")).thenReturn(result("Review"));
        when(ims.checkImage("stop")).thenReturn(result("Block"));
        assertTrue(tool.checkVideoFrames(List.of()).contains("Review"));
        assertTrue(tool.checkVideoFrames(List.of("ok", "error")).contains("Review"));
        assertTrue(tool.checkVideoFrames(List.of("ok", "risk", "stop", "later")).contains("Block"));
        verify(ims, never()).checkImage("later");
    }

    private TencentImsClient.ImsResult result(String suggestion) {
        var result = new TencentImsClient.ImsResult();
        result.setSuggestion(suggestion);
        return result;
    }
}
