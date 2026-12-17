package com.yzh.aizhikuresourcebackend.manager.upload.video;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class VideoFrameSamplerTest {
    @TempDir Path dir;

    private List<File> sample(String source) throws Exception {
        File input = dir.resolve("input.mkv").toFile();
        Process generator;
        try {
            generator = new ProcessBuilder("ffmpeg", "-nostdin", "-v", "error", "-f", "lavfi", "-i", source,
                    "-c:v", "ffv1", input.getAbsolutePath()).inheritIO().start();
        } catch (IOException unavailable) {
            assumeTrue(false, "本机 PATH 未配置 FFmpeg");
            throw unavailable;
        }
        assertEquals(0, generator.waitFor());
        return VideoFrameSampler.sample("ffmpeg", input, dir.toFile());
    }

    @Test
    void samplesAcrossTimelineWithTwelveFrameCap() throws Exception {
        List<File> frames = sample("testsrc2=size=160x120:rate=4:duration=135");
        assertEquals(12, frames.size());
        assertEquals("cover.jpg", frames.get(0).getName());
        assertEquals("audit_12.jpg", frames.get(11).getName());
        for (File frame : frames) assertNotNull(ImageIO.read(frame));
    }

    @Test
    void usesFirstFrameForSubsecondVideo() throws Exception {
        assertEquals(1, sample("color=red:size=96x64:rate=10:duration=0.4").size());
    }

    @Test
    void identicalFramesAreUploadedOnlyOnce() throws Exception {
        assertEquals(1, sample("color=blue:size=96x64:rate=5:duration=25").size());
    }

    @Test
    void threeDistinctSamplesForTwentyTwoSeconds() throws Exception {
        assertEquals(3, sample("testsrc2=size=160x120:rate=5:duration=22").size());
    }
}
