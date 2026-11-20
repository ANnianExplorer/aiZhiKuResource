package com.yzh.aizhikuresourcebackend.manager.upload;

import org.springframework.web.multipart.MultipartFile;

/**
 * 视频时长探测（预占前核实时长，超时/异常一律退回）。
 *
 * @author yzh
 * @since 2026/11/20
 */
public interface VideoDurationProber {

    /**
     * @param file 视频文件
     * @return 时长（秒，向上取整）
     */
    Long probeSeconds(MultipartFile file);
}
