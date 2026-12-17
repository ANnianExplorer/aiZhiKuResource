package com.yzh.aizhikuresourcebackend.manager.upload.video;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.yzh.aizhikuresourcebackend.domain.entity.Video;
import com.yzh.aizhikuresourcebackend.domain.enums.TranscodeStatusEnum;
import com.yzh.aizhikuresourcebackend.domain.event.VideoTranscodeCompletedEvent;
import com.yzh.aizhikuresourcebackend.manager.CosManager;
import com.yzh.aizhikuresourcebackend.manager.upload.FileAccessService;
import com.yzh.aizhikuresourcebackend.mapper.VideoMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionalEventListenerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

class FfmpegVideoProcessingStrategyTest {

    private static final String SOURCE_KEY = "upload/video.mp4";

    @TempDir
    Path tempDir;

    private final VideoMapper videoMapper = mock(VideoMapper.class);
    private final CosManager cosManager = mock(CosManager.class);
    private final DataSource dataSource = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
    private final AuditListener auditListener = new AuditListener();
    private final Video video = new Video();
    private boolean produceFrames = true;

    @BeforeEach
    void setUp() throws Exception {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Video.class);
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.getAutoCommit()).thenReturn(true);
        when(cosManager.downloadToFile(SOURCE_KEY))
                .thenReturn(Files.createFile(tempDir.resolve("input.mp4")).toFile());
        video.setId(42L);
        video.setUrl(SOURCE_KEY);
        when(videoMapper.update(isNull(), any())).thenReturn(1);
    }

    @Test
    void auditRunsAfterCompletionCommitAndThenSourceIsDeleted() throws Exception {
        ArgumentCaptor<LambdaUpdateWrapper<Video>> update = ArgumentCaptor.captor();
        doNothing().doAnswer(invocation -> {
            assertNull(auditListener.completed);
            verify(videoMapper, times(2)).update(isNull(), update.capture());
            assertTrue(update.getValue().getParamNameValuePairs().containsValue(TranscodeStatusEnum.COMPLETED.getValue()));
            assertTrue(update.getValue().getParamNameValuePairs().containsValue("video/hls/42/index.m3u8"));
            assertTrue(update.getValue().getSqlSet().contains("$.auditFrameKeys"));
            assertTrue(update.getValue().getParamNameValuePairs().containsValue(
                    "[\"video/hls/42/cover.jpg\",\"video/hls/42/audit_02.jpg\"]"));
            return null;
        }).when(connection).commit();
        doAnswer(invocation -> {
            verify(connection, times(2)).commit();
            assertEquals("video/hls/42/index.m3u8", auditListener.completed.getHlsUrl());
            return null;
        }).when(cosManager).deleteObjectAsync(SOURCE_KEY);

        runTranscode(false);

        assertEquals("video/hls/42/cover.jpg", auditListener.completed.getCoverUrl());
        assertEquals(List.of("video/hls/42/cover.jpg", "video/hls/42/audit_02.jpg"),
                auditListener.completed.getKeyFrameUrls());
        verify(cosManager).deleteObjectAsync(SOURCE_KEY);
    }

    @Test
    void noUsableFrameKeepsSourceForRetryAndDoesNotPublish() throws Exception {
        produceFrames = false;
        runTranscode(false);

        assertNull(auditListener.completed);
        assertEquals(TranscodeStatusEnum.PENDING.getValue(), video.getTranscodeStatus());
        assertEquals(1, video.getRetryCount());
        verify(cosManager, never()).deleteObjectAsync(SOURCE_KEY);
    }

    @Test
    void unknownRowDoesNotTriggerAuditOrDeleteSource() throws Exception {
        when(videoMapper.update(isNull(), any())).thenReturn(1, 0, 0);

        runTranscode(false);

        verify(connection).rollback();
        assertNull(auditListener.completed);
        verify(cosManager, never()).deleteObjectAsync(SOURCE_KEY);
    }

    @Test
    void failedCommitDoesNotTriggerAuditOrDeleteSource() throws Exception {
        doNothing().doThrow(new SQLException("commit failed")).doNothing().when(connection).commit();

        runTranscode(false);

        verify(connection, times(3)).commit();
        assertNull(auditListener.completed);
        verify(cosManager, never()).deleteObjectAsync(SOURCE_KEY);
    }

    @Test
    void callerRunsInUploadAfterCommitUsesIndependentCompletionTransaction() throws Exception {
        Connection workerConnection = mock(Connection.class);
        when(workerConnection.getAutoCommit()).thenReturn(true);
        when(dataSource.getConnection()).thenReturn(connection, workerConnection);
        doAnswer(invocation -> {
            assertNull(auditListener.completed);
            return null;
        }).when(workerConnection).commit();

        runTranscode(true);

        verify(workerConnection, times(2)).commit();
        assertEquals(42L, auditListener.completed.getVideoId());
    }

    @Test
    void unclaimedVideoDoesNotRunFfmpegOrTriggerAudit() throws Exception {
        when(videoMapper.update(isNull(), any())).thenReturn(0);

        runTranscode(false);

        assertNull(auditListener.completed);
        verify(cosManager, never()).downloadToFile(SOURCE_KEY);
    }

    private void runTranscode(boolean fromUploadCommit) throws Exception {
        try (var context = new AnnotationConfigApplicationContext();
             var builders = mockConstruction(ProcessBuilder.class, withSettings().defaultAnswer(RETURNS_SELF),
                     (builder, ignored) -> {
                         Process process = mock(Process.class);
                         when(process.getInputStream())
                                 .thenReturn(new ByteArrayInputStream("{}".getBytes(StandardCharsets.UTF_8)));
                         when(process.waitFor(90, TimeUnit.SECONDS)).thenReturn(true);
                         String[] command = (String[]) ignored.arguments().get(0);
                         when(builder.start()).thenAnswer(invocation -> {
                             String output = command[command.length - 1];
                             if (output.endsWith("index.m3u8")) Files.writeString(Path.of(output), "#EXTM3U");
                             if (produceFrames && output.endsWith("audit_%02d.jpg")) {
                                 Files.writeString(Path.of(output.formatted(1)), "cover");
                                 Files.writeString(Path.of(output.formatted(2)), "next");
                                 Files.writeString(Path.of(output.formatted(3)), "cover");
                             }
                             return process;
                         });
                     })) {
            context.registerBean(DataSourceTransactionManager.class, () -> transactionManager);
            context.registerBean(TransactionalEventListenerFactory.class);
            context.registerBean(AuditListener.class, () -> auditListener);
            context.registerBean(FfmpegVideoProcessingStrategy.class, () ->
                    new FfmpegVideoProcessingStrategy("./ffmpeg", "", Runnable::run, cosManager, videoMapper,
                            mock(FileAccessService.class)));
            context.refresh();
            var strategy = context.getBean(FfmpegVideoProcessingStrategy.class);
            if (fromUploadCommit) {
                new TransactionTemplate(transactionManager).executeWithoutResult(status ->
                        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                            @Override
                            public void afterCommit() {
                                strategy.triggerTranscode(video);
                            }
                        }));
            } else {
                strategy.triggerTranscode(video);
            }
        }
    }

    static class AuditListener {
        VideoTranscodeCompletedEvent completed;

        @TransactionalEventListener
        public void onCompleted(VideoTranscodeCompletedEvent event) {
            completed = event;
        }
    }
}
