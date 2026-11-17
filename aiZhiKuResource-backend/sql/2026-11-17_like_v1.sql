-- =============================================================================
-- 2026-11-17 点赞版本化基线（MySQL 8.0）
--
-- 目标：为“显式目标状态 + 请求幂等 + 版本冲突 + 终态回执 + 计数检查点”
--       提供持久化基础；关系事实源仍是 resource_interaction，
--       本文件只新增状态墓碑、命令回执、计数检查点三张表。
--
-- 约定：
--   1. 列名全部 camelCase，与 mybatis-plus.map-underscore-to-camel-case=false 对齐。
--   2. 仅允许在已确认的测试库/业务库执行；生产库必须先备份并走变更评审。
--   3. 回填只统计 interactionType='like'，收藏不进入 resource_like_count。
-- =============================================================================

CREATE TABLE IF NOT EXISTS `like_relation_state` (
  `id`         BIGINT       NOT NULL AUTO_INCREMENT,
  `targetType` VARCHAR(32)  NOT NULL,
  `targetId`   BIGINT       NOT NULL,
  `userId`     BIGINT       NOT NULL,
  `liked`      TINYINT      NOT NULL DEFAULT 0 COMMENT '0=未点赞,1=已点赞',
  `version`    BIGINT       NOT NULL DEFAULT 0 COMMENT '关系版本；取消也保留墓碑',
  `updateTime` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_like_state` (`targetType`,`targetId`,`userId`),
  KEY `idx_like_state_user` (`userId`,`targetType`,`targetId`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='点赞关系版本与取消墓碑';

CREATE TABLE IF NOT EXISTS `like_command_receipt` (
  `id`              BIGINT      NOT NULL AUTO_INCREMENT,
  `userId`          BIGINT      NOT NULL,
  `requestId`       CHAR(36)    CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `payloadHash`     CHAR(64)    CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `targetType`      VARCHAR(32) NOT NULL,
  `targetId`        BIGINT      NOT NULL,
  `desiredState`    TINYINT     NOT NULL COMMENT '0=取消,1=点赞',
  `expectedVersion` BIGINT      NOT NULL,
  `outcome`         VARCHAR(16) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  `resultVersion`   BIGINT      NULL,
  `resultLiked`     TINYINT     NULL,
  `changed`         TINYINT     NOT NULL DEFAULT 0,
  `createTime`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updateTime`      DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_receipt_user_request` (`userId`,`requestId`),
  KEY `idx_receipt_target` (`targetType`,`targetId`,`userId`),
  CONSTRAINT `chk_receipt_outcome`
    CHECK (`outcome` IN ('PROCESSING','ACCEPTED','UNKNOWN','APPLIED','CONFLICT','REJECTED','KEY_REUSED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='点赞命令幂等回执';

CREATE TABLE IF NOT EXISTS `resource_like_count` (
  `id`         BIGINT      NOT NULL AUTO_INCREMENT,
  `targetType` VARCHAR(32) NOT NULL,
  `targetId`   BIGINT      NOT NULL,
  `likeCount`  BIGINT      NOT NULL DEFAULT 0,
  `updateTime` DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_like_count` (`targetType`,`targetId`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci
  COMMENT='点赞计数检查点；可从 resource_interaction 重建';

-- 历史数据回填：只回填 like；收藏不进入本表。
-- 可重复执行：ON DUPLICATE KEY UPDATE 让 likeCount 以关系表 COUNT 为准。
INSERT INTO `resource_like_count` (`targetType`,`targetId`,`likeCount`)
SELECT `targetType`,`targetId`,COUNT(*)
FROM `resource_interaction`
WHERE `interactionType` = 'like'
GROUP BY `targetType`,`targetId`
ON DUPLICATE KEY UPDATE `likeCount` = VALUES(`likeCount`);
