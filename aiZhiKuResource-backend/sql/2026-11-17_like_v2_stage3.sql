-- =============================================================================
-- 2026-11-17 点赞 Stage 3：计数排水幂等批次表（MySQL 8.0）
--
-- 作用：排水任务把 Redis delta 写入 resource_like_count 时，先在同一个 DB
--       事务里 INSERT IGNORE 本表。若进程在“DB 已提交、WAL 未删”之间崩溃，
--       下一轮重放会因 batchId 唯一键冲突跳过，避免同一批 delta 被应用两次。
--
-- 约定：
--   1. 列名全部 camelCase，与 mybatis-plus.map-underscore-to-camel-case=false 对齐。
--   2. 保留期（默认 7 天）必须大于 WAL TTL（默认 24 小时）。
--   3. 仅允许在已确认的测试库/业务库执行；执行前先备份。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `like_count_applied_batch` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT,
  `batchId`    CHAR(36)    CHARACTER SET ascii COLLATE ascii_bin NOT NULL COMMENT '排水批次 UUID',
  `itemCount`  INT         NOT NULL DEFAULT 0 COMMENT '本批资源数',
  `createTime` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_like_count_batch` (`batchId`),
  KEY `idx_like_count_batch_create_time` (`createTime`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='点赞计数排水幂等批次';
