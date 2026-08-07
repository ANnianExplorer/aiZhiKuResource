# aiZhiKuResource

<div align="center">
  <img src="https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.1.5-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/Vue-3.x-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 3" />
  <img src="https://img.shields.io/badge/TypeScript-5.x-3178C6?logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8" />
  <img src="https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white" alt="Redis" />
  <img src="https://img.shields.io/badge/Tencent_COS-文件存储-0052CC?logo=tencentqq&logoColor=white" alt="COS" />
  <img src="https://img.shields.io/badge/Tencent_IMS-内容审核-0052CC?logo=tencentqq&logoColor=white" alt="IMS" />
  <img src="https://img.shields.io/badge/AI多Agent-审核编排-8A2BE2" alt="Multi Agent" />
  <img src="https://img.shields.io/badge/Spring_AI-1.1.2-6DB33F?logo=spring&logoColor=white" alt="Spring AI" />
  <img src="https://img.shields.io/badge/Spring_AI_Alibaba-1.1.2.2-FF6A00?logo=alibabacloud&logoColor=white" alt="SAA" />
</div>

<br />

<div align="center">
  <img src="https://img.shields.io/badge/类型-图片_+_文档_+_视频-8A2BE2" alt="resource types" />
  <img src="https://img.shields.io/badge/行数-~94K-333?logo=codefactor&logoColor=white" alt="code lines" />
  <img src="https://img.shields.io/badge/文件-~669-333?logo=files&logoColor=white" alt="files" />
  <img src="https://img.shields.io/badge/文档-80_篇-0B8043?logo=readthedocs&logoColor=white" alt="docs" />
  <img src="https://img.shields.io/badge/标签-v9.1-FF6600" alt="version" />
</div>

<br />

<div align="center">
  <img src="https://img.shields.io/badge/Redisson-分布式锁-DC382D?logo=red&logoColor=white" alt="Redisson" />
  <img src="https://img.shields.io/badge/审核工作流-多步骤审批-F7931E" alt="workflow" />
  <img src="https://img.shields.io/badge/Spring_Event-事务事件驱动-6DB33F?logo=spring&logoColor=white" alt="Spring Event" />
  <img src="https://img.shields.io/badge/WebSocket-实时协作-4FC08D" alt="WebSocket" />
  <img src="https://img.shields.io/badge/LMAX_Disruptor-无锁环形缓冲-00BFFF" alt="Disruptor" />
  <img src="https://img.shields.io/badge/布隆过滤器-防穿透-0B8043" alt="Bloom Filter" />
  <img src="https://img.shields.io/badge/三级缓存-Caffeine_+_Redis-0052CC" alt="cache" />
  <img src="https://img.shields.io/badge/模板方法-上传模板-6DB33F" alt="Template Method" />
  <img src="https://img.shields.io/badge/策略模式-转码_+_登录-8A2BE2" alt="Strategy" />
  <img src="https://img.shields.io/badge/门面模式-三级缓存-00BFFF" alt="Facade" />
  <img src="https://img.shields.io/badge/事件驱动-工作流_+_Disruptor-F7931E" alt="Event Driven" />
  <img src="https://img.shields.io/badge/AOP切面-权限_+_分布式锁-0052CC" alt="AOP" />
  <img src="https://img.shields.io/badge/适配器模式-资源卡片统一-0B8043" alt="Adapter" />
  <img src="https://img.shields.io/badge/责任链-登录策略-FF6600" alt="Chain" />
  <img src="https://img.shields.io/badge/Switch路由-资源中枢-DC382D" alt="Switch Router" />
  <img src="https://img.shields.io/badge/代理模式-缓存门面-4FC08D" alt="Proxy" />
  <img src="https://img.shields.io/badge/Resilience4j-熔断降级-DC382D" alt="Circuit Breaker" />
  <img src="https://img.shields.io/badge/违规复核-人工闭环-0B8043" alt="Appeal" />
</div>

AI 智库资源网站，一个支持图片、文档和视频的**多类型资源管理、共享与治理平台**，面向个人与团队。

<br />

## 技术亮点

### 资源扩展架构

| 亮点 | 说明 |
|------|------|
| **ResourceRouter 路由中枢** | `switch(ResourceTypeEnum)` 统一路由图片/文档/视频，`getResourceInfo` / `getResourceInfoBatch` / `searchResourceIds` 三个入口覆盖标签查询、评论关联、互动数据全部场景——新增资源类型**只加 case 分支，不改调用方** |
| **ResourceCardModel 泛型适配器** | 前端 `ResourceCardModel<T>` 统一卡片模型，`pictureToResourceCard` / `documentToResourceCard` / `videoToResourceCard` 各自适配 + `mergeResourceCards` 时间排序混排，`MixedResourceList.vue` 一套组件渲染多种资源 |
| **featureFlag 功能开关** | `isFeatureReady(type)` 基于 `Set` 判断，未完成类型注释掉即全局隐藏，导航/上传/搜索联动——未完成功能零泄露 |

### 文档模块

| 亮点 | 说明 |
|------|------|
| **三层鉴权统一入口** | `assertDocumentViewable(document, viewerId)` 被 `GET /get/vo`、`GET /preview/url`、`GET /download/url` 三端点共用——公开资源游客可看、空间内走 Sa-Token RBAC、私有仅所有者，一处修改全局生效 |
| **三态 URL 分发** | `FileAccessService` 按场景路由：公开 → CDN 直链（永久）、私有下载 → COS 预签名（2h）、私有预览 → COS CI 预签名（30min）、Office → `doc-preview` HTML 服务端渲染——杜绝裸 URL 泄露 |
| **上传 = 新增 + 修改合一** | `uploadDocument` 同时处理新建和修改：`request.id` 为空则新增，非空则加载旧记录、校验空间一致性、差值更新容量、afterCommit 删旧 COS 文件——一个接口覆盖两种场景 |
| **SVG 封面降级链** | `getDocumentCoverUrl()` → `isBrowserLoadableUrl`（缩略图可用则直接用）→ `DOCUMENT_COVER_BY_FORMAT`（按格式返回 SVG 图标）→ `DEFAULT_DOCUMENT_COVER`（兜底）——三段降级保证封面永不缺失 |

### 视频模块

| 亮点 | 说明 |
|------|------|
| **模板方法 + 策略模式** | `VideoUploadTemplate`（抽象模板）→ `FileVideoUpload`（文件上传实现）；`VideoProcessingStrategy`（策略接口）→ `FfmpegVideoProcessingStrategy`（FFmpeg 实现，`@ConditionalOnProperty` 按配置激活）——上传与转码解耦，切换云点播只需加一个策略类 |
| **FFmpeg HLS 转码** | 上传原始视频 → COS 存储 → FFmpeg 转码为 HLS（`.m3u8` + `.ts` 分片）→ COS 托管 → CDN 分发——浏览器通过 hls.js 播放，支持自适应码率 |
| **CDN Type-D 时间戳鉴权** | 私有视频 HLS 播放使用 CDN Type-D 鉴权（一次签名覆盖 `.m3u8` + 所有 `.ts` 分片），而非逐对象预签名——播放体验流畅，安全性不降 |
| **转码状态机** | `TranscodeStatusEnum`（PENDING → PROCESSING → COMPLETED / FAILED） + 失败重试（最多 3 次，指数退避）——前端按状态展示转码进度遮罩 |
| **N+1 查询优化** | `getVideoVOPage` 批量预加载用户信息 + `ResourceTagService.getResourceTagsBatch` 单 IN 查询获取所有视频标签 |

### 审核工作流体系（🆕）

| 亮点 | 说明 |
|------|------|
| **AuditableResource 统一审核抽象** | Picture/Document/Video 三个 Entity 实现同一接口，`ReviewService.fillReviewInfo()` 三段式判定：公共库管理员自动通过/非管理员待审、团队空间非 SHARED 自动通过、团队空间 SHARED 待审——统一三资源审核入口 |
| **多步骤工作流引擎** | `WorkflowServiceImpl` 驱动审批流程（公共库直审 / 团队空间两级审批），`WorkflowInstance` 追踪当前步骤、审批记录、AI 建议；`pendingKey` 生成列+唯一索引防止重复实例 |
| **事件驱动资源回写** | `@TransactionalEventListener(phase = AFTER_COMMIT)` + `@Transactional(REQUIRES_NEW)`——工作流事务提交后才更新资源审核状态，二者互不干扰 |
| **三端审批页面** | 用户端 `MyWorkflowPage`（申请/撤回）· 空间管理端 `SpaceWorkflowApprovalPage`（审批/统计）· 系统管理端 `WorkflowManagePage`（全部实例/定义管理/统计）——覆盖完整审批链路 |
| **审核统计与定义管理** | `GET /admin/workflow/instance/stats` 聚合统计 + `WorkflowDefinition` 模板 CRUD（步骤可配置、启用/停用、按范围筛选） |

### AI 内容安全四层防御（🆕）

| 亮点 | 说明 |
|------|------|
| **Layer 0：腾讯云 IMS 轻扫** | 图片上传即扫、视频转码完成"物化即扫"（private 也扫）；Block → `rejectResource` 标记审核不通过（reviewMessage=IMS 标签中文翻译）+ 微信推送属主，Review → 落库待 Layer 2 复核；IMS 熔断 → `@CircuitBreaker`（Resilience4j）+ 补扫队列（**载荷仅存 `type:id:scanType`，补扫时查实体 + `resolveAccessUrl` 现场重建新鲜 URL**——私有资源预签名 2h 过期是 ImageDownloadError 死循环根因，已重构根治）+ qwen-vl 视觉降级 |
| **Layer 1：敏感词 DFA** | Trie 树 O(n) 单遍扫描（谐音归一化 + 干扰字符跳过），评论发表/编辑双入口拦截 + `SensitiveWordTool` 作为内容安全 Agent 的内联工具，Redis 广播热更新 |
| **Layer 2：多 Agent 审核** | qwen-max 三子 Agent **并行**（内容安全 / 元信息 / 多模态视觉）→ DeepSeek 决策 Agent 打破同源偏见 → Java 执行层阈值保底（auto-approve 0.85 / auto-reject 0.9）；单 Agent 失败降级 Review(0.5) failed 标记，≥2/3 失败直接转人工；`normalizeSuggestion` 大小写归一化（LLM 输出 Pass/Block/Review 落库统一小写，统计页子 Agent 行修复） |
| **Layer 3：人工工作流闭环** | AI 以系统用户（id=1L）身份 approve/reject/escalate，悲观锁防并发，摘要回填 `workflow_instance`；`aiVerdict/aiAvgConfidence/aiAuditSummary` 三字段**仅系统管理员可见**（后端 `isAdminViewer` 门控 + 前端角色渲染双保险） |
| **违规日志 + 复核申请闭环** | `content_violation_log` 违规日志（IMS 标签中文化 `ImsLabelEnum`、子标签/置信度/requestId 透传）→ 管理端分页/恢复；用户端"我的违规"页可**申请人工复核**（`content_violation_appeal`，pendingKey 生成列 + 唯一索引防并发）→ 管理员同意恢复（复用 `restoreResource` REJECT→PASS）/ 驳回留 remark → 微信通知；详情按需加载（列表与详情分离） |
| **Review 级复核调度（决策 B）** | Review 级疑似违规**不入 Redis 队列**（查表比队列可靠）：`ContentViolationRecheckScheduler` 每 5 分钟扫 `content_violation_log`（recheckStatus 占坑防并发）→ 触发 Layer 2 深度复核（phase=ims_review）→ 按 finalVerdict 闭环：auto_reject 标记 + 推送 / escalate 推管理员 / auto_approve 留档 |
| **AI 审核管理端** | 审核记录页（列表列裁剪 + 7 筛选 + 详情抽屉 + Agent 卡片降级标注）+ 统计页（每日裁决堆叠柱、置信度分桶线、子 Agent 表格、**置信度×最终裁决交叉分析图**——低置信度出现 auto_approve 即异常信号） |

### 内容安全（敏感词过滤）

| 亮点 | 说明 |
|------|------|
| **DFA Trie 高性能过滤** | `SensitiveWordFilter` 基于 Trie 树 O(n) 单遍扫描，`volatile` 根引用 + copy-on-write 全量重建——热更新与并发读互不阻塞；支持**谐音归一化**（"色青"→"色情"）与**干扰字符跳过**（空格/符号/单字插入） |
| **Redis 广播热更新** | 管理端增删改 → 失效分布式缓存 → `reload()` 全量重建 Trie → `aiZhiKu:sensitive-word:reload` 频道广播，集群所有实例同步生效；监听器只重建不广播，避免广播死循环 |
| **双策略引擎** | strategy=1 直接拒绝（命中即报错）/ strategy=2 替换放行（替换为 `**` 入库）——评论**发表与编辑**双入口拦截，私有方法复用 |
| **1803 词种子词库** | `sql/init_sensitive_word_data.sql`：色情/赌博/毒品/暴恐武器/诈骗灰产/邪教/违禁交易/辱骂/广告引流/网络黑话 11 类，拒绝 804 / 替换 999——政治与领导人名类用替换策略防误伤知识库内容 |
| **管理端词库管理** | `/admin/sensitiveWordManage`：分页/搜索/新增/编辑/启停/删除，openapi 生成客户端直连，热更新即时生效 |

### 空间宇宙图谱（成员管理可视化）

| 亮点 | 说明 |
|------|------|
| **星球化空间视图** | `/admin/spaceMemberManage` 把全部空间映射为宇宙星球：形状=空间类型（私有圆/团队五角星）、大小=资源数（对数映射）、颜色=空间等级（项目莫兰迪三色）——黄金角螺旋布局自动防重叠 |
| **自由探索交互** | 滚轮缩放（鼠标锚点）、拖拽平移视图、**单星球拖动 + localStorage 位置记忆**（刷新布局不丢）；Canvas 粒子背景随鼠标连线/排斥 |
| **零后端改动全量数据** | `POST /spaceUser/list` 空 body 调用——`@SaSpaceCheckPermission` 在请求上下文为空时返回 ADMIN 权限，一次请求拿到全库成员，前端按 spaceId 分组 |
| **成员下钻** | 点击星球弹窗展示成员（角色标签/加入时间）+ 创建者；点击成员名跳转用户管理页并**预填搜索条件**（route.query 驱动） |

### 缓存系统

| 亮点 | 说明 |
|------|------|
| **三级缓存门面** | `CacheManager` 接口 → `CaffeineCacheManager`（L1 本地热数据）+ `RedisCacheManager`（L2 分布式）+ `CommonCacheManager`（统一 facade）——业务层只依赖 `CommonCacheManager`，LOCAL/DISTRIBUTED/BOTH 三种策略按需切换 |
| **布隆过滤器防穿透** | `ResourceExistenceBloomFilter` 在 `ResourceRouter.getResourceInfo()` 前做"一定不存在"拦截，避免无效 ID 打穿缓存直击 DB；`@PostConstruct` 异步初始化 + `@Scheduled` 兜底扫描补齐遗漏数据 |
| **缓存击穿/雪崩防护** | Caffeine `get(key, mappingFunction)` 原子加载防止击穿；`expireMinutes` 追加 ±10%~20% 随机扰动，避免同一批数据集中失效雪崩；秒传锁改用不指定租期的 `lock()` 触发看门狗自动续期 |
| **Redis Delta + CASE WHEN 回写** | 点赞/评论点赞/资源查看/标签计数统一模式：高频写操作只 INCR Redis key（带 TTL），定时任务 `drainCounters` 后一条 `CASE WHEN` SQL 批量同步——避免高频 UPDATE 击穿 DB |
| **Redis WAL 增量可靠性** | Delta 计数器增加独立 WAL key 保存增量快照，解决 `@Transactional` 无法覆盖 Redis 操作的原子性问题——确保 DB 同步失败后可恢复 |

### 标签系统

| 亮点 | 说明 |
|------|------|
| **全量替换 + Redis 增量同步** | `setResourceTags` 单事务内完成"删旧关联 → 插新关联 → Redis delta 增减 → 共现对更新"四步——保证 DB 与 Redis 计数最终一致 |
| **标签共现网络** | 打标时对标签对 `(a, b)` 双向 `ZINCRBY tag:related:{a} 1 b`，30 天 TTL 自动过期冷数据——`ZREVRANGE` 取 Top-N 相关标签支撑"相关推荐"功能 |
| **定时全量重建** | `rebuildAllTagResourceSets` 每小时从 `resource_tag` 表全量重建 `SET tag:resources:{tagId}:{targetType}`，修复 Redis 与 DB 不一致——Set 用于交集查询加速 |

### 事务与并发

| 亮点 | 说明 |
|------|------|
| **TransactionTemplate 严格分层** | COS 上传（IO，事务外）→ Redisson 分布式锁 + SHA-256 秒传判定 → 事务内 DB 落库 + 空间原子操作 → `TransactionSynchronization.afterCommit` 异步删旧文件——杜绝"删了文件但 DB 回滚"和"DB 写成功但文件残留"两种不一致 |
| **SHA-256 秒传** | 上传时计算文件 SHA-256 → `RedissonClient.getLock(CAS_LOCK_PREFIX + sha256)` → 查同用户是否已有相同哈希文件 → 有则复用 URL 并删除新上传的 COS 对象——并发上传同一文件时只有第一个落库，其余秒返回 |
| **SQL 层原子容量约束** | `UPDATE space SET totalSize = totalSize + #{delta}, totalCount = totalCount + #{count} WHERE id = #{spaceId}`——check-then-act 合并为一条原子 UPDATE，InnoDB 行级锁天然防超容量，无需分布式锁 |
| **空间配额 TOCTOU 修复** | 三类资源的空间校验统一走 `spaceService.updateSpaceUsedSize` 原子增减，替换原 check-then-act 模式，根除读写竞态 |
| **@DistributedScheduledLock 集群互斥** | 自定义注解 + AOP 切面，基于 Redisson `tryLock` 确保定时任务在多实例下只执行一次——已应用于布隆过滤器扫描、标签重建、微信推送重试、旧记录清理 |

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

### 通知推送

| 亮点 | 说明 |
|------|------|
| **微信模板消息推送** | 基于 WxJava `WxMpTemplateMsgService`，审核通过/拒绝/待审批/撤回全链路推送，`@Async("notificationExecutor")` 异步执行、静默降级 |
| **幂等去重** | 业务层 `alreadyPushed()` 快速路径 + DB 层 `uk_biz_event` 唯一约束兜底——双重保证不会重复推送 |
| **指数退避重试** | 失败后按 5min → 15min → 30min 递增重试，最多 3 次；`WechatPushScheduledTask` 每 10 分钟扫描待重试记录 |
| **Mock 模式** | `wechatMpConfig.isMockEnabled()` 开关，本地开发跳过真实微信 API 调用，日志打印推送内容 |

### 前端工程

| 亮点 | 说明 |
|------|------|
| **OpenAPI 自动生成客户端** | `npm run openapi` → `@umijs/openapi` 读取后端 Knife4j spec → 生成 `src/api/` 下 TypeScript 类型 + 请求函数——前后端接口契约自动同步，杜绝手写 API 层 |
| **axios 队列式 Token 刷新** | 首个 401 → 发起 `/user/refresh-token`，并发 401 排队等待→拿到新 token 后批量重放——多标签页同时过期不触发多次刷新 |
| **双外壳路由** | `BasicLayout`（用户端资源浏览/上传/空间/互动）+ `AdminLayout`（管理端 `/admin/*`）——`router.beforeEach` 按 `meta.layout` 分发，`meta.access` 控制 NOT_LOGIN / USER / ADMIN 三级权限 |
| **CSS 变量主题体系** | `--az-*` 前缀变量（`--az-text-primary` / `--az-surface-muted` / `--az-border-subtle` 等）——全局统一换肤，毛玻璃卡片风格一致性保证 |

---

## 项目数据

| 指标 | 数值 |
|------|------|
| 开发周期 | 2026.04.11 — 2026.08.07（4 个月） |
| Git 提交 | **118** 次 |
| 版本迭代 | **9 个大版本、97 个标记版本**（v1.0 → v9.1，Upgrade1.0 → Upgrade5.9） |
| 后端代码 | **499 个文件，49,836 行**（Java 460/45,386 + XML Mapper/yml 30/1,829 + SQL 6/2,512 + 测试 3/109） |
| 前端代码 | **170 个文件，44,113 行**（Vue 111/36,406 + TS 57/7,410 + CSS 2/297） |
| 源码小计 | **~669 个文件，≈93,900 行** |
| 方案文档 | **80 篇，≈63,000 行**（Z-plan/ 全部技术方案与阶段记录） |
| **项目总计** | **≈157,000 行** |

### 后端分层

| 分层 | 数量 |
|------|------|
| Controller | 26（用户端 14 + 管理端 9 + 空间端 3） |
| Service 接口 | 37 |
| Service 实现 | 31 |
| Mapper 接口 / XML | 24 + 24 |
| Entity | 28 |
| DTO | 113 |
| VO | 49 |
| Enum | 23 |
| Event | 5 |
| Manager | 51（COS / 缓存 / 上传模板 / 空间认证 / 登录策略 / WebSocket / 资源路由） |
| Config / AOP / Annotation | 21 |
| AI 审核引擎 | 17（ai/audit 15 + ai/sensitive 2） |
| 第三方 API 封装 | 13 |
| Utils | 7 |

### 前端分层

| 分层 | 数量 |
|------|------|
| Pages | 47（用户端 25 + 管理端 22） |
| Components | 57（workflow 8 / resource 7 / analyze 6 / tag 6 / aiAudit 1 / picture 4 / video 3 / document 3 / login 3 / global 2 / common 1 / upload 1） |
| Utils / Constants / Types / Stores | 20+（constants 13 个模块） |
| API（OpenAPI 生成） | 自动同步 |

---

## 项目定位

`aiZhiKuResource` 从"图片资源管理"起步，已扩展为**图片 + 文档 + 视频的三类型资源平台**，并为模板/素材/AI 资源预留完整架构。

### 当前已落地

| 领域 | 功能 | 状态 |
|------|------|------|
| **图片资源** | 上传（文件/URL）、编辑、裁剪、AI 扩图、双源以图搜图、CDN 分发、审核 | ✅ 已完成 |
| **文档资源** | 上传（秒传 + TransactionTemplate）、编辑、鉴权、预览（PDF/DOC/DOCX CDN/COS CI）、下载预签名、审核 | ✅ v2.1 完成 |
| **视频资源** | 上传（模板方法 + 策略模式）、FFmpeg HLS 转码、hls.js 播放、CDN Type-D 鉴权、转码状态机（含失败重试）、审核 | ✅ v3.0 完成 |
| **空间体系** | 个人/团队空间 CRUD、成员管理（viewer/editor/admin 三级）、容量原子增减、资源空间分析（ECharts + 词云） | ✅ 已落地 |
| **标签系统** | `resource_tag` 关联表、Redis Set 交集查询、共现网络 ZSet、定时全量 rebuild、标签 CRUD + 热点排行 + 词云 | ✅ 已落地 |
| **评论系统** | 三层树结构（parentId/rootId/depth ≤ 2）、Redis Delta 点赞计数 + CASE WHEN 批量同步、子回复分页、管理端审核 | ✅ 已落地 |
| **互动系统** | 点赞/收藏 toggle、收藏夹 CRUD（含默认收藏夹）、互动历史统一页面 | ✅ 已落地 |
| **三级缓存** | Caffeine（L1）+ Redis（L2）+ CommonCacheManager 门面、布隆过滤器防穿透、TTL 随机扰动防雪崩 | ✅ 已落地 |
| **多体系登录** | 密码/邮箱/手机号/微信扫码四种登录方式、BCrypt 密码平滑升级、JWT 双 Token 无感刷新、策略模式扩展 | ✅ 已落地 |
| **审核工作流** | `AuditableResource` 统一审核抽象、多步骤审批引擎（公共库直审/团队空间两级审批）、三端审批页面、事件驱动资源回写 | ✅ v5.0 完成 |
| **微信通知推送** | 审核结果/待审批/撤回全链路推送、幂等去重、指数退避重试、Mock 模式、定时清理 | ✅ v9.0 完成 |
| **集群基础设施** | `@DistributedScheduledLock` 注解 + AOP 分布式定时锁、布隆过滤器启动异步灌入 + 定时扫描兜底、秒传锁看门狗自动续期 | ✅ 已落地 |
| **独立管理员平台** | `/admin/*` 独立路由、控制台、用户/图片/文档/视频/空间/分类/互动/评论/工作流/工作流定义/敏感词/空间分析/成员图谱/AI 审核记录/审核统计/违规日志/复核申请管理 | ✅ 已落地 |
| **敏感词内容安全** | DFA Trie + 谐音归一化 + 干扰字符跳过、Redis 广播热更新、双策略（拒绝/替换）、评论发表+编辑拦截、1803 词种子词库、管理端词库管理 | ✅ 2026-08-04 |
| **空间宇宙图谱** | 管理端成员管理可视化：星球化空间视图（形状/大小/颜色映射）、缩放/拖拽/单星球拖动记忆、粒子交互背景、成员与权限弹窗下钻 | ✅ 2026-08-04 |
| **AI 内容安全四层防御** | Layer 0 腾讯云 IMS 轻扫（图片/视频物化即扫、熔断补扫队列 + qwen-vl 降级）→ Layer 1 敏感词 DFA（评论拦截 + Agent 内联）→ Layer 2 多 Agent 审核（qwen-max 三子 Agent → DeepSeek 决策 → Java 阈值保底）→ Layer 3 人工工作流闭环（AI 系统用户 approve/reject/escalate）；违规日志 + 管理端恢复 + 用户端"我的违规" | ✅ v10.0 2026-08-06 |
| **违规复核申请闭环** | 用户对 IMS/AI 误判可申请人工复核（pendingKey 唯一索引防并发）、管理端同意恢复/驳回留 remark、微信通知、状态跟踪；Review 级由 `ContentViolationRecheckScheduler` 查表驱动 Layer 2 复核（决策 B） | ✅ v10.0 2026-08-07 |
| **AI 审核管理端** | 审核记录页（列表列裁剪 + 7 筛选 + 详情抽屉 + Agent 卡片）+ 统计页（每日裁决/置信度分桶/子 Agent 表格/**置信度×裁决交叉分析**）；工作流 AI 预审三字段仅系统管理员可见 | ✅ v10.0 2026-08-07 |

### 后续计划

- **视频多分辨率转码**：FFmpeg 转 360p/720p/1080p 多清晰度 + 自适应码率切换（方案见 `Z-plan/D-upgrade/video/FFmpeg策略开发细节.md` P2 部分）
- **视频下载功能**：保留原始文件 + 鉴权下载预签名 URL
- **计数统计**：资源浏览量/下载量 Redis delta 递增 + 定时回写（方案已写，见 `Z-plan/D-upgrade/document/文档查看下载计数方案.md`）
- **标签清理**：`removeResourceTags` 删除资源时清理 `resource_tag` 关联
- **通知中心**：站内信收件箱 + 评论通知 + 系统通知（`comment_message` / `report` 表已设计）
- **消息中心**：统一通知系统收件箱 + 6 种通知类型 + 未读数缓存
- **后台统计看板**：接入真实数据
- **API 限流**：Sentinel 四层限流防护

---

## 迭代历程

### 版本演化

```text
v1.0                      图片资源管理（上传/编辑/CDN 分发）
v2.x                      文档模块（上传/预览/鉴权）、独立管理员平台
v3.x                      视频模块（FFmpeg HLS 转码/CDN Type-D/播放器）
v4.x                      多体系登录（密码/邮箱/手机/微信）、双 Token 无感刷新
v5.x                      工作流审核（AuditableResource/多步骤审批引擎/三端页面）
v6.x - v7.x               缓存门面改造、评论互动完善、API 优化
v8.x                      缓存一致性（布隆过滤器/分布式锁/雪崩防护）
v9.x                      微信推送通知、集群定时锁增强、敏感词内容安全（DFA）、空间宇宙图谱
v10.x                     AI 内容安全四层防御（IMS 轻扫/多 Agent 审核/违规复核闭环）
```

### 里程碑

| 版本 | 时间 | 核心内容 |
|------|------|----------|
| **v1.0** | 2026-04 | 图片 CRUD + 上传/CDN 分发，项目初始化 |
| **v2.1** | 2026-05 | 第三阶段与管理员平台：独立 AdminLayout、控制台、用户/空间管理、UI 改造（毛玻璃卡片风格） |
| **v3.0** | 2026-05 | 文档模块完整落地：上传（秒传 + TransactionTemplate）、COS CI 预览、CDN/COS 预签名双态 URL 分发、三层鉴权统一入口 |
| **v4.0** | 2026-06 | 多体系登录架构：JWT 双 Token（access + refresh，队列式无感刷新）、策略模式（密码/邮箱/手机登录）、BCrypt 平滑升级 |
| **v5.0** | 2026-06 | 微信扫码登录（轮询模式 + 事件回调）、邮箱/手机号登录完善、账号绑定体系（user_oauth 表） |
| **v6.0** | 2026-06 | 评论系统完整落地（三层树结构、rootId 查询优化、子回复分页、管理端审核）、互动功能（点赞/收藏/收藏夹 CRUD）|
| **v7.0** | 2026-06~07 | 标签系统（CRUD + Redis Set 交集 + 共现网络 + 定时 rebuild + 热点排行 + 词云）、分类系统（树形 CRUD + 资源数同步）|
| **v8.0** | 2026-07 | 视频模块完整落地（模板方法 + FFmpeg HLS 转码 + 策略模式 + CDN Type-D + 转码状态机 + 审核）、文档/视频全面 CRUD、三级缓存门面（Caffeine + Redis + CommonCacheManager）、ResourceRouter 路由中枢 |
| **v9.0** | 2026-07 | 审核工作流引擎完整落地（AuditableResource + WorkflowServiceImpl + 三端审批页面 + 事件驱动）、缓存一致性增强（布隆过滤器、TTL 随机化、看门狗自动续期）、@DistributedScheduledLock 集群互斥、空间配额 TOCTOU 修复、微信推送通知全链路 |
| **v9.1** | 2026-08 | 敏感词内容安全（DFA Trie + 谐音归一化 + Redis 广播热更新 + 1803 词词库 + 管理端词库管理）、空间宇宙图谱（星球化成员管理可视化） |
| **v10.0** | 2026-08 | AI 内容安全四层防御：Layer 0 腾讯云 IMS 轻扫（熔断补扫队列 + qwen-vl 降级）→ Layer 1 敏感词 DFA → Layer 2 多 Agent 审核（qwen-max 三子 Agent → DeepSeek 决策 → Java 阈值保底）→ Layer 3 人工工作流闭环；违规日志/复核申请闭环（微信通知）/AI 审核记录与统计页/AI 预审管理员门控；IMS 标签中文化、熔断队列载荷瘦身（预签名过期死循环根治） |

---

## 项目截图

### 用户端

![登录页支持四种登录](./Z-picture/登录页支持四种登录.png)

![公共空间资源](./Z-picture/公共空间资源.png)

![上传资源](./Z-picture/上传资源.png)

![资源详情](./Z-picture/资源详情.png)

![文档详情](./Z-picture/文档详情.png)

![视频详情](./Z-picture/视频详情.png)

![评论点赞](./Z-picture/评论点赞.png)

![我的收藏](./Z-picture/我的收藏.png)

![我的评论](./Z-picture/我的评论.png)

![我的违规申请复核](./Z-picture/我的违规申请复核.png)

![审批申请](./Z-picture/审批申请.png)

![个人信息页面](./Z-picture/个人信息页面.png)

### 管理端

![工作流审批](./Z-picture/工作流审批.png)

![审批明细](./Z-picture/审批明细.png)

![AI审核](./Z-picture/AI审核.png)

![审核统计](./Z-picture/审核统计.png)

![内容违规管理](./Z-picture/内容违规管理.png)

![上传复核管理](./Z-picture/上传复核管理.png)

![敏感词管理](./Z-picture/敏感词管理.png)

![标签管理](./Z-picture/标签管理.png)

![分类管理](./Z-picture/分类管理.png)

![空间分析](./Z-picture/空间分析.png)

![空间成员宇宙面板](./Z-picture/空间成员宇宙面板.png)

---

## 技术栈

### 前端

| 类别 | 技术 |
|------|------|
| 框架 | Vue 3、Vite、TypeScript |
| 路由/状态 | Vue Router、Pinia |
| UI | Ant Design Vue 4 |
| 图表 | ECharts / vue-echarts |
| 图片处理 | cropper-next-vue、vue3-colorpicker |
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
| 缓存 | Redis 7 + Caffeine（三级缓存门面：L1 本地 + L2 分布式 + 统一 facade） |
| 鉴权 | Sa-Token（空间 RBAC）+ JWT（用户身份，双 Token 无感刷新） |
| 文件存储 | 腾讯云 COS（含 CI 文档预览 + 图片压缩转 WebP） |
| 视频转码 | FFmpeg（HLS 转码，策略模式可切换云点播） |
| 消息推送 | 微信模板消息（WxJava）、阿里云 SMS、SMTP 邮件 |
| 内容安全 | 腾讯云 IMS 图片审核（Layer 0 轻扫 + 熔断降级）+ DFA 敏感词（Trie + 谐音归一化 + Redis 广播热更新） |
| AI 审核 | Spring AI Alibaba（SAA）多模型编排：qwen-max 三子 Agent + DeepSeek 决策 Agent + qwen-vl 视觉降级；Resilience4j 熔断（IMS 扫描侧 + Agent 工具侧双通道） |
| 实时通信 | WebSocket + LMAX Disruptor（图片协同编辑） |
| 分布式锁 | Redisson（秒传去重、定时任务集群互斥、布隆过滤器扫描） |
| 工具库 | Hutool（缓存序列化）、Jsoup、Apache Commons Codec |
| API 文档 | Knife4j / OpenAPI 3 |

---

## 项目架构

```text
aiZhiKu
├── aiZhiKuResource-fronted/       # 前端 Vue 3 项目（44,113 行）
├── aiZhiKuResource-backend/       # 后端 Spring Boot 项目（49,836 行）
├── Z-plan/                        # 技术方案与阶段计划（80 篇，63,000 行）
├── Z-picture/                     # README 展示截图（23 张：用户端 12 + 管理端 11）
└── README.md
```

### 前端架构

```text
aiZhiKuResource-fronted/src
├── access/              # 路由权限（ACCESS_ENUM：NOT_LOGIN / USER / ADMIN）
├── api/                 # @umijs/openapi 生成的 TypeScript 接口客户端
├── assets/              # 静态资源
├── components/          # 57 个组件（12 大分类）
│   ├── workflow/        #   8 个审批组件（InstanceTable / DetailDrawer / StepTimeline / ApproveModal…）
│   ├── resource/        #   7 个资源组件（MixedResourceList / CommentPanel / InteractionBar…）
│   ├── analyze/         #   6 个空间分析组件（ECharts 图表 + 词云）
│   ├── tag/             #   6 个标签组件（管理端 / 选择 / 展示）
│   ├── aiAudit/         #   1 个 AI 审核组件（AiAuditAgentCards：Agent 卡片 + 降级标注）
│   ├── picture/         #   4 个图片组件（编辑 / 裁剪 / 展示）
│   ├── video/           #   3 个视频组件（Card / List / Player）
│   ├── document/        #   3 个文档组件（Card / List / Preview）
│   ├── login/           #   3 个登录组件
│   ├── global/          #   2 个全局组件（导航 / 浮窗）
│   ├── common/          #   通用工具组件
│   └── upload/          #   上传目标浮窗
├── constants/           # 13 个模块常量（picture / document / video / resource / space / workflow / contentViolation / aiAudit…）
├── layouts/             # BasicLayout（用户端）+ AdminLayout（管理端）
├── pages/               # 47 个页面
│   ├── admin/           #   22 个管理端页面
│   ├── picture/         #   2 个图片页面
│   ├── document/        #   3 个文档页面
│   ├── video/           #   3 个视频页面
│   ├── space/           #   4 个空间页面
│   ├── interaction/     #   5 个互动页面（含我的违规）
│   └── user/            #   6 个用户页面
├── router/              # 路由配置（所有路由扁平、eager 导入）
├── stores/              # Pinia 状态（useLoginUserStore）
├── styles/              # 全局主题（--az-* CSS 变量体系）
├── types/               # 前端类型（ResourceCardModel 泛型）
└── utils/               # 工具函数（resourceAdapter / documentCover / featureFlag / spacePermission…）
```

前端采用双外壳路由：

- **用户端** `BasicLayout`：首页、资源浏览（图片/文档/视频）、上传、空间、互动
- **管理端** `AdminLayout`：独立登录页 `/admin/login`，登录后校验 `userRole === admin`

### 后端架构

```text
aiZhiKuResource-backend/src/main/java/com/yzh/aizhikuresourcebackend
├── annotation/          # @AuthCheck、@DistributedScheduledLock、@SaSpaceCheckPermission
├── aop/                 # AuthInterceptor + DistributedScheduledLockAspect（AOP 切面层）
├── ai/                  # AI 内容安全引擎（17 个文件）
│   ├── audit/           #   Layer 0-3 四层防御核心
│   │   ├── ContentSafetyScanExecutor     #   IMS 扫描执行器（@CircuitBreaker 熔断 + enqueueRetry）
│   │   ├── ContentSafetyRetryScheduler   #   熔断补扫消费者（现场重建新鲜 URL + 重试上限）
│   │   ├── ContentViolationRecheckScheduler # Review 级查表驱动 Layer 2 复核（决策 B）
│   │   ├── MultiAgentAuditOrchestrator  #   Layer 2 三子 Agent 并行编排 + suggestion 归一化
│   │   ├── AuditDecisionService         #   决策 Agent + Java 阈值保底 + escalateOnError
│   │   ├── TencentImsClient             #   腾讯云 IMS 薄封装（ImageModeration）
│   │   ├── config/                      #   AuditAgentConfig（prompt/模型）、AuditExecutorConfig
│   │   ├── model/                       #   AuditContext / AuditAgentResult / AuditDecision
│   │   ├── tool/                        #   ImageModerateTool（IMS 熔断→qwen-vl 降级）/ SensitiveWordTool / VisioModerateTool
│   │   └── utils/                       #   LenientJsonExtractor（三级 JSON 解析降级）
│   └── sensitive/        #   SensitiveWordFilter（DFA Trie）+ HomophoneMap（谐音归一化）
├── api/                 # 第三方 API（阿里云 AI 扩图 / 百度以图搜图 / 360 以图搜图）
├── common/              # 通用响应（BaseResponse / ResultUtils / DeleteRequest）
├── config/              # Spring Boot 配置 + auth（JwtInterceptor / UserContext）
│   ├── auth/            #   JWT 解析、用户上下文（UserContext、UserContextDTO）
│   ├── request/         #   HttpRequestWrapperFilter（请求体缓存 + 重复读取）
│   └── wx/              #   WxChatConfig、WxMpConfig（微信公众号配置）
├── constant/            # 常量（UserConstant / FileConstant / SortFieldsConstant / ContentSafetyConstant）
├── controller/          # 26 个接口控制器
│   ├── admin/           #   管理员端（Workflow / AiAudit / ContentViolation / SensitiveWord / Comment / Tag / User / File）
│   └── space/           #   空间端（Space / SpaceUser / SpaceAnalyze）
├── domain/
│   ├── dto/             #   113 个请求体
│   ├── entity/          #   28 个数据库实体
│   ├── vo/              #   49 个视图对象
│   ├── enums/           #   23 个枚举
│   └── event/           #   5 个工作流事件（Complete / Cancelled / StepAdvanced / Notify / VideoTranscodeCompleted）
├── exception/           # 全局异常处理（BusinessException / ErrorCode / GlobalExceptionHandler）
├── manager/             # 基础设施层（51 个文件）
│   ├── CosManager              # COS 上传/下载/预签名/分片
│   ├── FileManager             # COS 上传 + 缩略图/压缩处理 + URL 上传下载
│   ├── cache/                  # CommonCacheManager（Caffeine L1 + Redis L2 门面）
│   ├── upload/picture/         # PictureUploadTemplate → FilePictureUpload / UrlPictureUpload
│   ├── upload/document/        # DocumentUploadTemplate → FileDocumentUpload + DocumentPreviewService
│   ├── upload/video/           # VideoUploadTemplate → FileVideoUpload + FfmpegVideoProcessingStrategy
│   ├── spaceAuth/              # Sa-Token 空间 RBAC（StpKit / SpaceUserAuthManager）
│   ├── login/                  # 登录策略（Password / Email / Phone）
│   ├── websocket/              # WebSocket + LMAX Disruptor 图片协同编辑
│   ├── FileAccessService       # URL 路由：公有 → CDN，私有 → COS 预签名（resolveAccessUrl 归一化）
│   ├── ResourceRouter          # 多类型资源路由中枢（switch 分发 + reject/restoreResource）
│   ├── ResourceExistenceBloomFilter   # Redisson RBloomFilter 防缓存穿透
│   └── ResourceBloomFilterRegistration # 启动初始化 + 定时兜底扫描
├── mapper/              # 24 个 MyBatis-Plus 接口（+ 24 个 XML 在 resources/mapper/）
├── service/             # 业务服务层
│   ├── review/          #   AuditableResource 接口 + ReviewService 统一审核抽象
│   ├── workflow/        #   WorkflowServiceImpl（引擎）+ WorkflowEventListener（事件监听）+ ReviewWorkflowBridge
│   ├── *.java           #   37 个业务接口
│   └── impl/            #   31 个业务实现
└── utils/               # JwtUtils、ColorSimilarUtils 等工具
```

---

## 快速开始

### 环境要求

- Node.js 18+
- JDK 17+
- Maven 3.8+
- MySQL 8+
- Redis
- FFmpeg（仅视频转码需要，可选）

### 后端启动

```bash
cd aiZhiKuResource-backend

# 开发模式
mvn spring-boot:run
# → http://localhost:9527/api
# → Knife4j API 文档：http://localhost:9527/api/doc.html

# 本地配置模式（含 COS、SMS、视频配置）
mvn clean spring-boot:run -Dspring-boot.run.profiles=local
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

---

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
/my/violations            我的违规（申请复核）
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
/admin/spaceAnalyze       空间分析（管理端专属，范围下拉 + 空间选择弹窗）
/admin/spaceMemberManage  空间成员图谱（宇宙星球可视化）
/admin/categoryManage     分类管理
/admin/interactionManage  互动管理
/admin/commentManage      评论管理
/admin/sensitiveWordManage 敏感词管理
/admin/workflow           审批管理（实例 + 记录 + 统计）
/admin/workflow-definition 审批定义管理
/admin/aiAuditRecord      审批-审核记录（AI 审核记录 + 详情抽屉 + Agent 卡片）
/admin/aiAudit/stats      审批-审核统计（每日裁决/置信度分桶/子 Agent 表格/交叉分析）
/admin/contentViolation   上传-违规日志（IMS 违规管理 + 恢复）
/admin/contentViolationAppeal 上传-复核申请（同意恢复/驳回）
```

---

## 文档方案

80 篇技术方案文档位于 `Z-plan/` 目录，涵盖：

| 分类 | 内容 | 篇数 |
|------|------|------|
| 完成记录 | A-completed：8 个阶段的完成总结 | 12 |
| 技术方案 | C-technicalSelection：架构设计、技术选型、升级方案 | 14 |
| 模块升级 | D-upgrade：审核/缓存/图片/文档/视频/标签/分类/评论/通知/登录/AI | 26 |
| 下阶段计划 | B-nextPlan：各阶段实施计划 | 9 |
| 运维指南 | E-operation：基础设施、消息中心、短信申请 | 2 |
| 调研研究 | E-research：技术调研 | 3 |
| 测试面试 | Z-test：测试用例、面试考点 | 2 |
| 工作笔记 | z-work：JWT/缓存架构/面试等深度笔记 | 8 |
| 思路存档 | z-startThinking：初期设计思路、改造计划 | 3 |
| 文档索引 | INDEX.md（主题快速检索入口） | 1 |

详细索引见 [`Z-plan/INDEX.md`](Z-plan/INDEX.md)。

---

## 设计模式与架构实践

| 模式 | 位置 |
|------|------|
| Template Method | `manager/upload/{type}/*UploadTemplate.java` |
| Strategy | `manager/upload/video/VideoProcessingStrategy.java`、`manager/login/LoginStrategy.java` |
| Switch Router | `manager/ResourceRouter.java` |
| Facade | `manager/cache/CommonCacheManager.java`（三级缓存门面） |
| Chain of Responsibility | `manager/login/LoginService` 策略链 |
| AOP | `@AuthCheck`、`@DistributedScheduledLock`、`@SaSpaceCheckPermission` |
| Event-Driven | WebSocket + LMAX Disruptor（实时协作）|
| Event-Driven (Tx) | `@TransactionalEventListener`（工作流事件 → 资源回写）|
| Proxy | `manager/cache/CommonCacheManager.java`（L1 Caffeine → L2 Redis）|
| Adapter | 前端 `ResourceCardModel<T>` 统一卡片模型 |

---

## ⚠️ 安全提醒

`application-local.yml` 包含硬编码的腾讯云 COS 凭据和 API 密钥，**切勿提交到公开仓库**。生产环境凭据需通过环境变量注入（`application.yml` 中的 `${ENV_VAR}` 占位符）。

---

*项目持续迭代中，共 118 次提交、97 个标记版本、80 篇技术方案。详细文档请查阅 `Z-plan/` 目录。*
