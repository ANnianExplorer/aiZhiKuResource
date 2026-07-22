package com.yzh.aizhikuresourcebackend.manager;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 视频源文件信息
 * ComposeSource 内部类（CosManager 不需要，分块方案用）
 *
 * @author yzh
 * @since  2026/7/21
 */
@Data
@AllArgsConstructor
public class ComposeSource {
    /**
     * 存储桶名称
     */
    private String bucket;

    /**
     * 源文件名称
     */
    private String key;
}