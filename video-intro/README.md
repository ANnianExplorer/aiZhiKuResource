# aiZhiKuResource 立体书介绍视频工程

基于 **Three.js + 定格纸艺后处理 + 零依赖 Node 音轨合成与 CDP 逐帧渲染** 构建的 32 秒 1080p 项目介绍视频，直接动态装裱仓库根目录 `Z-picture/` 中的真实界面截图。

## 目录结构

```text
video-intro/
├── index.html                 # 1920×1080 舞台页（Three.js 画布 + 手撕纸条字幕）
├── assets/
│   └── vendor/three/          # Three.js ESM 模块（零 npm 安装）
├── src/
│   ├── timeline.js            # 32 秒时间轴、镜头机位与字幕文案
│   ├── handmade.js            # 12 fps 一拍二定格节奏、微抖动与 GLSL 后处理
│   ├── paper.js               # 纸纤维材质、手剪锯齿边与真实截图装裱
│   ├── art.js                 # 墨绿烫金封面、拉舌图标、画卷/手风琴/盾牌与技术栈卡片
│   └── scene.js               # 3D 立体书舞台与两轮百叶窗翻面状态机
└── scripts/
    ├── sound.mjs              # 纯 Node 合成翻页 Foley 音效 + 八音盒配乐
    └── render.mjs             # 内置 HTTP 服务 + 浏览器 CDP 逐帧渲染 + FFmpeg 编码
```

## 一键重新渲染

环境要求：Node.js 20+、FFmpeg、本机 Chrome 或 Edge。

```bash
# 仅导出 6 张关键帧抽检画面
node --experimental-websocket video-intro/scripts/render.mjs --keyframes

# 渲染完整 1080p 有声 MP4 + README 预览动图
node --experimental-websocket video-intro/scripts/render.mjs
```

- 完整视频输出至：`video-intro/renders/aiZhiKu-intro.mp4`（1080p 有声，约 5.4 MB，可直接拖入 GitHub 托管为原生播放器）
- README 预览动图输出至：`Z-picture/aiZhiKu-intro-preview.webp`（800×450 动画 WebP，约 4.7 MB）
- 以后只需更新 `Z-picture/` 中的项目截图或微调 `src/timeline.js` 字幕，重新运行上述命令即可自动产出新版视频。
