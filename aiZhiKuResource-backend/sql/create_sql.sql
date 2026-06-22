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
    tags varchar(512) null comment '标签（JSON 数组）',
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
    ADD COLUMN reviewStatus  INT DEFAULT 0 NOT NULL COMMENT '审核状态：0-待审核; 1-通过; 2-拒绝',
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