-- =============================================================================
-- Phase B1：回执作为计数事件 outbox
--
-- 关系、版本和回执在同一事务提交；changed=true 且事务内未写检查点的 APPLIED
-- 回执把 countPending 置 1，由 LikeCountBatchApplier 批量应用到
-- resource_like_count。有效计数 = 检查点 + countPending 的带符号总和。
--
-- 可重复执行性：本迁移按一次性 ALTER 编写；重复执行前请先确认列/索引已存在。
-- MySQL 8.0.36 支持 CHECK 约束与 SKIP LOCKED。
-- =============================================================================

ALTER TABLE `like_command_receipt`
  ADD COLUMN `countPending` TINYINT NOT NULL DEFAULT 0
    COMMENT '1=待批量应用到 resource_like_count',
  ADD KEY `idx_receipt_count_pending` (`countPending`, `id`),
  ADD KEY `idx_receipt_target_pending` (`targetType`, `targetId`, `countPending`),
  ADD CONSTRAINT `chk_receipt_count_pending`
    CHECK (`countPending` = 0
      OR (`countPending` = 1
        AND `outcome` = 'APPLIED'
        AND `changed` = 1
        AND `desiredState` IN (0, 1)));
