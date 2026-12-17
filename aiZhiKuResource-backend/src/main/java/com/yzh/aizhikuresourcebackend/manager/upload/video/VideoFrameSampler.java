package com.yzh.aizhikuresourcebackend.manager.upload.video;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/**
 * 在本次转码独占的目录中按播放时间采样，首张兼作展示封面。
 * @author yzh
 * @since 2026/8/9
 */
final class VideoFrameSampler {
    private static final int MAX_FRAMES = 12;

    private VideoFrameSampler() {}

    static List<File> sample(String ffmpeg, File input, File outputDir) throws IOException, InterruptedException {
        Path dir = outputDir.toPath();
        // 以绝对时间选取 1、11、21 ... 秒之后的第一帧，避免按帧号采样导致可变帧率视频偏移。
        run(ffmpeg, input, "setpts=PTS-STARTPTS,select='gte(t,1+10*selected_n)'",
                Integer.toString(MAX_FRAMES), dir.resolve("audit_%02d.jpg"));
        Path first = dir.resolve("audit_01.jpg");
        Path cover = dir.resolve("cover.jpg");
        if (Files.exists(first)) {
            Files.move(first, cover);
        } else {
            // 不足 1 秒的短片没有命中采样点，改取首帧。
            run(ffmpeg, input, "select='eq(n,0)'", "1", cover);
        }
        if (!Files.isRegularFile(cover) || Files.size(cover) == 0) {
            throw new IOException("无法提取有效视频审核帧");
        }

        List<File> frames = new ArrayList<>();
        frames.add(cover.toFile());
        for (int i = 2; i <= MAX_FRAMES; i++) {
            Path frame = dir.resolve(String.format(Locale.ROOT, "audit_%02d.jpg", i));
            if (!Files.exists(frame)) break;
            if (Files.size(frame) == 0) throw new IOException("审核帧文件为空");
            boolean duplicate = false;
            for (File saved : frames) {
                if (Files.mismatch(saved.toPath(), frame) == -1) {
                    duplicate = true;
                    break;
                }
            }
            if (duplicate) Files.delete(frame);
            else frames.add(frame.toFile());
        }
        return frames;
    }

    private static void run(String ffmpeg, File input, String filter, String limit, Path output)
            throws IOException, InterruptedException {
        Process process = new ProcessBuilder(ffmpeg, "-nostdin", "-v", "error", "-i", input.getAbsolutePath(),
                "-vf", filter, "-vsync", "vfr", "-frames:v", limit, output.toString())
                .redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start();
        try {
            if (!process.waitFor(90, TimeUnit.SECONDS)) throw new IOException("视频抽帧超时");
            if (process.exitValue() != 0) throw new IOException("视频抽帧失败，退出码 " + process.exitValue());
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }
}
