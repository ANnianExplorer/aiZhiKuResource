# aiZhiKuResource

<div align="center">
  <img src="https://img.shields.io/badge/Java-17-ED8B00?logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring_Boot-3.5.8-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/Vue-3.x-4FC08D?logo=vuedotjs&logoColor=white" alt="Vue 3" />
  <img src="https://img.shields.io/badge/TypeScript-5.x-3178C6?logo=typescript&logoColor=white" alt="TypeScript" />
  <img src="https://img.shields.io/badge/MySQL-8-4479A1?logo=mysql&logoColor=white" alt="MySQL 8" />
  <img src="https://img.shields.io/badge/Redis-7-DC382D?logo=redis&logoColor=white" alt="Redis" />
  <img src="https://img.shields.io/badge/Tencent_COS_%26_IMS-存储与审核-0052CC" alt="COS & IMS" />
  <img src="https://img.shields.io/badge/Spring_AI_Alibaba-多Agent审核-FF6A00" alt="SAA" />
  <img src="https://img.shields.io/badge/Version-v10.1-FF6600" alt="v10.1" />
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-Apache_2.0-2563EB" alt="Apache 2.0" /></a>
</div>

<br />

面向个人与团队的**多类型资源管理、共享与内容治理平台**，支持图片、文档、视频三类资源的上传、检索、协作与审核全链路。

<p align="center">
  <img src="./Z-picture/aiZhiKu-intro-preview.webp" width="820" alt="aiZhiKuResource 3D 立体书项目介绍" />
  <br />
  <sub>32 秒 3D 定格纸艺立体书介绍 · 1080p 有声完整版见 <a href="./video-intro/renders/aiZhiKu-intro.mp4">aiZhiKu-intro.mp4</a>（制作工程位于 <a href="./video-intro/">video-intro/</a>）</sub>
</p>

---

## 核心技术栈

| 端 | 核心技术 |
|----|----------|
| **前端** | Vue 3、TypeScript、Vite、Vue Router、Pinia、Ant Design Vue 4、Axios、ECharts、hls.js、cropper-next-vue、markdown-it、`@umijs/openapi` |
| **后端** | Java 17、Spring Boot 3.5.8、MyBatis-Plus、MySQL 8、Redis 7 + Caffeine（多级缓存）、Redisson（分布式锁 / 布隆过滤器） |
| **鉴权与安全** | JWT（双 Token + `HttpOnly Cookie` 刷新轮转）+ Sa-Token（团队空间 RBAC）、DFA 敏感词过滤、Resilience4j 熔断 |
| **存储与媒体** | 腾讯云 COS（预签名 / 文档预览 / 图片压缩）、CDN Type-D 鉴权、FFmpeg（HLS 视频转码） |
| **AI 与实时通信** | Spring AI Alibaba（qwen-max 多 Agent 审核 + DeepSeek 决策 + qwen-vl 降级）、腾讯云 IMS、WebSocket + LMAX Disruptor |
| **消息通知** | WxJava 微信公众号扫码登录与模板消息推送、阿里云 SMS、SMTP 邮件 |

---

## 核心功能

| 模块 | 功能说明 |
|------|----------|
| **多类型资源管理** | 支持图片（文件/URL 上传、裁剪、AI 扩图、以图搜图、主色调检索）、文档（PDF/Office/Markdown 预览与预签名下载）、视频（FFmpeg 单档 HLS 转码与分片播放），统一瀑布流展示与详情阅读 |
| **上传准入与幂等保护** | 在文件落盘前校验体积/格式/视频时长、个人与全站日配额及用户/IP 限流；支持请求 ID 幂等预占、`attempt` 版本隔离、同事务额度结算及过期预占与孤儿 COS 对象定时回收 |
| **个人与团队空间** | 私有空间与团队空间隔离，支持成员角色管理（查看/编辑/管理）、SQL 原子容量约束、空间统计分析与管理端「空间宇宙图谱」可视化 |
| **团队图片实时协作** | 基于 WebSocket + LMAX Disruptor 实现多人实时协同裁剪编辑；通过 30 秒一次性票据鉴权握手与 Origin 白名单校验保障连接安全 |
| **审核工作流体系** | 统一 `AuditableResource` 抽象，支持公共库直审、团队空间两级审批与跨空间共享审批；事件驱动回写审核结果，覆盖用户申请、空间审批、管理员审批与工作流定义配置 |
| **AI 内容安全四层防御** | 腾讯云 IMS 轻扫（含熔断补扫与 qwen-vl 降级）→ 敏感词 DFA（谐音归一化 + Redis 热更新）→ 多 Agent 协同审核（qwen-max 三子 Agent + DeepSeek 决策）→ 人工工作流与违规复核申诉闭环 |
| **分类、标签与互动** | 树形分类管理、标签共现推荐与交集检索、三层树形评论、收藏夹与资源互动记录 |
| **多体系登录与推送** | 支持密码 / 邮箱 / 手机号 / 微信扫码登录与账号绑定，支持实时 `tokenVersion` 会话失效、验证码防刷与可信代理 IP 识别；审核与复核结果通过微信模板消息幂等异步推送 |
| **独立管理员后台** | 独立 `/admin` 路由与控制台，覆盖用户、三类资源、空间、分类、标签、评论、敏感词、工作流、AI 审核记录/统计、内容违规与复核管理 |

视频上传事务提交后派发 FFmpeg 任务。HLS 产物上传 COS 后，转码线程在独立短事务中保存完成状态、播放清单及采样帧路径，审核监听器在该事务提交后异步处理完成事件。

[VideoFrameSampler](aiZhiKuResource-backend/src/main/java/com/yzh/aizhikuresourcebackend/manager/upload/video/VideoFrameSampler.java) 从第 1 秒起每 10 秒采样，最多 12 帧。取不到第 1 秒时回退首帧，首张兼作封面，内容完全相同的 JPEG 只上传一份。抽帧失败走转码重试。MySQL 的 `video.metadata.auditFrameKeys` 保存有序 COS Key，历史视频没有该字段时使用封面。IMS 基础扫描、待审视频的内容安全 Agent、补扫和复核共用采样结果。采样无法覆盖间隔内的短暂内容或音轨。

---

## 项目截图

> 点击图片可查看原图。

### 用户端

| 登录页（四种登录方式） | 公共空间资源瀑布流 | 资源上传 |
| :---: | :---: | :---: |
| <img src="./Z-picture/登录页支持四种登录.png" width="280" alt="登录页支持四种登录" /> | <img src="./Z-picture/公共空间资源.png" width="280" alt="公共空间资源" /> | <img src="./Z-picture/上传资源.png" width="280" alt="上传资源" /> |

| 公开共享确认 | 团队图片协同编辑 | 文档详情与预览 |
| :---: | :---: | :---: |
| <img src="./Z-picture/公开共享.png" width="280" alt="公开共享" /> | <img src="./Z-picture/协同编辑.png" width="280" alt="协同编辑" /> | <img src="./Z-picture/文档详情.png" width="280" alt="文档详情" /> |

| 视频详情与 HLS 播放 | 图片详情与评论互动 | 我的收藏 |
| :---: | :---: | :---: |
| <img src="./Z-picture/视频详情.png" width="280" alt="视频详情" /> | <img src="./Z-picture/评论点赞.png" width="280" alt="评论点赞" /> | <img src="./Z-picture/我的收藏.png" width="280" alt="我的收藏" /> |

| 我的评论 | 我的违规与申请复核 | 我的审批申请 |
| :---: | :---: | :---: |
| <img src="./Z-picture/我的评论.png" width="280" alt="我的评论" /> | <img src="./Z-picture/我的违规申请复核.png" width="280" alt="我的违规申请复核" /> | <img src="./Z-picture/审批申请.png" width="280" alt="审批申请" /> |

| 个人信息与账号安全 | | |
| :---: | :---: | :---: |
| <img src="./Z-picture/个人信息.png" width="280" alt="个人信息" /> | | |

### 管理端

| 工作流审批与 AI 预审 | 工作流定义管理 | 审批明细 |
| :---: | :---: | :---: |
| <img src="./Z-picture/工作流审批.png" width="280" alt="工作流审批" /> | <img src="./Z-picture/工作流定义.png" width="280" alt="工作流定义" /> | <img src="./Z-picture/审批明细.png" width="280" alt="审批明细" /> |

| 审批记录 | AI 审核记录 | AI 审核统计 |
| :---: | :---: | :---: |
| <img src="./Z-picture/审批记录.png" width="280" alt="审批记录" /> | <img src="./Z-picture/AI审核.png" width="280" alt="AI审核" /> | <img src="./Z-picture/审核统计.png" width="280" alt="审核统计" /> |

| 内容违规管理 | 上传复核管理 | 违规日志与复核详情 |
| :---: | :---: | :---: |
| <img src="./Z-picture/内容违规管理.png" width="280" alt="内容违规管理" /> | <img src="./Z-picture/上传复核管理.png" width="280" alt="上传复核管理" /> | <img src="./Z-picture/上传违规与复核.png" width="280" alt="上传违规与复核" /> |

| 敏感词管理 | 标签管理 | 分类管理 |
| :---: | :---: | :---: |
| <img src="./Z-picture/敏感词管理.png" width="280" alt="敏感词管理" /> | <img src="./Z-picture/标签管理.png" width="280" alt="标签管理" /> | <img src="./Z-picture/分类管理.png" width="280" alt="分类管理" /> |

| 空间分析 | 空间成员宇宙图谱 | |
| :---: | :---: | :---: |
| <img src="./Z-picture/空间分析.png" width="280" alt="空间分析" /> | <img src="./Z-picture/空间成员宇宙面板.png" width="280" alt="空间成员宇宙面板" /> | |

---

## 迭代历程

| 版本 | 时间 | 主要迭代修改 |
|------|------|--------------|
| **v1.0** | 2026-04 | 初始化前后端项目，完成图片上传、COS/CDN 分发、编辑裁剪、以图搜图与基础 CRUD |
| **v2.x ~ v3.x** | 2026-05 | 搭建独立管理端（`AdminLayout`）与视觉体系；落地文档资源模块（秒传、三层鉴权、COS CI 预览与预签名下载） |
| **v4.x ~ v5.x** | 2026-06 | 落地多体系登录（密码/邮箱/手机/微信扫码）、账号绑定（`user_oauth`）与 JWT 双 Token 无感刷新 |
| **v6.x ~ v7.x** | 2026-06~07 | 落地三层树形评论、收藏夹/互动记录、标签系统（共现推荐与交集检索）与树形分类系统 |
| **v8.0** | 2026-07 | 落地视频资源模块（FFmpeg HLS 转码、CDN Type-D 鉴权、转码状态机）、`ResourceRouter` 路由中枢与 Caffeine + Redis 多级缓存门面 |
| **v9.0 ~ v9.1** | 2026-07~08 | 落地多步骤审核工作流引擎（三端审批页面 + 事务事件回写）、布隆过滤器防穿透、集群定时锁、空间配额原子化、微信模板消息推送、DFA 敏感词安全与空间成员宇宙图谱 |
| **v10.0** | 2026-08 | 落地 AI 内容安全四层防御（IMS 轻扫 + 熔断补扫 + 多 Agent 协同审核 + 人工工作流），补齐违规日志、用户复核申诉闭环与 AI 审核统计页 |
| **v10.1** | 2026-11~12 | 重构前端瀑布流、三类资源详情与文档放大阅读；接入上传额度准入、请求 ID 幂等预占与 `attempt` 版本隔离清理；加固登录会话实时校验、`HttpOnly Cookie` 刷新令牌、验证码防刷与可信代理识别；改造团队协同编辑为一次性票据握手并修复工作流 `FOR SHARE` 并发与微信重试计数问题 |

---

## 快速开始

- **环境要求**：JDK 17+、Maven 3.8+、Node.js 18+、MySQL 8+、Redis 7+（视频转码需本机安装 FFmpeg）
- **数据库初始化**：先导入 [create_sql.sql](aiZhiKuResource-backend/sql/create_sql.sql)；已有老库升级上传准入表时，依次执行 [2026-11-28_upload_reservation_attempt.sql](aiZhiKuResource-backend/sql/2026-11-28_upload_reservation_attempt.sql) 与 [2026-11-28_upload_admission_time_columns.sql](aiZhiKuResource-backend/sql/2026-11-28_upload_admission_time_columns.sql)
- **后端启动**：在 `aiZhiKuResource-backend/` 下执行 `mvn spring-boot:run -Dspring-boot.run.profiles=local`（默认端口 `9527`，接口文档 `http://localhost:9527/api/doc.html`）
- **前端启动**：在 `aiZhiKuResource-fronted/` 下执行 `npm install && npm run dev`（跨域部署 WebSocket 协同编辑配置见 [前端 README](aiZhiKuResource-fronted/README.md)）
- **安全提醒**：`application-local.yml` 存放本地云存储与模型密钥，已被 `.gitignore` 忽略，请勿提交到公开仓库；生产环境统一通过环境变量注入

---

## 开源协议与贡献

- **许可协议**：本项目基于 [Apache License 2.0](./LICENSE) 开源，分发、修改或二次开发时须严格保留原作者版权声明、[LICENSE](./LICENSE) 与 [NOTICE](./NOTICE) 归属信息，且不得未经书面授权使用「aiZhiKu / aiZhiKuResource」品牌名称及截图进行商业推广、课程售卖或套壳转售。
- **参与贡献**：`main` 分支受保护，所有代码合入须通过 Pull Request 经维护者审核，详见 [CONTRIBUTING.md](./CONTRIBUTING.md)。
