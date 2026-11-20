package com.yzh.aizhikuresourcebackend.manager.upload;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * 带上限的流式复制：URL 导入在请求长度未知时也不能无限读入。
 *
 * <p>最多读取 {@code maxBytes + 1} 字节：多出的 1 字节只用于判断超限，
 * 不写出到目标流。调用方根据 {@link CopyResult#exceeded()} 决定是否退回。
 *
 * @author yzh
 * @since 2026/11/20
 */
public final class UploadBoundedStreams {

    private static final int BUFFER_SIZE = 8192;

    private UploadBoundedStreams() {
    }

    public static CopyResult copy(InputStream inputStream, OutputStream outputStream, long maxBytes) throws IOException {
        if (maxBytes < 0) {
            throw new IllegalArgumentException("maxBytes must not be negative");
        }
        long readLimit = maxBytes == Long.MAX_VALUE ? Long.MAX_VALUE : maxBytes + 1;
        byte[] buffer = new byte[BUFFER_SIZE];
        long totalRead = 0L;
        while (totalRead < readLimit) {
            int toRead = (int) Math.min(buffer.length, readLimit - totalRead);
            int read = inputStream.read(buffer, 0, toRead);
            if (read == -1) {
                break;
            }
            long writable = Math.max(0L, Math.min(read, maxBytes - totalRead));
            if (writable > 0) {
                outputStream.write(buffer, 0, (int) writable);
            }
            totalRead += read;
        }
        return new CopyResult(totalRead, totalRead > maxBytes);
    }

    /**
     * @param bytesRead 实际从输入流读出的字节数（超限时含探测用的 1 字节）
     * @param exceeded  是否超过上限
     */
    public record CopyResult(long bytesRead, boolean exceeded) {
    }
}
