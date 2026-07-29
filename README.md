# aiZhiKuResource

<div align="center">
  <img src="https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.1.5-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/Vue-3.x-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 3" />
  <img src="https://img.shields.io/badge/TypeScript-5.x-3178C6?logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8" />
  <img src="https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white" alt="Redis" />
  <img src="https://img.shields.io/badge/Tencent_COS-文件存储-0052CC?logo=tencentqq&logoColor=white" alt="COS" />
</div>

<div align="center">
  <img src="https://img.shields.io/badge/类型-图片_+_文档_+_视频-8A2BE2" alt="resource types" />
  <img src="https://img.shields.io/badge/行数-~72K-333?logo=codefactor&logoColor=white" alt="code lines" />
  <img src="https://img.shields.io/badge/文件-~480-333?logo=files&logoColor=white" alt="files" />
  <img src="https://img.shields.io/badge/文档-61_篇-0B8043?logo=readthedocs&logoColor=white" alt="docs" />
</div>

AI 智库资源网站，一个支持图片、文档和视频的**多类型资源管理、共享与治理平台**，面向个人与团队。

<br />

## 技术亮点

### 资源扩展架构

| 亮点 | 说明 |
|------|------|
| **ResourceRouter 路由中枢** | `switch(ResourceTypeEnum)` 统一路由图片/文档/视频，`getResourceInfo` / `getResourceInfoBatch` / `searchResourceIds` 三个入口覆盖标签查询、评论关联、互动数据全部场景——新增资源类型**只加 case 分支，不改调用方** |
| **ResourceCardModel 泛型适配器** | 前端 `ResourceCardModel<T>` 统一卡片模型，`pictureToResourceCard` / `documentToResourceCard` / `videoToResourceCard` 各自适配 + `mergeResourceCards` 时间排序混排，`MixedResourceList.vue` 一套组件渲染多种资源 |
| **featureFlag 功能开关** | `isFeatureReady(type)` 基于 `Set` 判断，`'video'` 注释掉即全局隐藏，导航/上传/搜索联动——未完成功能零泄露 |

### 文档模块

| 亮点 | 说明 |
|------|------|
| **三层鉴权统一入口** | `assertDocumentViewable(document, viewerId)` 被 `GET /get/vo`、`GET /preview/url`、`GET /download/url` 三端点共用——公开资源游客可看、空间内走 Sa-Token RBAC、私有仅所有者，一处修改全局生效 |
| **三态 URL 分发** | `FileAccessService` 按场景路由：公开 → CDN 直链（永久）、私有下载 → COS 预签名（2h）、私有预览 → COS CI 预签名（30min）、Office → `doc-preview` HTML 服务端渲染——杜绝裸 URL 泄露 |
| **上传 = 新增 + 修改合一** | `uploadDocument` 同时处理新建和修改：`request.id` 为空则新增，非空则加载旧记录、校验空间一致性、差值更新容量、afterCommit 删旧 COS 文件——一个接口覆盖两种场景 |
| **智能审核判定** | `fillReviewInfo(document, user)` 根据空间类型自动决定审核状态：公共库非管理员 → 待审 + 异步审核申请；团队空间 → 自动通过；私有空间 → 自动通过 + 限制 visibility 不可设为 TEAM |
| **SVG 封面降级链** | `getDocumentCoverUrl()` → `isBrowserLoadableUrl`（缩略图可用则直接用）→ `DOCUMENT_COVER_BY_FORMAT`（按格式返回 SVG 图标）→ `DEFAULT_DOCUMENT_COVER`（兜底）——三段降级保证封面永不缺失 |

### 视频模块

| 亮点 | 说明 |
|------|------|
| **模板方法 + 策略模式** | `VideoUploadTemplate`（抽象模板）→ `FileVideoUpload`（文件上传实现）；`VideoProcessingStrategy`（策略接口）→ `FfmpegVideoProcessingStrategy`（FFmpeg 实现，`@ConditionalOnProperty` 按配置激活）——上传与转码解耦，切换云点播只需加一个策略类 |
| **FFmpeg HLS 转码** | 上传原始视频 → COS 存储 → FFmpeg 转码为 HLS（`.m3u8` + `.ts` 分片）→ COS 托管 → CDN 分发——浏览器通过 hls.js 播放，支持自适应码率 |
| **CDN Type-D 时间戳鉴权** | 私有视频 HLS 播放使用 CDN Type-D 鉴权（一次签名覆盖 `.m3u8` + 所有 `.ts` 分片），而非逐对象预签名——播放体验流畅，安全性不降 |
| **转码状态机** | `TranscodeStatusEnum`（PENDING → PROCESSING → COMPLETED / FAILED）+ `VideoReviewStatusEnum`（PENDING → APPROVED / REJECTED）——前端按状态展示转码进度遮罩，管理端按审核状态过滤 |
| **N+1 查询优化** | `getVideoVOPage` 批量预加载用户信息 + `ResourceTagService.getResourceTagsBatch` 单 IN 查询获取所有视频标签——每页查询从 60+ 次降至 5 次 |

### 事务与并发

| 亮点 | 说明 |
|------|------|
| **TransactionTemplate 严格分层** | COS 上传（IO，事务外）→ Redisson 分布式锁 + SHA-256 秒传判定 → 事务内 DB 落库 + 空间原子操作 → `TransactionSynchronization.afterCommit` 异步删旧文件——杜绝"删了文件但 DB 回滚"和"DB 写成功但文件残留"两种不一致 |
| **SHA-256 秒传** | 上传时计算文件 SHA-256 → `RedissonClient.getLock(CAS_LOCK_PREFIX + sha256)` → 查同用户是否已有相同哈希文件 → 有则复用 URL 并删除新上传的 COS 对象——并发上传同一文件时只有第一个落库，其余秒返回 |
| **SQL 层原子容量约束** | `UPDATE space SET totalSize = totalSize + #{delta}, totalCount = totalCount + #{count} WHERE id = #{spaceId}`——check-then-act 合并为一条原子 UPDATE，InnoDB 行级锁天然防超容量，无需分布式锁 |

### 缓存与计数

| 亮点 | 说明 |
|------|------|
| **三级缓存门面** | `CacheManager` 接口 → `CaffeineCacheManager`（L1 本地热数据）+ `RedisCacheManager`（L2 分布式）+ `CommonCacheManager`（统一 facade）——业务层只依赖 `CommonCacheManager`，底层切换对上层透明 |
| **Redis Delta + CASE WHEN 回写** | 点赞/评论点赞/资源查看/标签计数统一模式：高频写操作只 INCR Redis key（带 TTL），定时任务 `drainCounters` 后一条 `CASE WHEN` SQL 批量同步——避免高频 UPDATE 击穿 DB |
| **标签查询双路径** | `searchResourceIdsByTags`：优先 Redis `SINTER`/`SMEMBERS`（毫秒级）→ 未命中降级 SQL `GROUP BY target_id HAVING COUNT(DISTINCT tag_id) = N`（兜底）——热数据走缓存、冷数据不走缓存穿透 |

### 标签系统

| 亮点 | 说明 |
|------|------|
| **全量替换 + Redis 增量同步** | `setResourceTags` 单事务内完成"删旧关联 → 插新关联 → Redis delta 增减 → 共现对更新"四步——保证 DB 与 Redis 计数最终一致 |
| **标签共现网络** | 打标时对标签对 `(a, b)` 双向 `ZINCRBY tag:related:{a} 1 b`，30 天 TTL 自动过期冷数据——`ZREVRANGE` 取 Top-N 相关标签支撑"相关推荐"功能 |
| **定时全量重建** | `rebuildAllTagResourceSets` 每小时从 `resource_tag` 表全量重建 `SET tag:resources:{tagId}:{targetType}`，修复 Redis 与 DB 不一致——Set 用于交集查询加速 |

### 实时协作

| 亮点 | 说明 |
|------|------|
| **LMAX Disruptor 无锁环形缓冲** | 256K RingBuffer + `PictureEditEventProducer` 发布 + `PictureEditEventWorkHandler` 消费——WebSocket 消息异步解耦，单线程消费消除锁竞争 |
| **三种编辑消息类型** | `ENTER_EDIT`（进入编辑，通知其他用户）→ `EDIT_ACTION`（编辑操作广播）→ `EXIT_EDIT`（退出，释放编辑锁）——完整协同编辑生命周期 |

### 鉴权体系

| 亮点 | 说明 |
|------|------|
| **JWT + Sa-Token 双轨鉴权** | JWT 管理用户登录态（access 2min localStorage + refresh 7d HttpOnly cookie，队列式无感刷新）；Sa-Token `StpKit.SPACE` 自定义 StpLogic 管理空间级 RBAC——两套体系职责分离，互不干扰 |
| **JWT 拦截器空间 Session 自愈** | `JwtInterceptor` 在 Sa-Token 空间 Session 过期时自动从 DB 重建，对请求透明——长时操作（如批量上传）不因 Session 过期中断 |
| **多登录策略** | `PasswordLoginStrategy` / `EmailLoginStrategy` / `PhoneLoginStrategy` + 微信 QR 登录——策略模式，新增登录方式只需加一个类 |
| **密码平滑升级** | 新用户 BCrypt，老用户 MD5(salt="yzh") → 登录成功后自动升级为 BCrypt 并写回 DB——零停机迁移 |

### 前端工程

| 亮点 | 说明 |
|------|------|
| **OpenAPI 自动生成客户端** | `npm run openapi` → `@umijs/openapi` 读取后端 Knife4j spec → 生成 `src/api/` 下 TypeScript 类型 + 请求函数——前后端接口契约自动同步，杜绝手写 API 层 |
| **axios 队列式 Token 刷新** | 首个 401 → 发起 `/user/refresh-token`，并发 401 排队等待→拿到新 token 后批量重放——多标签页同时过期不触发多次刷新 |
| **双外壳路由** | `BasicLayout`（用户端资源浏览/上传/空间/互动）+ `AdminLayout`（独立管理端 `/admin/*`）——`router.beforeEach` 按 `meta.layout` 分发，`meta.access` 控制 NOT_LOGIN / USER / ADMIN 三级权限 |
| **CSS 变量主题体系** | `--az-*` 前缀变量（`--az-text-primary` / `--az-surface-muted` / `--az-border-subtle` 等）——全局统一换肤，毛玻璃卡片风格一致性保证 |

## 项目代码量

| 分层 | 文件数 | 代码行数 | 说明 |
|------|--------|---------|------|
| 后端 Controller | 20 | — | 用户端 + 管理端接口（含 `DocumentController` 12 端点 + `VideoController` 10 端点） |
| 后端 Service | 45 | — | 接口 + 实现（`VideoServiceImpl` / `DocumentServiceImpl` / `PictureServiceImpl` / `ResourceTagServiceImpl` 等） |
| 后端 Mapper | 15 + 15 XML | — | MyBatis-Plus 数据访问层（含 `VideoMapper`） |
| 后端 Entity / DTO / VO / Enums | 162 | — | DTO 88 个、VO 41 个、Entity 18 个、Enum 16 个（含视频相关） |
| 后端 Manager | 47 | — | COS / 缓存 / 上传模板（含视频模板+FFmpeg策略）/ 空间认证 / 预览服务 / 登录策略 |
| 后端 Config / Common / AOP | 25 | — | Spring 配置、JWT 拦截器、异常处理、权限注解 |
| 后端 SQL / 配置 | 21 | — | 建表 SQL、application.yml、JSON 权限配置 |
| **后端小计** | **333** | **~32,000** | Java 17 + Spring Boot 3.1.5 |
| 前端 Pages | 34 | — | 含 4 个文档页面 + 3 个视频页面（上传/详情/列表/管理端）+ 空间/互动/图片页面 |
| 前端 Components | 49 | — | 含 7+ 文档组件 + 6 视频组件（Card/List/SearchForm/Upload/Player）+ MixedResourceList |
| 前端 Utils / Constants / Types / Stores | 19 | — | resourceAdapter / documentCover / featureFlag / resourceNavigation / video 常量等 |
| 前端 API / Router / Layout / Styles / Config | 35 | — | OpenAPI 生成接口、路由、BasicLayout/AdminLayout、主题变量、构建配置 |
| **前端小计** | **137** | **~40,000** | Vue 3 + Vite + TypeScript + Ant Design Vue |
| **源码合计** | **~480** | **≈72,000** | 纯业务代码（不含 node_modules / target / .git） |
| **方案文档** | **61** | **≈56,000** | Z-plan/ 技术方案与阶段记录 |
| **项目总计** | **~541** | **≈128,000** | |

## 项目定位

`aiZhiKuResource` 从"图片资源管理"起步，已扩展为**图片 + 文档 + 视频的三类型资源平台**，并为模板等资源类型预留完整架构。

**当前已落地**：

- **图片资源**：上传、编辑、裁剪、AI 扩图、以图搜图、分享、下载、审核、CDN 分发
- **文档资源**（v2.1）：上传（COS 秒传 + TransactionTemplate + afterCommit）、编辑、审核、删除、分页查询、COS CI 预览（PDF/DOC/DOCX）、下载预签名 URL
- **视频资源**（v3.0）：上传（模板方法模式）、FFmpeg HLS 转码、hls.js 播放、CDN Type-D 鉴权、转码状态机、封面缩略图、审核流程
- **个人空间与团队空间**：空间 CRUD、成员管理、容量统计、空间资源分析
- **标签系统**：`resource_tag` 关联表 + Redis Set 交集查询 + 标签共现网络 + 定时 rebuild
- **评论系统**：三层树结构（parentId / rootId / depth）、Redis Delta 点赞计数 + CASE WHEN 批量同步
- **互动系统**：点赞/收藏 toggle、收藏夹管理、互动历史、管理端统计
- **独立管理员平台**：`/admin/*` 路由、独立登录页、控制台、用户/图片/文档/视频/空间/分类/互动/评论管理
- **审核工作流**：多步骤审批引擎 + `AuditableResource` 统一审核抽象 + 三端审批页面（用户端申请 / 空间管理员审批 / 系统管理员终审）
- **多类型扩展架构**：`ResourceRouter` 路由中枢 + `ResourceCardModel` 前端适配器 + `featureFlag` 功能开关

**后续计划**：资源共享审核工作流、视频多分辨率转码与下载、计数统计、AI 审核

## 项目截图

### 首页

![首页](./Z-picture/首页.png)

### 图片资源列表

![图片资源列表](./Z-picture/图片资源列表.png)

### 资源详情页面

![资源详情页面](./Z-picture/资源详情页面.png)

### 上传资源页面

![上传资源页面](./Z-picture/上传资源页面.png)

### 我的空间页面

![我的空间页面](./Z-picture/我的空间页面.png)

### 后台管理页面

![后台管理页面](./Z-picture/后台管理页面.png)

## 技术栈

### 前端

| 类别 | 技术 |
|------|------|
| 框架 | Vue 3、Vite、TypeScript |
| 路由/状态 | Vue Router、Pinia |
| UI | Ant Design Vue 4 |
| 图表 | ECharts / vue-echarts |
| 图片处理 | cropper-next-vue / vue-cropper、vue3-colorpicker |
| 视频播放 | hls.js（HLS 自适应码率播放） |
| 网络 | Axios（队列式 Token 刷新） |
| 文档预览 | markdown-it |
| API 生成 | `@umijs/openapi`（后端 OpenAPI spec → TypeScript 客户端） |

### 后端

| 类别 | 技术 |
|------|------|
| 语言/框架 | Java 17、Spring Boot 3.1.5 |
| ORM | MyBatis-Plus + 自定义 XML Mapper |
| 数据库 | MySQL 8 |
| 缓存 | Redis + Caffeine（多级缓存门面） |
| 鉴权 | Sa-Token（空间 RBAC）+ JWT（用户身份，双 Token 刷新） |
| 文件存储 | 腾讯云 COS（含 CI 文档预览 + 图片压缩转 WebP） |
| 视频转码 | FFmpeg（HLS 转码，策略模式可切换云点播） |
| 消息推送 | 阿里云 SMS、SMTP 邮件 |
| 实时通信 | WebSocket + LMAX Disruptor（图片协同编辑） |
| 工具库 | Hutool、Jsoup、Apache Commons Codec |
| API 文档 | Knife4j / OpenAPI 3 |

## 项目架构

```text
aiZhiKu
├── aiZhiKuResource-fronted/       # 前端 Vue 3 项目
├── aiZhiKuResource-backend/       # 后端 Spring Boot 项目
├── Z-plan/                        # 技术方案与阶段计划（58 篇）
├── Z-picture/                     # README 展示截图
└── README.md
```

### 前端架构

```text
aiZhiKuResource-fronted/src
├── access/              # 路由权限控制（ACCESS_ENUM：NOT_LOGIN / USER / ADMIN）
├── api/                 # @umijs/openapi 生成的 TypeScript 接口客户端
├── assets/              # 静态资源
├── components/          # 通用组件
│   ├── document/        #   文档组件（Card / List / SearchForm / Upload / Preview / MarkdownPreview）
│   ├── picture/         #   图片组件
│   ├── video/           #   视频组件（Card / List / SearchForm / Upload / Player）
│   ├── resource/        #   资源组件（MixedResourceList / InteractionBar / UploadTargetFloat）
│   ├── comment/         #   评论面板
│   ├── global/          #   全局导航/头部
│   ├── tag/             #   标签组件
│   ├── workflow/        #   审批组件（InstanceTable / DetailDrawer / StepTimeline / ApproveModal…）
├── constants/           # 常量（picture / document / video / resource / space / credential / wechat）
├── layouts/             # BasicLayout（用户端）+ AdminLayout（管理端）
├── pages/               # 页面
│   ├── admin/           #   管理端（Dashboard / 图片管理 / 文档管理 / 视频管理 / 空间管理 / 互动管理 / 评论管理）
│   ├── document/        #   文档页面（上传 / 详情 / 列表）
│   ├── video/           #   视频页面（上传 / 详情 / 列表）
│   ├── interaction/     #   互动页面（我的点赞 / 收藏 / 评论）
│   ├── picture/         #   图片页面
│   ├── space/           #   空间页面
│   └── user/            #   登录注册 + 绑定
├── router/              # 路由配置
├── stores/              # Pinia 状态
├── styles/              # 全局主题（CSS 变量 --az-* 前缀）
├── types/               # 前端类型（ResourceCardModel 泛型）
└── utils/               # 工具函数（resourceAdapter / documentCover / featureFlag / resourceNavigation）
```

前端采用双外壳路由：

- **用户端** `BasicLayout`：首页、资源浏览（图片/文档/视频）、上传、空间、互动
- **管理端** `AdminLayout`：独立登录页 `/admin/login`，登录后校验 `userRole === admin`

### 后端架构

```text
aiZhiKuResource-backend/src/main/java/com/yzh/aizhikuresourcebackend
├── annotation/          # @AuthCheck 权限注解 + AOP 切面
├── api/                 # 第三方 API（阿里云 AI 扩图 / 百度以图搜图 / 360 以图搜图）
├── common/              # 通用响应（BaseResponse / ResultUtils / DeleteRequest）
├── config/              # Spring Boot 配置 + auth（UserContext / JwtInterceptor）
├── constant/            # 常量（UserConstant / FileConstant / ResourceTypeEnum）
├── controller/          # 接口控制器（含 admin/ 子包 + VideoController）
├── domain/              # dto/（88 个请求体） entity/（18 个实体） vo/（41 个视图） enums/（16 个枚举）
├── exception/           # 全局异常处理（BusinessException / ErrorCode）
├── manager/             # 基础设施层
│   ├── CosManager           # COS 上传/下载/预签名/分片
│   ├── cache/               # CacheManager → CaffeineCacheManager + RedisCacheManager + CommonCacheManager
│   ├── upload/              # PictureUploadTemplate → FilePictureUpload / UrlPictureUpload
│   │   ├── document/        # DocumentUploadTemplate → FileDocumentUpload + DocumentPreviewService
│   │   └── video/           # VideoUploadTemplate → FileVideoUpload + VideoProcessingStrategy → FfmpegVideoProcessingStrategy
│   ├── spaceAuth/           # Sa-Token 空间 RBAC（StpKit / SpaceUserAuthManager / @SaSpaceCheckPermission）
│   ├── login/               # 登录策略（Password / Email / Phone）
│   ├── websocket/           # WebSocket + Disruptor 图片协同编辑
│   └── ResourceRouter       # 多类型资源路由中枢（图片 / 文档 / 视频）
├── mapper/              # MyBatis-Plus Mapper 接口（+ XML 在 resources/mapper/）
└── service/             # 业务服务层（接口 + impl/）
```

## 核心功能

### 图片资源

- 本地上传 + URL 上传
- COS CI 压缩转 WebP + 缩略图生成
- 图片编辑（名称/简介/标签/分类） + 裁剪 + AI 扩图
- 以图搜图（百度 / 360 双源）
- 审核流程（待审核 → 通过/拒绝）
- CDN 分发 + 预签名私有访问

### 文档资源（v2.1 ✅）

- 上传：`@RequestPart` MultipartFile → DocumentUploadTemplate → COS → SHA-256 秒传 → TransactionTemplate 事务落库
- 预览：PDF/DOC/DOCX → COS CI `doc-preview` HTML 嵌入；TXT/MD → CDN 或短效预签名前端渲染
- 下载：`generateDownloadUrl` 含 `assertDocumentViewable` 鉴权 → 2h 预签名 URL
- 鉴权：`assertDocumentViewable` 统一三态（公开/空间成员/所有者）
- 封面降级：后端缩略图 CI 参数可能失效 → 前端 `documentCover.ts` SVG 图标 + `@error` handler
- 管理端：审核 `DocumentReviewRequest`、删除、列表查询

### 视频资源（v3.0 ✅）

- 上传：`@RequestPart` MultipartFile + JSON → `VideoUploadTemplate` → COS 存储原始文件
- 转码：FFmpeg 策略（`@ConditionalOnProperty` 按配置激活）→ HLS（`.m3u8` + `.ts` 分片）→ COS 托管
- 播放：hls.js 前端播放器，支持 HLS 自适应码率；私有视频 CDN Type-D 时间戳鉴权
- 状态机：`TranscodeStatusEnum`（PENDING → PROCESSING → COMPLETED / FAILED）+ 审核状态
- N+1 优化：批量预加载用户信息 + `getResourceTagsBatch` 单 IN 查询标签
- 管理端：审核、删除、转码状态展示、按格式/状态筛选

### 空间体系

- 个人空间 + 团队空间（私有 / 团队）
- 空间容量统计（totalSize / totalCount / maxSize / maxCount）
- 空间成员管理（viewer / editor / admin 三级角色）
- `@SaSpaceCheckPermission` + `SpaceUserPermissionConstant` 声明式鉴权
- 空间资源分析（分类/标签/上传行为/排行）

### 标签系统

- `resource_tag` 关联表（targetType + targetId + tagId）
- Redis Set 交集查询（`tag:resources:{tagId}:{targetType}`）+ SQL `GROUP BY HAVING COUNT(DISTINCT)` 降级
- 标签共现网络（Redis ZSet 双向加权）
- 定时重建（`rebuildAllTagResourceSets` 每小时）
- `ResourceRouter` 扩展后文档/视频资源自动接入

### 审核工作流（🆕）

- **统一审核抽象**：`AuditableResource` 接口统一 Picture/Document/Video 的审核逻辑
- **三段式审核判定**：公共库非管理员 → 待审；团队空间私有 → 自动通过；团队空间共享 → 待审
- **工作流引擎**：`WorkflowServiceImpl` 驱动多步骤审批（公共库直审 / 团队空间两级审批），`@TransactionalEventListener` 事件驱动资源状态回写
- **三端审批页面**：用户端 `MyWorkflowPage`（申请/撤回）· 空间管理端 `SpaceWorkflowApprovalPage`（审批/统计）· 系统管理端 `WorkflowManagePage`（全部实例/定义管理/统计）
- **审批体验**：审核原因必填 + 快捷模板标签 + 二次确认弹窗 + 审批后即时刷新

### 互动体系

| 功能 | 实现 |
|------|------|
| 点赞 | Redis delta INCR/DECR + `CASE WHEN` 批量同步（评论点赞 72h TTL，资源点赞 2h TTL） |
| 收藏 | 收藏夹 CRUD + 默认收藏夹 + toggle 操作 |
| 评论 | 三层树结构（depth ≤ 2）+ 逻辑删除 + rootId 子树查询 + 子回复分页 |
| 评论点赞 | 独立 `comment_like` 物理删除 + Redis delta |
| 互动历史 | 我的点赞/收藏/评论统一页面 + 筛选 |
| 管理端 | 互动记录/资源统计/评论审核 + 同步工具 |

### 独立管理员平台

- `/admin/login` 独立登录页
- `/admin/dashboard` 控制台
- 用户管理、图片管理、**文档管理**、**视频管理**、空间管理、空间分析
- 分类管理（树形 CRUD + 状态开关 + 资源数同步）
- 互动管理（互动记录 / 资源统计）、评论管理（审核 / 同步）
- 待开发入口：AI 审核、系统监控

### 用户认证体系

- 密码登录（BCrypt + 旧 MD5 兼容升级）
- 邮箱登录（SMTP 验证码）
- 手机号登录（阿里云 SMS 验证码）
- 微信公众号 QR 登录（轮询模式 + 事件回调）
- 手机/邮箱/微信绑定与解绑
- JWT 双 Token（access 2min localStorage + refresh 7d HttpOnly cookie，队列式无感刷新）

## 快速开始

### 环境要求

- Node.js 18+
- JDK 17+
- Maven 3.8+
- MySQL 8+
- Redis

### 后端启动

```bash
cd aiZhiKuResource-backend

# 需要准备 MySQL 数据库 + Redis + COS 等配置
mvn spring-boot:run
# → http://localhost:9527/api
# → Knife4j API 文档：http://localhost:9527/api/doc.html
```

### 前端启动

```bash
cd aiZhiKuResource-fronted
npm install
npm run dev
# Vite 代理 /api → localhost:9527
```

### 前端构建

```bash
npm run build-only    # 跳过 vue-tsc 类型检查（推荐）
npm run build         # 含 vue-tsc（历史类型问题可能导致失败）
```

### 生成 API 客户端

```bash
# 确保后端在 localhost:9527 运行
cd aiZhiKuResource-fronted
npm run openapi
# 从后端 OpenAPI spec 生成 src/api/ 下的 TypeScript 客户端
```

## 常用页面

```text
# 用户端
/                         首页（混合资源列表：图片 + 文档 + 视频）
/picture/:id              图片详情
/document/:id             文档详情
/video/:id                视频详情
/add_picture              上传图片
/add_document             上传文档
/add_video                上传视频
/documents                文档列表
/videos                   视频列表
/my_space                 我的空间
/space/:id                空间详情
/search_picture           以图搜图
/my/likes                 我的点赞
/my/favorites             我的收藏
/my/comments              我的评论
/interaction/workflow     我的审批申请
/space/:id/approval       空间审批中心
/about                    关于页面

# 管理端（/admin/*）
/admin/login              管理员登录
/admin/dashboard          控制台
/admin/userManage         用户管理
/admin/pictureManage      图片管理
/admin/documentManage     文档管理
/admin/videoManage        视频管理
/admin/spaceManage        空间管理
/admin/spaceAnalyze       空间分析
/admin/categoryManage     分类管理
/admin/interactionManage  互动管理
/admin/commentManage      评论管理
/admin/workflow           审批管理（实例 + 记录 + 统计）
/admin/workflow-definition 审批定义管理
```

## 后续规划

- **视频多分辨率转码**：FFmpeg 转 360p/720p/1080p 多清晰度 + 自适应码率切换（方案见 `Z-plan/D-upgrade/video/FFmpeg策略开发细节.md` P2 部分）
- **视频下载功能**：保留原始文件 + 鉴权下载预签名 URL
- **计数统计**：资源浏览量/下载量 Redis delta 递增 + 定时回写（方案已写，见 `Z-plan/D-upgrade/document/文档查看下载计数方案.md`）
- **AI 审核**：多 Agent 并行审核（文本 + 图片 + 综合评估）
- **标签清理**：`removeResourceTags` 删除资源时清理 `resource_tag` 关联
- 评论通知（`comment_message` 表已设计）
- 举报处理（`report` 表已设计）
- 后台统计看板接入真实数据

---

*项目持续迭代中，文档方案位于 `Z-plan/` 目录。*
