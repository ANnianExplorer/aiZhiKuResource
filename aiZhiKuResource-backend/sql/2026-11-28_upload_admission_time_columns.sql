-- 已有上传准入表且时间列仍为 createdAt、updatedAt 的库执行一次。
-- 本脚本要求请求表已含 attempt、sharedSubmission 和 idx_status_updated_at。
-- 停止旧版本上传与清理任务后执行。RENAME COLUMN 保留列类型、默认值及已有数据。
ALTER TABLE `resource_usage_daily`
    RENAME COLUMN `createdAt` TO `createTime`,
    RENAME COLUMN `updatedAt` TO `updateTime`;

ALTER TABLE `resource_admission_request`
    RENAME COLUMN `createdAt` TO `createTime`,
    RENAME COLUMN `updatedAt` TO `updateTime`,
    RENAME INDEX `idx_status_updated_at` TO `idx_status_update_time`;
