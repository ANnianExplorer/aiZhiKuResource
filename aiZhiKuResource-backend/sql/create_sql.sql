/*create database ai_zhiku;
use ai_zhiku;*/
-- 用户表
create table if not exists user
(
    id           bigint auto_increment comment 'id' primary key,
    userAccount  varchar(256)                           not null comment '账号',
    userPassword varchar(512)                           not null comment '密码',
    userName     varchar(256)                           null comment '用户昵称',
    userAvatar   varchar(1024)                          null comment '用户头像',
    userProfile  varchar(512)                           null comment '用户简介',
    userRole     varchar(256) default 'user'            not null comment '用户角色：user/admin',
    editTime     datetime     default CURRENT_TIMESTAMP not null comment '编辑时间',
    createTime   datetime     default CURRENT_TIMESTAMP not null comment '创建时间',
    updateTime   datetime     default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    isDelete     tinyint      default 0                 not null comment '是否删除',
    UNIQUE KEY uk_userAccount (userAccount),
    INDEX idx_userName (userName)
) comment '用户' collate = utf8mb4_unicode_ci;

-- 图片表
create table if not exists picture
(
    id           bigint auto_increment comment 'id' primary key,
    url          varchar(512)                       not null comment '图片 url',
    name         varchar(128)                       not null comment '图片名称',
    introduction varchar(512)                       null comment '简介',
    category     varchar(64)                        null comment '分类',
    tags         varchar(512)                       null comment '标签（JSON 数组）',
    picSize      bigint                             null comment '图片体积',
    picWidth     int                                null comment '图片宽度',
    picHeight    int                                null comment '图片高度',
    picScale     double                             null comment '图片宽高比例',
    picFormat    varchar(32)                        null comment '图片格式',
    userId       bigint                             not null comment '创建用户 id',
    createTime   datetime default CURRENT_TIMESTAMP not null comment '创建时间',
    editTime     datetime default CURRENT_TIMESTAMP not null comment '编辑时间',
    updateTime   datetime default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    isDelete     tinyint  default 0                 not null comment '是否删除',
    INDEX idx_name (name),                 -- 提升基于图片名称的查询性能
    INDEX idx_introduction (introduction), -- 用于模糊搜索图片简介
    INDEX idx_category (category),         -- 提升基于分类的查询性能
    INDEX idx_tags (tags),                 -- 提升基于标签的查询性能
    INDEX idx_userId (userId)              -- 提升基于用户 ID 的查询性能
) comment '图片' collate = utf8mb4_unicode_ci;

ALTER TABLE picture
    -- 添加新列
    ADD COLUMN reviewStatus  INT DEFAULT 0 NOT NULL COMMENT '审核状态：0-待审核; 1-通过; 2-拒绝; 3-取消',
    ADD COLUMN reviewMessage VARCHAR(512)  NULL COMMENT '审核信息',
    ADD COLUMN reviewerId    BIGINT        NULL COMMENT '审核人 ID',
    ADD COLUMN reviewTime    DATETIME      NULL COMMENT '审核时间';
ALTER TABLE picture
    ADD COLUMN reviewerName VARCHAR(128) NULL COMMENT '审核人';
-- 添加新列
-- 创建基于 reviewStatus 列的索引
CREATE INDEX idx_reviewStatus ON picture (reviewStatus);

ALTER TABLE picture
    -- 添加新列
    ADD COLUMN thumbnailUrl varchar(512) NULL COMMENT '缩略图 url';

-- 添加新列
ALTER TABLE picture
    ADD COLUMN spaceId bigint null comment '空间 id（为空表示公共空间）';

-- 添加新列
ALTER TABLE picture
    ADD COLUMN `publishTime` DATETIME NULL COMMENT '发布时间';
ALTER TABLE picture
    ADD COLUMN `visibility` VARCHAR(20) DEFAULT 'private' COMMENT 'private/team/shared';

-- 创建索引
CREATE INDEX idx_spaceId ON picture (spaceId);

-- 空间表
create table if not exists space
(
    id         bigint auto_increment comment 'id' primary key,
    spaceName  varchar(128)                       null comment '空间名称',
    spaceLevel int      default 0                 null comment '空间级别：0-普通版 1-专业版 2-旗舰版',
    maxSize    bigint   default 0                 null comment '空间图片的最大总大小',
    maxCount   bigint   default 0                 null comment '空间图片的最大数量',
    totalSize  bigint   default 0                 null comment '当前空间下图片的总大小',
    totalCount bigint   default 0                 null comment '当前空间下的图片数量',
    userId     bigint                             not null comment '创建用户 id',
    createTime datetime default CURRENT_TIMESTAMP not null comment '创建时间',
    editTime   datetime default CURRENT_TIMESTAMP not null comment '编辑时间',
    updateTime datetime default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    isDelete   tinyint  default 0                 not null comment '是否删除',
    -- 索引设计
    index idx_userId (userId),        -- 提升基于用户的查询效率
    index idx_spaceName (spaceName),  -- 提升基于空间名称的查询效率
    index idx_spaceLevel (spaceLevel) -- 提升按空间级别查询的效率
) comment '空间' collate = utf8mb4_unicode_ci;

ALTER TABLE picture
    ADD COLUMN picColor varchar(16) null comment '图片主色调';

ALTER TABLE space
    ADD COLUMN spaceType int default 0 not null comment '空间类型：0-私有 1-团队';

CREATE INDEX idx_spaceType ON space (spaceType);


-- 空间成员表
create table if not exists space_user
(
    id         bigint auto_increment comment 'id' primary key,
    spaceId    bigint                                 not null comment '空间 id',
    userId     bigint                                 not null comment '用户 id',
    spaceRole  varchar(128) default 'viewer'          null comment '空间角色：viewer/editor/admin',
    createTime datetime     default CURRENT_TIMESTAMP not null comment '创建时间',
    updateTime datetime     default CURRENT_TIMESTAMP not null on update CURRENT_TIMESTAMP comment '更新时间',
    -- 索引设计
    UNIQUE KEY uk_spaceId_userId (spaceId, userId), -- 唯一索引，用户在一个空间中只能有一个角色
    INDEX idx_spaceId (spaceId),                    -- 提升按空间查询的性能
    INDEX idx_userId (userId)                       -- 提升按用户查询的性能
) comment '空间用户关联' collate = utf8mb4_unicode_ci;


-- 新增手机号、邮箱字段
ALTER TABLE `user`
    ADD COLUMN `phone` varchar(20) NULL COMMENT '手机号' AFTER `userPassword`;
ALTER TABLE `user`
    ADD COLUMN `email` varchar(128) NULL COMMENT '邮箱' AFTER `phone`;

-- 新增登录安全字段
ALTER TABLE `user`
    ADD COLUMN `loginFailCount` int NOT NULL DEFAULT 0 COMMENT '连续登录失败次数' AFTER `email`;
ALTER TABLE `user`
    ADD COLUMN `lockUntil` datetime NULL COMMENT '账号锁定截止时间（密码登录用）' AFTER `loginFailCount`;
-- user 表新增 tokenVersion 字段（在 lockUntil 之后）
ALTER TABLE `user`
    ADD COLUMN `tokenVersion` int NOT NULL DEFAULT 0
        COMMENT 'Token版本号，修改密码/登出所有设备时自增' AFTER `lockUntil`;

-- 唯一索引（数据库层兜底并发安全）
ALTER TABLE `user`
    ADD UNIQUE KEY `uk_phone` (`phone`);
ALTER TABLE `user`
    ADD UNIQUE KEY `uk_email` (`email`);

-- 给 user 表新增 needResetPassword 字段
ALTER TABLE user
    ADD COLUMN needResetPassword INT DEFAULT 0
        COMMENT '是否需要重置密码：0=不需要（已主动设置密码），1=需要（使用默认密码注册）' AFTER `tokenVersion`;



CREATE TABLE `user_oauth`
(
    `id`          bigint AUTO_INCREMENT PRIMARY KEY,
    `userId`      bigint       NOT NULL COMMENT '用户ID',
    `oauthType`   varchar(20)  NOT NULL COMMENT '登录类型: wechat_mp / github 等',
    `openId`      varchar(128) NOT NULL COMMENT '第三方开放ID',
    `unionId`     varchar(128) NULL COMMENT '跨应用联合ID',
    `accessToken` varchar(512) NULL COMMENT '第三方访问令牌',
    `expireTime`  datetime     NULL COMMENT '令牌过期时间',
    `createTime`  datetime DEFAULT CURRENT_TIMESTAMP,
    `updateTime`  datetime DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
#                               `isDelete`    tinyint DEFAULT 0 NOT NULL COMMENT '是否删除', # 因为解绑和重复绑定逻辑中，有逻辑删除字段会出错
    UNIQUE KEY `uk_oauth` (`oauthType`, `openId`),
    INDEX `idx_userId` (`userId`)
) COMMENT '第三方登录关联表（支持一个用户绑定多个平台）';

-- 资源分类表
CREATE TABLE `category`
(
    `id`            BIGINT AUTO_INCREMENT PRIMARY KEY,
    `name`          VARCHAR(64)        NOT NULL COMMENT '分类名称',
    `parentId`      BIGINT             NULL COMMENT '父分类ID（NULL=顶级分类）',
    `level`         TINYINT  DEFAULT 1 COMMENT '层级：1=一级 2=二级 3=三级',
    `path`          VARCHAR(256)       NULL COMMENT '层级路径，如 /1/5/12/（便于树形查询）',
    `icon`          VARCHAR(256)       NULL COMMENT '分类图标URL',
    `coverImage`    VARCHAR(512)       NULL COMMENT '分类封面图URL',
    `description`   VARCHAR(256)       NULL COMMENT '分类描述',
    `sortOrder`     INT      DEFAULT 0 COMMENT '排序权重（越大越前）',
    `resourceCount` INT      DEFAULT 0 COMMENT '该分类下的资源数量（冗余计数）',
    `status`        TINYINT  DEFAULT 1 COMMENT '状态：0=禁用 1=启用',
    `creatorId`     BIGINT             NULL COMMENT '创建者ID（管理员）',
    `createTime`    DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updateTime`    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`      TINYINT  DEFAULT 0 NOT NULL,
    UNIQUE KEY `uk_name_parent` (`name`, `parentId`),
    INDEX `idx_parentId` (`parentId`),
    INDEX `idx_path` (`path`),
    INDEX `idx_sortOrder` (`sortOrder`),
    INDEX `idx_status` (`status`)
) COMMENT '资源分类表' COLLATE = utf8mb4_unicode_ci;

-- 调整：顶级分类 parentId 默认 0
ALTER TABLE `category`
    MODIFY `parentId` BIGINT DEFAULT 0 NOT NULL;

ALTER TABLE `picture`
    ADD COLUMN `categoryId` BIGINT NULL COMMENT '分类ID' AFTER `category`;
CREATE INDEX `idx_categoryId` ON `picture` (`categoryId`);

-- 资源互动表
CREATE TABLE `resource_interaction`
(
    `id`              BIGINT AUTO_INCREMENT PRIMARY KEY,
    `targetType`      VARCHAR(32)  NOT NULL COMMENT '资源类型：picture/document/video',
    `targetId`        BIGINT       NOT NULL COMMENT '资源ID（指向对应资源表主键）',
    `interactionType` VARCHAR(32)  NOT NULL COMMENT '互动类型：like/favorite',
    `userId`          BIGINT       NOT NULL COMMENT '操作用户ID',
    -- 收藏夹相关（仅 favorite 类型使用）
    `folderId`        BIGINT       NULL COMMENT '收藏夹ID（仅收藏类型）',
    -- 扩展信息
    `extraData`       JSON         NULL COMMENT '扩展数据（预留）',
    -- 来源与设备
    `source`          VARCHAR(32) DEFAULT 'web' COMMENT '来源：web/ios/android/api',
    `ip`              VARCHAR(64)  NULL COMMENT '操作IP地址',
    `userAgent`       VARCHAR(512) NULL COMMENT '浏览器UA',
    -- 时间
    `createTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '互动时间',
    `updateTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    -- 唯一约束：同一用户对同一资源的同类型互动不重复（物理删除后可复用）
    UNIQUE KEY `uk_user_interaction` (`targetType`, `targetId`, `interactionType`, `userId`),
    INDEX `idx_target` (`targetType`, `targetId`, `interactionType`),
    INDEX `idx_user` (`userId`, `interactionType`, `createTime`),
    INDEX `idx_folder` (`userId`, `folderId`)
) COMMENT '资源互动表（点赞+收藏，物理删除）' COLLATE = utf8mb4_unicode_ci;

-- 资源评论表
CREATE TABLE `comment`
(
    `id`               BIGINT AUTO_INCREMENT PRIMARY KEY,
    `targetType`       VARCHAR(32)           NOT NULL COMMENT '资源类型：picture/document/video',
    `targetId`         BIGINT                NOT NULL COMMENT '资源ID',
    `userId`           BIGINT                NOT NULL COMMENT '评论者ID',
    -- 评论内容
    `content`          TEXT                  NOT NULL COMMENT '评论文本内容',
    `contentFormat`    VARCHAR(16) DEFAULT 'text' COMMENT '内容格式：text/markdown/html',
    `images`           JSON                  NULL COMMENT '评论附带图片URL列表（最多3张，单张≤2MB）',
    -- 层级关系
    `parentId`         BIGINT                NULL COMMENT '父评论ID（一级回复，指向本表）',
    `rootId`           BIGINT                NULL COMMENT '根评论ID（顶级评论自身ID，便于查询整棵树）',
    `replyToUserId`    BIGINT                NULL COMMENT '回复目标用户ID',
    `replyToCommentId` BIGINT                NULL COMMENT '回复目标评论ID',
    `depth`            TINYINT     DEFAULT 0 COMMENT '嵌套深度：0=顶级 1=一级回复 2=二级回复（最大2）',
    -- 互动计数（冗余，定时校准）
    `likeCount`        INT         DEFAULT 0 COMMENT '点赞数',
    `replyCount`       INT         DEFAULT 0 COMMENT '回复数（直接子评论数，定时校准）',
    -- 置顶与精选
    `isTop`            TINYINT     DEFAULT 0 COMMENT '是否置顶：0=否 1=是',
    `isFeatured`       TINYINT     DEFAULT 0 COMMENT '是否精选：0=否 1=是',
    -- 编辑历史
    `isEdited`         TINYINT     DEFAULT 0 COMMENT '是否已编辑：0=否 1=是',
    `editCount`        INT         DEFAULT 0 COMMENT '编辑次数',
    `editTime`         DATETIME              NULL COMMENT '最后编辑时间',
    -- 审核
    `status`           TINYINT     DEFAULT 1 COMMENT '状态：0=待审核 1=已通过 2=已拒绝 3=已隐藏',
    `reviewMessage`    VARCHAR(512)          NULL COMMENT '审核备注',
    `reviewerId`       BIGINT                NULL COMMENT '审核人ID',
    `reviewTime`       DATETIME              NULL COMMENT '审核时间',
    -- 举报计数（冗余）
    `reportCount`      INT         DEFAULT 0 COMMENT '被举报次数',
    -- 来源与设备
    `source`           VARCHAR(32) DEFAULT 'web' COMMENT '来源：web/ios/android/api',
    `ip`               VARCHAR(64)           NULL COMMENT '评论者IP地址',
    `userAgent`        VARCHAR(512)          NULL COMMENT '浏览器UA',
    -- 热度分数（定时任务计算）
    `hotScore`         BIGINT      DEFAULT 0 COMMENT '热度分数（计算公式见定时任务）',
    -- 时间
    `createTime`       DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '评论时间',
    `updateTime`       DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`         TINYINT     DEFAULT 0 NOT NULL,
    -- 索引
    INDEX `idx_target` (`targetType`, `targetId`, `status`, `parentId`),
    INDEX `idx_userId` (`userId`),
    INDEX `idx_parentId` (`parentId`),
    INDEX `idx_rootId` (`rootId`),
    INDEX `idx_status` (`status`),
    INDEX `idx_hotScore` (`hotScore`),
    INDEX `idx_createTime` (`createTime`)
) COMMENT '评论表（逻辑删除）' COLLATE = utf8mb4_unicode_ci;

-- 评论点赞表
CREATE TABLE `comment_like`
(
    `id`         BIGINT AUTO_INCREMENT PRIMARY KEY,
    `commentId`  BIGINT      NOT NULL COMMENT '评论ID',
    `userId`     BIGINT      NOT NULL COMMENT '点赞用户ID',
    `source`     VARCHAR(32) DEFAULT 'web' COMMENT '来源：web/ios/android/api',
    `ip`         VARCHAR(64) NULL COMMENT '操作IP',
    `createTime` DATETIME    DEFAULT CURRENT_TIMESTAMP COMMENT '点赞时间',
    `updateTime` DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_user_comment` (`userId`, `commentId`),
    INDEX `idx_commentId` (`commentId`),
    INDEX `idx_userId` (`userId`, `createTime`)
) COMMENT '评论点赞表（物理删除）' COLLATE = utf8mb4_unicode_ci;

-- 收藏夹
CREATE TABLE `favorite_folder`
(
    `id`            BIGINT AUTO_INCREMENT PRIMARY KEY,
    `userId`        BIGINT       NOT NULL COMMENT '所属用户ID',
    `name`          VARCHAR(128) NOT NULL COMMENT '收藏夹名称',
    `description`   VARCHAR(512) NULL COMMENT '收藏夹描述',
    `coverImage`    VARCHAR(512) NULL COMMENT '封面图URL',
    `isDefault`     TINYINT  DEFAULT 0 COMMENT '是否默认收藏夹：0=否 1=是',
    `resourceCount` INT      DEFAULT 0 COMMENT '收藏资源数（冗余计数，定时校准）',
    `sortOrder`     INT      DEFAULT 0 COMMENT '排序权重',
    `isPrivate`     TINYINT  DEFAULT 1 COMMENT '是否私有：0=公开 1=私有',
    `createTime`    DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updateTime`    DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
#     `isDelete`      TINYINT  DEFAULT 0 NOT NULL,
    -- 应用层保证每个用户只有一个默认收藏夹，此处不再用唯一索引（isDefault=0 会导致只能建一个非默认收藏夹）
#     UNIQUE KEY `uk_user_default_folder` (`userId`, `isDefault`),
    UNIQUE KEY `uk_user_name` (`userId`, `name`),
    INDEX `idx_userId` (`userId`)
) COMMENT '收藏夹表' COLLATE = utf8mb4_unicode_ci;

-- 标签表
CREATE TABLE `tag`
(
    `id`            BIGINT AUTO_INCREMENT PRIMARY KEY,
    `name`          VARCHAR(64)           NOT NULL COMMENT '标签名称',
    `icon`          VARCHAR(256)          NULL COMMENT '标签图标URL',
    `color`         VARCHAR(20)           NULL COMMENT '标签颜色（HEX）',
    `description`   VARCHAR(256)          NULL COMMENT '标签描述',
    `resourceCount` INT         DEFAULT 0 COMMENT '关联资源数（冗余计数）',
    `source`        VARCHAR(20) DEFAULT 'system' COMMENT '来源：system=系统预设 user=用户创建',
    `creatorId`     BIGINT                NULL COMMENT '创建者ID（用户创建时）',
    `status`        TINYINT     DEFAULT 1 COMMENT '状态：0=禁用 1=启用',
    `isOfficial`    TINYINT     DEFAULT 0 COMMENT '是否官方标签：0=否 1=是（官方标签优先展示）',
    `createTime`    DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `editTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `updateTime`    DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`      TINYINT     DEFAULT 0 NOT NULL,
    UNIQUE KEY `uk_name` (`name`),
    INDEX `idx_status` (`status`),
    INDEX `idx_resourceCount` (`resourceCount`),
    INDEX `idx_isOfficial` (`isOfficial`),
    INDEX `idx_source` (`source`)
) COMMENT '标签表' COLLATE = utf8mb4_unicode_ci;

-- 资源标签关系表
CREATE TABLE `resource_tag`
(
    `id`         BIGINT AUTO_INCREMENT PRIMARY KEY,
    `targetType` VARCHAR(32) NOT NULL COMMENT '资源类型：picture/document/video',
    `targetId`   BIGINT      NOT NULL COMMENT '资源ID',
    `tagId`      BIGINT      NOT NULL COMMENT '标签ID',
    `userId`     BIGINT      NULL COMMENT '打标签的用户ID',
    `createTime` DATETIME DEFAULT CURRENT_TIMESTAMP COMMENT '打标签时间',
    `updateTime` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
#     `isDelete`   TINYINT  DEFAULT 0 NOT NULL,  # 直接删除
    UNIQUE KEY `uk_target_tag` (`targetType`, `targetId`, `tagId`),
    INDEX `idx_tagId` (`tagId`),
    INDEX `idx_target` (`targetType`, `targetId`),
    INDEX `idx_userId` (`userId`)
) COMMENT '资源-标签关联表' COLLATE = utf8mb4_unicode_ci;

CREATE TABLE `document`
(
    `id`            BIGINT AUTO_INCREMENT PRIMARY KEY,
    `userId`        BIGINT                NOT NULL COMMENT '上传者ID',
    `spaceId`       BIGINT                NULL COMMENT '所属空间ID',
    `categoryId`    BIGINT                NULL COMMENT '分类ID',
    -- 文档信息
    `title`         VARCHAR(200)          NOT NULL COMMENT '文档标题',
    `description`   TEXT                  NULL COMMENT '文档描述',
    `url`           VARCHAR(500)          NOT NULL COMMENT '文档存储URL',
    `thumbnailUrl`  VARCHAR(500)          NULL COMMENT '缩略图URL（首页截图）',
    `fileSize`      BIGINT                NOT NULL COMMENT '文件大小(字节)',
    `fileFormat`    VARCHAR(20)           NOT NULL COMMENT '文件格式：pdf/docx/xlsx/pptx/txt/md',
    `pageCount`     INT                   NULL COMMENT '页数（PDF/文档）',
    `wordCount`     INT                   NULL COMMENT '字数（文本类文档）',
    -- 标签与分类
    `tags`          JSON                  NULL COMMENT '标签数组',
    `color`         VARCHAR(20)           NULL COMMENT '主色调（封面提取）',
    -- 元数据
    `metadata`      JSON                  NULL COMMENT '扩展元数据（作者、版本等）',
    -- 可见性与审核
    `visibility`    VARCHAR(20) DEFAULT 'private' COMMENT '可见性：private/team/shared',
    `reviewStatus`  TINYINT     DEFAULT 0 COMMENT '审核状态：0=待审核 1=通过 2=拒绝; 3-取消',
    `reviewMessage` VARCHAR(500)          NULL COMMENT '审核备注',
    `reviewerId`    BIGINT                NULL COMMENT '审核人ID',
    `reviewTime`    DATETIME              NULL COMMENT '审核时间',
    `publishTime`   DATETIME              NULL COMMENT '发布时间',
    -- 统计（冗余计数，Redis 缓存 + 定时同步）
    `viewCount`     INT         DEFAULT 0 COMMENT '浏览量',
    `downloadCount` INT         DEFAULT 0 COMMENT '下载量',
    `isTop`         TINYINT     DEFAULT 0 COMMENT '是否置顶',
    `isFeatured`    TINYINT     DEFAULT 0 COMMENT '是否精选',
    -- 时间
    `createTime`    DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `editTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `updateTime`    DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`      TINYINT     DEFAULT 0 NOT NULL,
    -- 索引
    INDEX `idx_userId` (`userId`),
    INDEX `idx_spaceId` (`spaceId`),
    INDEX `idx_categoryId` (`categoryId`),
    INDEX `idx_reviewStatus` (`reviewStatus`),
    INDEX `idx_visibility` (`visibility`),
    INDEX `idx_createTime` (`createTime`)
) COMMENT '文档资源表' COLLATE = utf8mb4_unicode_ci;

ALTER TABLE `document`
    ADD COLUMN `sha256` VARCHAR(500) NULL COMMENT '分类ID' AFTER `fileFormat`;
CREATE INDEX `idx_sha256` ON `document` (`sha256`);

-- 视频资源表
CREATE TABLE `video`
(
    `id`              BIGINT AUTO_INCREMENT PRIMARY KEY,
    `userId`          BIGINT                NOT NULL COMMENT '上传者ID',
    `spaceId`         BIGINT                NULL COMMENT '所属空间ID',
    `categoryId`      BIGINT                NULL COMMENT '分类ID',

    -- 视频基本信息
    `title`           VARCHAR(200)          NOT NULL COMMENT '视频标题',
    `description`     TEXT                  NULL COMMENT '视频描述',
    `url`             VARCHAR(500)          NULL COMMENT 'COS 原始文件 key（上传后填充）',
    `hlsUrl`          VARCHAR(500)          NULL COMMENT 'HLS m3u8 播放列表 COS key（转码后填充）',
    `thumbnailUrl`    VARCHAR(500)          NULL COMMENT '封面图 URL（FFmpeg 截帧后上传 COS）',
    `fileSize`        BIGINT                NULL COMMENT '原始文件大小（字节）',
    `fileFormat`      VARCHAR(20)           NULL COMMENT '原始格式：mp4/avi/mov/mkv/wmv/flv',
    `fileMd5`         VARCHAR(64)           NULL COMMENT '文件 MD5（秒传去重用）',
    `width`           INT                   NULL COMMENT '视频宽度',
    `height`          INT                   NULL COMMENT '视频高度',
    `duration`        INT                   NULL COMMENT '时长（秒）',
    `bitrate`         INT                   NULL COMMENT '码率（kbps）',
    `retryCount`      INT         DEFAULT 0 COMMENT '转码重试次数（≥3 标记 failed）',

    -- 转码信息
    `transcodeStatus` VARCHAR(20) DEFAULT 'pending' COMMENT 'pending/processing/completed/failed',
    `transcodeMode`   VARCHAR(20) DEFAULT NULL COMMENT '转码策略：ffmpeg / vod / cos-ci',
    `transcodeTaskId` VARCHAR(128)          NULL COMMENT '转码任务标识（FFmpeg 用 UUID，VOD 用 fileId）',

    -- 标签（JSON 数组）
    `tags`            JSON                  NULL COMMENT '标签数组',

    -- 元数据
    `metadata`        JSON                  NULL COMMENT '扩展元数据（编码格式/帧率等）',

    -- 可见性与审核（复用文档模块逻辑）
    `visibility`      VARCHAR(20) DEFAULT 'private' COMMENT 'private/team/shared',
    `reviewStatus`    TINYINT     DEFAULT 0 COMMENT '0=待审核 1=通过 2=拒绝; 3=取消',
    `reviewMessage`   VARCHAR(500)          NULL COMMENT '审核备注',
    `reviewerId`      BIGINT                NULL COMMENT '审核人ID',
    `reviewTime`      DATETIME              NULL COMMENT '审核时间',
    `publishTime`     DATETIME              NULL COMMENT '发布时间',

    -- 统计
    `viewCount`       INT         DEFAULT 0 COMMENT '播放量',
    `downloadCount`   INT         DEFAULT 0 COMMENT '下载量',
    `isTop`           TINYINT     DEFAULT 0,
    `isFeatured`      TINYINT     DEFAULT 0,

    -- 时间
    `createTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `editTime`        DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `updateTime`      DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`        TINYINT     DEFAULT 0 NOT NULL,

    -- 索引
    INDEX `idx_userId` (`userId`),
    INDEX `idx_spaceId` (`spaceId`),
    INDEX `idx_categoryId` (`categoryId`),
    INDEX `idx_fileMd5` (`fileMd5`),
    INDEX `idx_reviewStatus` (`reviewStatus`),
    INDEX `idx_visibility` (`visibility`),
    INDEX `idx_transcodeStatus` (`transcodeStatus`),
    INDEX `idx_createTime` (`createTime`)
) COMMENT '视频资源表' COLLATE = utf8mb4_unicode_ci;

-- 工作流定义表
CREATE TABLE `workflow_definition`
(
    `id`          BIGINT AUTO_INCREMENT PRIMARY KEY,
    `name`        VARCHAR(100)       NOT NULL COMMENT '工作流名称',
    `type`        VARCHAR(50)        NOT NULL COMMENT '类型: direct_admin_review / team_shared_review',
    `description` VARCHAR(500)       NULL,
    `config`      JSON               NOT NULL COMMENT '工作流步骤配置（平铺 JSON 数组）',
    `status`      TINYINT  DEFAULT 1 COMMENT '状态：0=禁用 1=启用',
    `createTime`  DATETIME DEFAULT CURRENT_TIMESTAMP,
    `updateTime`  DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`    TINYINT  DEFAULT 0 NOT NULL,
    UNIQUE KEY `uk_type` (`type`) -- type 唯一，防止重复定义导致随机取到错误配置
) COMMENT '工作流定义表';

-- 工作流实例表
CREATE TABLE `workflow_instance`
(
    `id`             BIGINT AUTO_INCREMENT PRIMARY KEY,
    `definitionId`   BIGINT                NOT NULL COMMENT '工作流定义ID',
    `bizType`        VARCHAR(50)           NOT NULL COMMENT '业务类型：picture/document/video',
    `bizId`          BIGINT                NOT NULL COMMENT '业务ID（资源主键）',
    `applicantId`    BIGINT                NOT NULL COMMENT '申请人ID',
    `spaceId`        BIGINT                NULL COMMENT '所属空间ID（用于 space_admin 审批校验）',
    `prevVisibility` VARCHAR(20)           NULL COMMENT '申请前的可见性，拒绝时精确回退用',
    `currentStep`    INT         DEFAULT 1 COMMENT '当前步骤序号（从1开始）',
    `status`         VARCHAR(20) DEFAULT 'pending'
        COMMENT 'pending / approved / rejected / cancelled',
    `aiSuggestion`   VARCHAR(200)          NULL COMMENT 'AI建议: 短建议（2026-08-07 由 20 扩容，超长由 updateAiSummary 截断兜底；全文在 aiAuditSummary）',
    `aiAuditSummary` TEXT                  NULL COMMENT 'AI各Agent评分明细（JSON）',
    `createTime`     DATETIME    DEFAULT CURRENT_TIMESTAMP,
    `updateTime`     DATETIME    DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    `isDelete`       TINYINT     DEFAULT 0 NOT NULL,
    -- 生成列：仅 status='pending' 时取值，其余状态为 NULL（MySQL 唯一索引允许多个 NULL 并存）
    -- 用于"同一资源同时只能有一个 pending 实例"的局部唯一约束，不影响同一资源历史上多次 approved/rejected 记录共存
    `pendingKey`     VARCHAR(120) GENERATED ALWAYS AS (
        IF(`status` = 'pending', CONCAT(`bizType`, '-', `bizId`), NULL)
        ) STORED,
    -- 同一资源同时只能有一个 pending 实例（DB 层唯一约束兜底，配合 Redisson 锁形成双保险）
    UNIQUE KEY `uk_biz_pending` (`pendingKey`),
    INDEX `idx_applicant` (`applicantId`),
    INDEX `idx_status` (`status`),
    INDEX `idx_spaceId` (`spaceId`)
) COMMENT '工作流实例表';

-- 工作流审批记录表
CREATE TABLE `workflow_approval`
(
    `id`           BIGINT AUTO_INCREMENT PRIMARY KEY,
    `instanceId`   BIGINT       NOT NULL COMMENT '工作流实例ID',
    `step`         INT          NOT NULL COMMENT '步骤序号',
    `stepName`     VARCHAR(50)  NULL COMMENT '步骤名称',
    `approverType` VARCHAR(20)  NOT NULL COMMENT '审批人类型：system_admin / space_admin',
    `approverId`   BIGINT       NOT NULL COMMENT '审批人ID',
    `action`       VARCHAR(20)  NOT NULL COMMENT 'approve / reject',
    `comment`      VARCHAR(500) NULL COMMENT '审批意见',
    `createTime`   DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX `idx_instanceId` (`instanceId`),
    -- 同一审批人对同一步骤只能审批一次（DB 层幂等兜底）
    UNIQUE KEY `uk_instance_step_approver` (`instanceId`, `step`, `approverId`)
) COMMENT '工作流审批记录表';

-- 资源跨空间共享映射表
CREATE TABLE resource_space_apply
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    bizType       VARCHAR(32) NOT NULL COMMENT '源资源类型 picture/document/video',
    bizId         BIGINT      NOT NULL COMMENT '源资源 ID',
    sourceSpaceId BIGINT      NOT NULL COMMENT '资源所属空间',
    targetSpaceId BIGINT      NOT NULL COMMENT '目标共享空间',
    applicantId   BIGINT      NOT NULL COMMENT '发起人',
    status        VARCHAR(16) NOT NULL DEFAULT 'pending' COMMENT '共享状态: pending/approved/rejected',
    createTime    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_apply` (`bizType`, `bizId`, `targetSpaceId`)
) COMMENT '资源跨空间共享映射表';


CREATE TABLE `wechat_push_log`
(
    `id`             BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键',
    `bizType`        VARCHAR(32)                                                    NOT NULL COMMENT '业务类型：workflow_approved / workflow_rejected / workflow_cancelled / workflow_pending_approval',
    `bizId`          VARCHAR(64)                                                    NOT NULL COMMENT '关联业务ID（工作流实例ID的字符串形式）',
    `receiverUserId` BIGINT                                                         NOT NULL COMMENT '推送目标用户ID',
    `openId`         VARCHAR(128)                                                   NULL COMMENT '推送目标openId（失败时可能为NULL，待查）',
    `templateId`     VARCHAR(64)                                                    NULL COMMENT '使用的模板ID（审计用，记录推送时使用的模板）',
    `pushContent`    JSON                                                           NULL COMMENT '推送内容快照（模板字段的完整 JSON，用于排查和历史回溯）',
    `status`         TINYINT  DEFAULT 0                                             NOT NULL COMMENT '0=待推送 1=成功 2=失败(可重试) 3=用户未关注(不可重试)',
    `errorCode`      VARCHAR(32)                                                    NULL COMMENT '微信返回的 errcode（成功时为空）',
    `errorMsg`       VARCHAR(512)                                                   NULL COMMENT '失败原因（微信 errmsg 或 Java 异常信息）',
    `retryCount`     INT      DEFAULT 0                                             NOT NULL COMMENT '已重试次数',
    `maxRetryCount`  INT      DEFAULT 3                                             NOT NULL COMMENT '最大重试次数',
    `pushTime`       DATETIME                                                       NULL COMMENT '实际推送成功时间',
    `nextRetryTime`  DATETIME                                                       NULL COMMENT '下次重试时间（指数退避：5min → 15min → 30min）',
    `createTime`     DATETIME DEFAULT CURRENT_TIMESTAMP                             NOT NULL,
    `updateTime`     DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP NOT NULL,
    INDEX `idx_status_nextRetry` (`status`, `nextRetryTime`),
    INDEX `idx_receiverUserId` (`receiverUserId`),
    UNIQUE KEY `uk_biz_event` (`bizType`, `bizId`, `receiverUserId`),
    INDEX `idx_createTime` (`createTime`)
) COMMENT '微信模板消息推送记录' COLLATE = utf8mb4_unicode_ci;

--  敏感词表
CREATE TABLE sensitive_word
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    word       VARCHAR(64) NOT NULL COMMENT '敏感词',
    strategy   TINYINT     NOT NULL DEFAULT 1 COMMENT '1=直接拒绝 2=替换放行',
    status     TINYINT     NOT NULL DEFAULT 1 COMMENT '1=启用 0=停用',
    isDelete   TINYINT     NOT NULL DEFAULT 0 COMMENT '0=active 1=deleted（逻辑删除）',
    createTime DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_word (word)
) COMMENT '敏感词表';

-- AI 审核记录表
CREATE TABLE ai_audit_record
(
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    bizType       VARCHAR(20)   NOT NULL COMMENT 'picture/document/video',
    bizId         BIGINT        NOT NULL COMMENT '资源 ID',
    spaceId       BIGINT        NULL COMMENT '空间 ID（公共库为 NULL）',
    userId        BIGINT        NOT NULL COMMENT '资源属主',
    auditPhase    VARCHAR(20)   NOT NULL COMMENT 'upload/share_apply/report_recheck',
    workflowInstanceId BIGINT   NULL COMMENT '工作流实例 ID（share_apply 每次申请唯一 → 审核历史幂等键，2026-08-07 新增；upload 等为 NULL）',
    finalVerdict  VARCHAR(20)   NOT NULL COMMENT 'auto_approve/auto_reject/escalate',
    avgConfidence DECIMAL(4, 3) NULL COMMENT '平均置信度 0~1（failed 兜底记录为 NULL——无子 Agent 均值，2026-08-06 修复）',
    riskPoints    JSON          NULL COMMENT '风险点列表',
    aiSummary     TEXT          NULL COMMENT 'AI 预审报告，回填 workflow_instance.aiAuditSummary',
    status        VARCHAR(20)   NOT NULL COMMENT 'completed/failed',
    createTime    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime    DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_resource (bizType, bizId),
    KEY idx_space (spaceId),
    KEY idx_user (userId),
    KEY idx_instance (workflowInstanceId)
) COMMENT 'AI 审核主记录';
-- ⚠️ 审查修正：不要 UNIQUE KEY (biz_type,biz_id,audit_phase)——同一资源多次申请共享（share_apply）
-- 会撞唯一键。幂等靠 Redisson 锁 + reviewStatus 条件 UPDATE，不依赖唯一约束。

-- AI 审核 Agent 维度明细
CREATE TABLE ai_audit_agent_result
(
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    recordId   BIGINT        NOT NULL COMMENT 'FK → ai_audit_record.id',
    agentName  VARCHAR(30)   NOT NULL COMMENT 'content_safety/semantic/meta_info/decision',
    suggestion VARCHAR(10)   NOT NULL COMMENT 'pass/review/block',
#     score       INT           NULL COMMENT '0~10 分',
    score      DECIMAL(4, 3) NULL COMMENT '0~1 分',
    confidence DECIMAL(4, 3) NULL COMMENT '置信度 0~1',
    failed TINYINT(1) NOT NULL DEFAULT 0 COMMENT '1=降级兜底结果',
    reason     TEXT          NULL COMMENT '判定理由',
    metadata   JSON          NULL COMMENT '原始证据',
    createTime DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_record (recordId)
) COMMENT 'AI 审核 Agent 维度明细';

-- 违规内容日志
CREATE TABLE content_violation_log
(
    id            BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键',
    targetType    VARCHAR(16) NOT NULL COMMENT 'picture / document / video',
    targetId      BIGINT      NOT NULL COMMENT '资源 ID',
    userId        BIGINT      NOT NULL COMMENT '资源所有者用户 ID',
    spaceId       BIGINT               DEFAULT NULL COMMENT '资源所属空间 ID（null=公共库）',
    scanType      VARCHAR(24) NOT NULL COMMENT 'image / video_cover / video_frame',
    riskLevel     VARCHAR(16) NOT NULL COMMENT 'review / block',
    riskLabels    JSON        NOT NULL COMMENT '["porn", "polity"]',
    subLabel      VARCHAR(64)          DEFAULT NULL COMMENT 'IMS 子标签明细（如 WomenSexyLeg）',
    score         DECIMAL(4,3)         DEFAULT NULL COMMENT 'IMS 置信度 0~1（如 0.9）',
    imsRequestId  VARCHAR(64)          DEFAULT NULL COMMENT 'IMS 调用 request_id（对账用）',
    handledAction VARCHAR(24) NOT NULL COMMENT 'soft_delete / quarantine / notify_only',
    handledAt     DATETIME    NOT NULL COMMENT '处置时间',
    recheckStatus VARCHAR(16)          DEFAULT NULL COMMENT 'Layer 2 复核状态（review 级专用，2026-08-07 消费端）：pending 待复核 / processing 复核中 / done 已复核；null=非 review 级',
    restoredBy    BIGINT               DEFAULT NULL COMMENT '护回操作人 ID（管理员）',
    restoredAt    DATETIME             DEFAULT NULL COMMENT '护回时间',
    createTime    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime    DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete      TINYINT     NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    KEY idx_resource (targetType, targetId),
    KEY idx_user (userId, createTime),
    KEY idx_handled_at (handledAt),
    KEY idx_recheck (recheckStatus, handledAt)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='Layer 0 内容安全违规日志';

ALTER TABLE content_violation_log
    ADD COLUMN recheckStatus VARCHAR(16) DEFAULT NULL COMMENT 'Layer 2 复核状态（review 级专用）：pending/processing/done' AFTER handledAt,
    ADD KEY idx_recheck (recheckStatus, handledAt);

-- 违规复核申请（用户对 IMS/AI 误判申请人工复核，管理端处理）
-- 语义：一个违规资源同一时间最多一个 pending 申请——DB 层 pendingKey 生成列唯一约束兜底并发（对齐 workflow_instance.pendingKey 模式），Service 层 Redisson 锁 + DuplicateKeyException 转友好报错；拒绝后可再次申请
CREATE TABLE content_violation_appeal
(
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键',
    userId        BIGINT       NOT NULL COMMENT '申请人（资源属主）ID',
    targetType    VARCHAR(16)  NOT NULL COMMENT 'picture / document / video',
    targetId      BIGINT       NOT NULL COMMENT '资源 ID',
    violationLogId BIGINT      NOT NULL COMMENT '关联违规日志 ID（content_violation_log.id，精确到判定记录；恢复/详情均按此关联）',
    spaceId       BIGINT                DEFAULT NULL COMMENT '资源所属空间 ID（null=公共库）',
    reason     VARCHAR(500) NOT NULL COMMENT '申请理由（用户填写）',
    status     VARCHAR(16)  NOT NULL DEFAULT 'pending' COMMENT 'pending 复核中 / approved 已同意恢复 / rejected 已驳回',
    pendingKey VARCHAR(120) GENERATED ALWAYS AS (
        IF(`status` = 'pending', CONCAT(`targetType`, '-', `targetId`), NULL)
        ) STORED,
    handledBy  BIGINT                DEFAULT NULL COMMENT '处理管理员 ID',
    handledAt  DATETIME              DEFAULT NULL COMMENT '处理时间',
    remark     VARCHAR(500)          DEFAULT NULL COMMENT '处理备注（驳回原因回显用户端）',
    createTime DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updateTime DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    isDelete   TINYINT      NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    -- 同一资源同时只能有一个 pending 申请（DB 层唯一约束，并发兜底）
    UNIQUE KEY `uk_pending` (`pendingKey`),
    KEY idx_user (userId, createTime),
    KEY idx_resource (targetType, targetId, status),
    KEY idx_status (status, createTime),
    KEY idx_violation_log (violationLogId)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='违规复核申请（用户 → 管理员人工复核）';

-- 上传准入表单独初始化，见同目录 resource_admission.sql。
