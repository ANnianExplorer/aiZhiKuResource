-- =============================================================
-- 上传额度准入（任务 1：把上传费用挡在文件处理前）
-- 执行顺序：本文件可在应用启动前独立执行；均为新增表，不改存量表。
-- 约定：全表列为 camelCase；日期边界固定为 Asia/Shanghai 自然日。
-- =============================================================

-- -------------------------------------------------------------
-- 日用量：日期 + 维度 + 主体 + 资源类型 唯一
--   USER_COUNT  subject=用户ID      resourceType=picture/document/video
--   SITE_BYTES  subject=SITE        resourceType=all
--   SITE_COUNT  subject=SITE        resourceType=document/video（公开申请数）
-- 硬日额度使用 MySQL 事务内的条件 UPDATE 扣减，Redis 重启不会重置上限。
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `resource_usage_daily`
(
    `id`           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `usageDate`    DATE         NOT NULL COMMENT '北京时间自然日（预占时固定，跨午夜按预占当天结算）',
    `dimension`    VARCHAR(32)  NOT NULL COMMENT '用量维度：USER_COUNT/SITE_BYTES/SITE_COUNT',
    `subject`      VARCHAR(64)  NOT NULL COMMENT '主体：用户 ID 或 SITE',
    `resourceType` VARCHAR(32)  NOT NULL COMMENT '资源类型：picture/document/video/all',
    `usedCount`    BIGINT       NOT NULL DEFAULT 0 COMMENT '已用次数（份数/申请数）',
    `usedBytes`    BIGINT       NOT NULL DEFAULT 0 COMMENT '已用字节',
    `createdAt`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updatedAt`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_usage_daily` (`usageDate`, `dimension`, `subject`, `resourceType`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='上传额度日用量（事务预占，防止 Redis 重启重置硬上限）';

-- -------------------------------------------------------------
-- 请求记录：用户 + 操作 ID 唯一
--   同一 ID 重试只能绑定原目标、操作类型与文件指纹；
--   status: RESERVED（已预占）/ SETTLED（已落库）/ RELEASED（明确失败已释放）
--   objectKey 用于超时预占重试时清理上一轮孤儿 COS 对象。
-- -------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `resource_admission_request`
(
    `id`                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `userId`            BIGINT       NOT NULL COMMENT '用户 ID',
    `requestId`         VARCHAR(128) NOT NULL COMMENT '前端一次操作一个请求 ID（批量逐项派生子 ID）',
    `resourceType`      VARCHAR(32)  NOT NULL COMMENT 'picture/document/video',
    `operation`         VARCHAR(32)  NOT NULL COMMENT 'FILE/URL/BATCH_ITEM/REPLACE/EDIT_TO_SHARED/CREDENTIAL',
    `targetId`          BIGINT       NULL COMMENT '替换/编辑的目标资源 ID',
    `spaceId`           BIGINT       NULL COMMENT '空间 ID（公共库为 NULL）',
    `fingerprint`       VARCHAR(128) NOT NULL COMMENT '文件内容或 URL 文本的 SHA-256',
    `status`            VARCHAR(16)  NOT NULL COMMENT 'RESERVED/SETTLED/RELEASED',
    `reservedBytes`     BIGINT       NOT NULL DEFAULT 0 COMMENT '预占字节（URL 导入按单张上限预占）',
    `actualBytes`       BIGINT       NOT NULL DEFAULT 0 COMMENT '结算实际字节',
    `resourceId`        BIGINT       NULL COMMENT '落库成功后的资源 ID',
    `objectKey`         VARCHAR(512) NULL COMMENT '已写入的 COS key（超时预占清理用）',
    `usageDate`         DATE         NOT NULL COMMENT '预占时固定的北京自然日',
    `userCountReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了个人日份数',
    `siteBytesReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了全站字节',
    `siteCountReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了全站公开申请数',
    `failReason`        VARCHAR(255) NULL COMMENT '释放原因（便于对账）',
    `createdAt`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updatedAt`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_user_request` (`userId`, `requestId`),
    KEY `idx_status_usage_date` (`status`, `usageDate`),
    KEY `idx_resource` (`resourceId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='上传请求记录（幂等绑定 + 预占/结算/释放状态机）';

-- 对账提示（非自动执行）：
--   1) 超过 upload-admission.stale-reservation-seconds 仍为 RESERVED 的记录，
--      说明上一次请求在 COS 写入与 DB 落库之间中断；同一请求 ID 重试时
--      会清理 objectKey 并重新预占。
--   2) 已删除资源不返还当天份数（业务规则）。
--   3) resource_usage_daily 可按 usageDate 保留 90 天后归档删除。
