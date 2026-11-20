package com.yzh.aizhikuresourcebackend.manager.upload;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 事务预占结果。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Data
@AllArgsConstructor
public class UploadReserveOutcome {

    private UploadRequestRecord record;

    /** true = 本次调用新建预占；false = 已存在相同 userId + requestId。 */
    private boolean created;
}
