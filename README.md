# aiZhiKuResource

AI 智库资源网站，一个面向个人与团队的资源管理、共享与治理平台。

项目当前以图片资源为核心能力，已经完成资源网站方向的 UI 改造，并预留了文档、视频、模板、素材包、AI 资源、评论互动、AI 解析和审核工作流等扩展入口。它不是单纯的图片站，也不是单纯的后台系统，而是一个逐步演进为“多类型资源社区 + 团队资源空间 + 独立管理员平台”的全栈项目。

## 项目定位

`aiZhiKuResource` 希望解决的问题是：把个人和团队散落的资源沉淀到统一平台中，支持上传、分类、检索、空间协作、权限控制、资源分析和后台治理。

当前已落地：

- 公共资源浏览与搜索
- 图片资源上传、编辑、删除、分享、下载
- 个人空间与团队空间
- 空间成员管理与空间权限控制
- 空间资源分析
- 以图搜图
- AI 扩图
- 独立管理员平台
- 资源详情页互动与 AI 解析入口占位

后续计划扩展：

- 文档、视频、模板、素材包等多类型资源
- 评论、点赞、收藏、浏览量、下载量
- AI 资源解析、AI 审核、智能标签
- 团队审核流与资源共享审批
- 后台统计监控与运营数据看板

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

- Vue 3
- Vite
- TypeScript
- Vue Router
- Pinia
- Ant Design Vue
- Axios
- ECharts / vue-echarts
- cropper-next-vue / vue-cropper
- vue3-colorpicker
- OpenAPI 前端接口生成

### 后端

- Java 17
- Spring Boot 3.1.5
- Spring Web
- MyBatis-Plus
- MySQL
- Redis
- Spring Session Redis
- Sa-Token
- Knife4j / OpenAPI 3
- Tencent Cloud COS
- Hutool
- Jsoup
- Caffeine
- Disruptor
- WebSocket 依赖预留

## 项目架构

```text
aiZhiKu
├── aiZhiKuResource-fronted/       # 前端 Vue 3 项目
├── aiZhiKuResource-backend/       # 后端 Spring Boot 项目
├── Z-plan/                        # 阶段计划与完成记录
├── Z-picture/                     # README 与展示截图
└── README.md
```

### 前端架构

```text
aiZhiKuResource-fronted/src
├── access/              # 路由权限控制
├── api/                 # OpenAPI 生成的接口请求
├── assets/              # 静态资源
├── components/          # 通用组件、资源组件、图片组件
├── constants/           # 常量与枚举
├── layouts/             # 用户端布局和管理员平台布局
├── pages/               # 页面
│   ├── admin/           # 管理员平台页面
│   ├── analyze/         # 空间分析页面
│   ├── picture/         # 图片上传、详情等页面
│   ├── space/           # 空间相关页面
│   └── user/            # 登录注册页面
├── router/              # 路由配置
├── stores/              # Pinia 状态
├── styles/              # 全局主题样式
├── types/               # 前端类型
└── utils/               # 工具函数与资源适配
```

前端目前分为两套主要外壳：

- 用户端资源网站：`BasicLayout`
- 独立管理员平台：`AdminLayout`

普通资源页面继续服务用户浏览、上传和空间协作；`/admin/**` 路由进入独立管理员平台，不再混在用户侧导航中。

### 后端架构

```text
aiZhiKuResource-backend/src/main/java/com/yzh/aizhikuresourcebackend
├── annotation/          # 权限注解
├── api/                 # 第三方能力封装，如以图搜图、AI 扩图
├── common/              # 通用响应、删除请求等
├── config/              # 项目配置
├── constant/            # 常量
├── controller/          # 接口控制器
├── domain/              # Entity、DTO、VO、Enum
├── exception/           # 异常处理
├── manager/             # 文件、COS、缓存、空间权限等管理器
├── mapper/              # MyBatis-Plus Mapper
└── service/             # 业务服务层
```

核心控制器：

- `UserController`：注册、登录、注销、当前用户、用户资料更新
- `PictureController`：图片上传、URL 上传、编辑、删除、审核、搜索、以图搜图、AI 扩图
- `SpaceController`：空间创建、编辑、删除、查询、空间权限列表
- `SpaceUserController`：团队空间成员管理
- `SpaceAnalyzeController`：空间容量、分类、标签、用户上传行为、排行分析
- `AdminUserController`：管理员用户管理
- `FileController`：后台文件相关能力

## 核心功能

### 资源浏览与检索

- 首页资源推荐
- 分类筛选
- 标签筛选
- 分页浏览
- 图片资源卡片
- 以图搜图结果页

### 资源上传与管理

- 本地图片上传
- URL 图片上传
- 图片信息编辑
- 图片裁剪
- AI 扩图
- 图片分享
- 图片下载
- 删除与权限控制

### 个人空间与团队空间

- 我的空间跳转与创建引导
- 空间详情页
- 空间容量统计
- 空间内资源列表
- 团队成员管理
- 空间权限控制
- 空间分析

### 独立管理员平台

- `/admin/login` 管理员登录页
- `/admin/dashboard` 管理员控制台
- 用户管理
- 图片管理
- 空间管理
- 批量创建图片
- 空间分析入口
- 待开发模块入口：评论管理、AI 审核、系统监控等

管理员平台复用现有登录接口，登录后校验 `userRole === admin`。

### AI 与智能能力

已接入或预留：

- AI 扩图
- 以图搜图
- AI 资源解析面板
- AI 审核入口
- 智能标签与摘要入口

### 资源互动入口

当前已完成前端骨架：

- 点赞
- 收藏
- 评论
- 相关资源
- AI 解析

这些功能目前是 UI 和组件边界，真实接口将在后续阶段接入。

## 资源网站 UI 改造

项目已经完成三轮前端 UI 改造：

### 第一阶段

- 全局主题变量
- 毛玻璃布局
- 新顶部导航
- 新侧边栏
- 首页 Hero
- 图片资源卡片
- 沉浸式资源详情页

### 第二阶段

- 上传页资源创作入口化
- 空间页资源空间化
- 搜索结果页视觉统一
- 后台管理页外层轻量统一
- 路由切换滚动修复
- 首页分页交互优化

### 第三阶段

- 独立管理员平台
- 管理员登录页
- 管理员控制台
- 资源卡片模型抽象
- 统一待开发提示
- 详情页互动组件骨架

阶段记录位于：

```text
Z-plan/A-completed/
Z-plan/B-nextPlan/
Z-plan/前端UI改造计划.md
```

## 本地启动

### 环境要求

- Node.js 18+
- JDK 17+
- Maven 3.8+
- MySQL 8+
- Redis

### 后端启动

进入后端目录：

```bash
cd aiZhiKuResource-backend
```

启动前需要准备：

- MySQL 数据库
- Redis 服务
- 本地配置文件中的数据库、Redis、COS 等配置

启动：

```bash
mvn spring-boot:run
```

后端默认地址：

```text
http://localhost:9527/api
```

Knife4j / OpenAPI 文档可在后端启动后访问对应接口文档地址。

### 前端启动

进入前端目录：

```bash
cd aiZhiKuResource-fronted
```

安装依赖：

```bash
npm install
```

启动开发环境：

```bash
npm run dev
```

前端开发服务会通过 Vite 代理把 `/api` 转发到：

```text
http://localhost:9527
```

### 前端构建

```bash
npm run build-only
```

说明：当前项目全量 `npm run build` 会执行 `vue-tsc`，仓库里仍有部分历史 TypeScript 类型问题，UI 改造阶段主要使用 `npm run build-only` 验证页面构建。

## 常用页面

```text
/                         首页
/picture/:id              资源详情
/add_picture              上传资源
/my_space                 我的空间
/space/:id                空间详情
/search_picture           以图搜图结果
/admin/login              管理员登录
/admin/dashboard          管理员控制台
/admin/userManage         用户管理
/admin/pictureManage      图片管理
/admin/spaceManage        空间管理
```

## 后续规划

- 接入真实评论、点赞、收藏接口
- 接入浏览量、下载量统计
- 扩展文档、视频、模板、素材包等资源类型
- 完善 AI 资源解析与 AI 审核
- 完善团队资源共享审批流
- 管理员平台接入真实统计看板
- 优化后台管理页移动端体验

## 项目说明

当前项目正处于从“图片资源管理系统”向“AI 智库资源网站”演进的阶段。图片是当前最完整的资源类型，前端和架构已经为多类型资源、资源互动、AI 能力和后台治理预留扩展空间。
