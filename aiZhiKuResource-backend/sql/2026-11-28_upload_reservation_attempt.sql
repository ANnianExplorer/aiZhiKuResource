-- 已有 resource_admission_request 的库一次性执行。新库使用 resource_admission.sql。
-- 执行前停止旧版本上传写入和预占清理任务，避免旧节点继续按旧状态规则写入。
ALTER TABLE `resource_admission_request`
    ADD COLUMN `attempt` BIGINT NOT NULL DEFAULT 1 COMMENT '执行版本，每次重新预占递增',
    ADD COLUMN `sharedSubmission` TINYINT(1) NULL COMMENT '公开申请意图，NULL 表示旧记录',
    MODIFY COLUMN `status` VARCHAR(16) NOT NULL COMMENT 'RESERVED/SETTLED/CLEANUP_PENDING/RELEASED',
    ADD KEY `idx_status_updated_at` (`status`, `updatedAt`);
