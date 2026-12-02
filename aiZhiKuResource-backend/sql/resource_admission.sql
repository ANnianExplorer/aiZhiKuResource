-- 上传日用量表
CREATE TABLE IF NOT EXISTS `resource_usage_daily`
(
    `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
    `usageDate`    DATE         NOT NULL COMMENT '北京时间自然日（预占时固定，跨午夜按预占当天结算）',
    `dimension`    VARCHAR(32)  NOT NULL COMMENT '用量维度：USER_COUNT/SITE_BYTES/SITE_COUNT',
    `subject`      VARCHAR(64)  NOT NULL COMMENT '主体：用户 ID 或 SITE',
    `resourceType` VARCHAR(32)  NOT NULL COMMENT '资源类型：picture/document/video/all',
    `usedCount`    BIGINT       NOT NULL DEFAULT 0 COMMENT '已用次数（份数/申请数）',
    `usedBytes`    BIGINT       NOT NULL DEFAULT 0 COMMENT '已用字节',
    `createTime`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updateTime`    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY `uk_usage_daily` (`usageDate`, `dimension`, `subject`, `resourceType`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='上传日用量表';

-- 上传准入请求表
CREATE TABLE IF NOT EXISTS `resource_admission_request`
(
    `id`                BIGINT AUTO_INCREMENT PRIMARY KEY,
    `userId`            BIGINT       NOT NULL COMMENT '用户 ID',
    `requestId`         VARCHAR(128) NOT NULL COMMENT '前端一次操作一个请求 ID（批量逐项派生子 ID）',
    `resourceType`      VARCHAR(32)  NOT NULL COMMENT 'picture/document/video',
    `operation`         VARCHAR(32)  NOT NULL COMMENT 'FILE/URL/BATCH_ITEM/REPLACE/EDIT_TO_SHARED/CREDENTIAL',
    `targetId`          BIGINT       NULL COMMENT '替换/编辑的目标资源 ID',
    `spaceId`           BIGINT       NULL COMMENT '空间 ID（公共库为 NULL）',
    `fingerprint`       VARCHAR(128) NOT NULL COMMENT '文件内容或 URL 文本的 SHA-256',
    `attempt`           BIGINT       NOT NULL DEFAULT 1 COMMENT '执行版本，每次重新预占递增',
    `sharedSubmission`  TINYINT(1)   NULL COMMENT '公开申请意图，NULL 表示旧记录',
    `status`            VARCHAR(16)  NOT NULL COMMENT 'RESERVED/SETTLED/CLEANUP_PENDING/RELEASED',
    `reservedBytes`     BIGINT       NOT NULL DEFAULT 0 COMMENT '预占字节（URL 导入按单张上限预占）',
    `actualBytes`       BIGINT       NOT NULL DEFAULT 0 COMMENT '结算实际字节',
    `resourceId`        BIGINT       NULL COMMENT '落库成功后的资源 ID',
    `objectKey`         VARCHAR(512) NULL COMMENT '本次执行的 COS 前缀；旧数据保存单个对象键',
    `usageDate`         DATE         NOT NULL COMMENT '预占时固定的北京自然日',
    `userCountReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了个人日份数',
    `siteBytesReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了全站字节',
    `siteCountReserved` TINYINT(1)   NOT NULL DEFAULT 0 COMMENT '是否扣了全站公开申请数',
    `failReason`        VARCHAR(255) NULL COMMENT '释放原因（便于对账）',
    `createTime`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `updateTime`         DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    UNIQUE KEY `uk_user_request` (`userId`, `requestId`),
    KEY `idx_status_usage_date` (`status`, `usageDate`),
    KEY `idx_status_update_time` (`status`, `updateTime`),
    KEY `idx_resource` (`resourceId`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='上传准入请求表';

-- COS 清理由定时任务在取得过期预占后执行，失败保留 CLEANUP_PENDING。
-- 已删除资源不返还当天份数。日用量表按 usageDate 归档。
