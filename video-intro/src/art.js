// art.js — aiZhiKuResource 立体书全套纸艺贴图与真实界面截图装裱
import { canvas, paperFill, cutPath, label, FONT, stampDistress, drawFittedImage } from "./paper.js";
import { stream } from "./handmade.js";

export const C = {
  ink: "#1f1b17",
  cream: "#f3ebdd",
  sticker: "#fbf6ec",
  forest: "#1c3b33",   // aiZhiKu 专属深墨绿精装封面色
  gold: "#d9b460",
  teal: "#2e7f7a",     // 1. 多类型资源
  blue: "#3b6ea5",     // 2. 空间与协作
  amber: "#d68f36",    // 3. 审核工作流
  crimson: "#c9513b",  // 4. AI 内容安全
  plum: "#6c5b8c",     // 5. 全栈工程
};

export const K = [C.teal, C.blue, C.amber, C.crimson, C.plum];
export const K_LABEL = ["多类型资源", "空间与协作", "审核工作流", "AI 内容安全", "全栈工程"];

// 所有需从 ../Z-picture/ 加载的真实截图清单
export const SCREENSHOT_FILES = [
  "公共空间资源.png",
  "上传资源.png",
  "文档详情.png",
  "视频详情.png",
  "协同编辑.png",
  "公开共享.png",
  "空间分析.png",
  "空间成员宇宙面板.png",
  "审批申请.png",
  "工作流审批.png",
  "审批记录.png",
  "工作流定义.png",
  "AI审核.png",
  "审核统计.png",
  "上传违规与复核.png",
  "敏感词管理.png",
];

// 手风琴屏风三阶段展示配置（每阶段 4 块面板，共 12 张真实界面截图）
export const ACCORDION_STAGES = [
  {
    color: C.blue,
    items: [
      { file: "协同编辑.png", title: "多人实时协同编辑", tag: "WebSocket · Disruptor" },
      { file: "公开共享.png", title: "资源公开共享流程", tag: "可见性治理" },
      { file: "空间分析.png", title: "多维空间数据分析", tag: "ECharts · 词云" },
      { file: "空间成员宇宙面板.png", title: "空间成员宇宙图谱", tag: "Sa-Token RBAC" },
    ],
  },
  {
    color: C.amber,
    items: [
      { file: "审批申请.png", title: "用户端审批申请", tag: "AuditableResource" },
      { file: "工作流审批.png", title: "多级审批与 AI 预审", tag: "WorkflowService" },
      { file: "审批记录.png", title: "全链路审批明细", tag: "事件驱动回写" },
      { file: "工作流定义.png", title: "工作流步骤可配置", tag: "动态模板编排" },
    ],
  },
  {
    color: C.crimson,
    items: [
      { file: "AI审核.png", title: "多 Agent 协同裁决", tag: "qwen-max · DeepSeek" },
      { file: "审核统计.png", title: "置信度与裁决统计", tag: "交叉异常监测" },
      { file: "上传违规与复核.png", title: "违规日志与复核闭环", tag: "IMS 轻扫 · 微信通知" },
      { file: "敏感词管理.png", title: "DFA 敏感词热更新", tag: "Trie · Redis 广播" },
    ],
  },
];

// 拉舌 1 前景 3 张资源卡配置
export const RESOURCE_CARDS = [
  { file: "上传资源.png", title: "图片 · 上传裁剪与扩图", color: "#2e7f7a" },
  { file: "文档详情.png", title: "文档 · 预览与三层鉴权", color: "#3b6ea5" },
  { file: "视频详情.png", title: "视频 · FFmpeg HLS 播放", color: "#c97a2b" },
];

// 拉舌 4 前景四层内容安全盾牌立牌
export const SHIELD_ITEMS = [
  { layer: "L0", title: "腾讯 IMS 轻扫", sub: "熔断补扫 · 视觉降级", color: "#2e7f7a" },
  { layer: "L1", title: "敏感词 DFA", sub: "谐音归一 · 集群热更", color: "#3b6ea5" },
  { layer: "L2", title: "多 Agent 审核", sub: "异构决策 · 阈值保底", color: "#d68f36" },
  { layer: "L3", title: "人工工作流", sub: "违规日志 · 申诉复核", color: "#c9513b" },
];

// ------------------------------------------------------------------ 绘图工具
function rr(g, x, y, w, h, r) {
  r = Math.min(r, w / 2, h / 2);
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
}

function poly(g, pts) {
  g.moveTo(pts[0][0], pts[0][1]);
  for (let i = 1; i < pts.length; i++) g.lineTo(pts[i][0], pts[i][1]);
  g.closePath();
}

function shadowed(g, fn, { blur = 10, dx = 4, dy = 5, a = 0.28 } = {}) {
  g.save();
  g.shadowColor = `rgba(20,12,6,${a})`;
  g.shadowBlur = blur;
  g.shadowOffsetX = dx;
  g.shadowOffsetY = dy;
  fn();
  g.restore();
}

function cutFill(g, build, color, seed = 1, { shadow = true } = {}) {
  g.beginPath();
  build(g);
  if (shadow) shadowed(g, () => { g.fillStyle = color; g.fill(); });
  else { g.fillStyle = color; g.fill(); }
  g.save();
  g.beginPath();
  build(g);
  g.clip();
  const r = stream(seed);
  for (let i = 0; i < 180; i++) {
    g.strokeStyle = r() < 0.5 ? "rgba(255,255,255,0.07)" : "rgba(0,0,0,0.05)";
    g.lineWidth = 0.8 + r();
    const x = r() * g.canvas.width, y = r() * g.canvas.height, a = r() * Math.PI, l = 6 + r() * 14;
    g.beginPath();
    g.moveTo(x, y);
    g.lineTo(x + Math.cos(a) * l, y + Math.sin(a) * l);
    g.stroke();
  }
  g.restore();
}

function stickerMargin(g, builders, margin) {
  g.save();
  g.lineJoin = "round";
  g.lineCap = "round";
  g.strokeStyle = C.sticker;
  g.fillStyle = C.sticker;
  g.lineWidth = margin * 2;
  shadowed(g, () => {
    for (const b of builders) {
      g.beginPath();
      b(g);
      g.stroke();
      g.fill();
    }
  }, { blur: 6, dx: 0, dy: 2, a: 0.22 });
  g.restore();
}

// 绘制半透明手账纸胶带条（贴在截图四角，增加手工立体书真实感）
function drawTape(g, x, y, w, h, rot, color = "rgba(229, 206, 152, 0.72)") {
  g.save();
  g.translate(x, y);
  g.rotate(rot);
  g.fillStyle = color;
  g.fillRect(-w / 2, -h / 2, w, h);
  g.strokeStyle = "rgba(255,255,255,0.22)";
  g.lineWidth = 1.5;
  g.strokeRect(-w / 2, -h / 2, w, h);
  g.restore();
}

// ------------------------------------------------------------------ 胡桃木桌面
export function drawTable(size = 2048) {
  const c = canvas(size, size), g = c.getContext("2d"), r = stream(4242);
  g.fillStyle = "#563f30";
  g.fillRect(0, 0, size, size);
  for (let i = 0; i < 320; i++) {
    const y0 = r() * size, k = 1 + Math.floor(r() * 3), amp = 3 + r() * 15, ph = r() * 6.283;
    const k2 = k * 3 + 1, amp2 = amp * 0.3;
    const dark = r() < 0.6;
    g.strokeStyle = dark ? `rgba(34,20,12,${0.06 + r() * 0.16})` : `rgba(148,110,76,${0.05 + r() * 0.11})`;
    g.lineWidth = 1 + r() * (dark ? 5 : 3);
    for (const off of [-size, 0, size]) {
      g.beginPath();
      for (let x = 0; x <= size; x += 16) {
        const y = y0 + off + Math.sin((x / size) * 6.283 * k + ph) * amp + Math.sin((x / size) * 6.283 * k2 + ph * 1.7) * amp2;
        if (x === 0) g.moveTo(x, y);
        else g.lineTo(x, y);
      }
      g.stroke();
    }
  }
  for (let i = 0; i < 8000; i++) {
    g.fillStyle = `rgba(18,10,5,${r() * 0.12})`;
    g.fillRect(r() * size, r() * size, 1 + r() * 2, 1);
  }
  return c;
}

// ------------------------------------------------------------------ 墨绿烫金精装布面封面
export function drawCover(w = 2048, h = 980, withTitle = true) {
  const c = canvas(w, h), g = c.getContext("2d"), r = stream(77);
  g.fillStyle = C.forest;
  g.fillRect(0, 0, w, h);
  for (let y = 0; y < h; y += 3) {
    g.fillStyle = `rgba(255,255,255,${0.018 + r() * 0.025})`;
    g.fillRect(0, y, w, 1);
  }
  for (let x = 0; x < w; x += 3) {
    g.fillStyle = `rgba(0,0,0,${0.03 + r() * 0.04})`;
    g.fillRect(x, 0, 1, h);
  }
  if (withTitle) {
    g.strokeStyle = C.gold;
    g.lineWidth = 6;
    g.strokeRect(86, 86, w - 172, h - 172);
    g.lineWidth = 2.5;
    g.strokeRect(112, 112, w - 224, h - 224);

    // 四角装饰星花
    for (const [cx, cy] of [[146, 146], [w - 146, 146], [146, h - 146], [w - 146, h - 146]]) {
      g.fillStyle = C.gold;
      g.beginPath();
      g.arc(cx, cy, 7, 0, 6.283);
      g.fill();
    }

    label(g, "POP-UP ARCHITECTURE GUIDE · v10.1", w / 2, 240, {
      font: FONT.mono(700, 36),
      color: "rgba(217, 180, 96, 0.82)",
      spacing: 8,
    });
    label(g, "aiZhiKuResource", w / 2, h / 2 - 42, {
      font: FONT.serif(900, 178),
      color: C.gold,
      spacing: 6,
    });
    label(g, "多类型资源管理 · 协同共享 · AI 内容治理平台", w / 2, h / 2 + 102, {
      font: FONT.serif(700, 56),
      color: "#ede2c8",
      spacing: 6,
    });

    for (let i = 0; i < 5; i++) {
      g.beginPath();
      g.arc(w / 2 + (i - 2) * 74, h - 205, 13, 0, 6.283);
      g.fillStyle = K[i];
      g.fill();
      g.strokeStyle = C.gold;
      g.lineWidth = 2.5;
      g.stroke();
    }
    stampDistress(g, 0, 0, w, h, 9, 0.08);
  }
  return c;
}

export function drawPaperSheet(w, h, color, seed) {
  const c = canvas(w, h), g = c.getContext("2d");
  paperFill(g, w, h, color, { seed, fibres: 1.15 });
  return c;
}

// ------------------------------------------------------------------ 5 个自定义矢量图标（拉舌标签用）
const ICONS = [
  // 0: 多类型资源（叠层卡片）
  (g, s) => {
    g.beginPath(); rr(g, -s * 0.9, -s * 0.8, s * 1.45, s * 1.1, s * 0.16); g.stroke();
    g.beginPath(); rr(g, -s * 0.45, -s * 0.3, s * 1.45, s * 1.1, s * 0.16); g.fillStyle = "#f6f0e4"; g.fill(); g.stroke();
    g.beginPath(); g.arc(s * 0.02, s * 0.12, s * 0.15, 0, 6.283); g.fill();
    g.beginPath(); g.moveTo(-s * 0.25, s * 0.62); g.lineTo(s * 0.2, s * 0.22); g.lineTo(s * 0.78, s * 0.62); g.stroke();
  },
  // 1: 空间与协作（双人/星球轨道）
  (g, s) => {
    g.beginPath(); g.arc(0, 0, s * 0.52, 0, 6.283); g.stroke();
    g.beginPath(); g.ellipse(0, 0, s * 1.05, s * 0.4, -0.45, 0, 6.283); g.stroke();
    g.beginPath(); g.arc(s * 0.78, -s * 0.42, s * 0.16, 0, 6.283); g.fill();
  },
  // 2: 审核工作流（分支节点）
  (g, s) => {
    g.beginPath(); g.arc(-s * 0.65, -s * 0.55, s * 0.24, 0, 6.283); g.stroke();
    g.beginPath(); g.arc(s * 0.65, 0, s * 0.24, 0, 6.283); g.stroke();
    g.beginPath(); g.arc(-s * 0.65, s * 0.55, s * 0.24, 0, 6.283); g.fill();
    g.beginPath(); g.moveTo(-s * 0.4, -s * 0.55); g.lineTo(s * 0.4, 0); g.lineTo(-s * 0.4, s * 0.55); g.stroke();
  },
  // 3: AI 内容安全（盾牌 + 勾选）
  (g, s) => {
    g.beginPath();
    g.moveTo(0, -s * 0.95);
    g.lineTo(s * 0.82, -s * 0.58);
    g.lineTo(s * 0.74, s * 0.16);
    g.quadraticCurveTo(s * 0.55, s * 0.74, 0, s * 0.98);
    g.quadraticCurveTo(-s * 0.55, s * 0.74, -s * 0.74, s * 0.16);
    g.lineTo(-s * 0.82, -s * 0.58);
    g.closePath();
    g.stroke();
    g.beginPath(); g.moveTo(-s * 0.34, s * 0.04); g.lineTo(-s * 0.06, s * 0.32); g.lineTo(s * 0.4, -s * 0.22); g.stroke();
  },
  // 4: 全栈工程（芯片/代码）
  (g, s) => {
    g.beginPath(); rr(g, -s * 0.65, -s * 0.65, s * 1.3, s * 1.3, s * 0.18); g.stroke();
    g.beginPath(); g.moveTo(-s * 0.24, -s * 0.22); g.lineTo(-s * 0.44, 0); g.lineTo(-s * 0.24, s * 0.22);
    g.moveTo(s * 0.24, -s * 0.22); g.lineTo(s * 0.44, 0); g.lineTo(s * 0.24, s * 0.22); g.stroke();
    for (const d of [-0.3, 0.3]) {
      g.beginPath();
      g.moveTo(d * s, -s * 0.95); g.lineTo(d * s, -s * 0.65);
      g.moveTo(d * s, s * 0.65); g.lineTo(d * s, s * 0.95);
      g.stroke();
    }
  },
];

function drawIcon(g, k, x, y, s, color) {
  g.save();
  g.translate(x, y);
  g.strokeStyle = color;
  g.fillStyle = color;
  g.lineWidth = Math.max(4, s * 0.15);
  g.lineCap = "round";
  g.lineJoin = "round";
  ICONS[k](g, s);
  g.restore();
}

export function drawTab(k, w = 128, h = 512) {
  const c = canvas(w, h), g = c.getContext("2d");
  paperFill(g, w, h, K[k], { seed: 140 + k, fibres: 1, mottle: 0.06 });
  g.fillStyle = "rgba(255,255,255,0.18)";
  g.fillRect(0, 0, 10, h);
  return c;
}

export function drawTag(k, w = 768, h = 300) {
  const c = canvas(w, h), g = c.getContext("2d");
  cutPath(g, [[10, 10], [w - 10, 10], [w - 10, h - 10], [10, h - 10]], { seed: 150 + k, wobble: 1.3 });
  g.save();
  g.clip();
  paperFill(g, w, h, "#f7f1e5", { seed: 160 + k });
  g.fillStyle = K[k];
  g.fillRect(0, 0, w, 28);
  g.restore();
  drawIcon(g, k, 110, h / 2 + 12, 54, K[k]);
  label(g, K_LABEL[k], w / 2 + 68, h / 2 + 14, { font: FONT.serif(900, 96), color: K[k] });
  return c;
}

export function drawCheck(w = 256) {
  const c = canvas(w, w), g = c.getContext("2d");
  const b = (g) => poly(g, [[34, 128], [78, 90], [112, 138], [196, 34], [236, 76], [112, 214]]);
  stickerMargin(g, [b], 14);
  cutFill(g, b, C.teal, 93, { shadow: false });
  return c;
}

// ------------------------------------------------------------------ 顶部背景卷轴（公共空间资源.png）
export function drawBackdropScroll(screenshots, w = 2048, h = 990) {
  const c = canvas(w, h), g = c.getContext("2d");
  // 柔和莫兰迪手账纸底
  const bg = g.createLinearGradient(0, 0, 0, h);
  bg.addColorStop(0, "#1c3b33");
  bg.addColorStop(0.24, "#244c42");
  bg.addColorStop(0.241, "#efe6d6");
  bg.addColorStop(1, "#e5dac5");
  g.fillStyle = bg;
  g.fillRect(0, 0, w, h);
  paperFill(g, w, h, "rgba(0,0,0,0)", { seed: 202, fibres: 0.9, mottle: 0.04 });

  // 顶部墨绿烫金页眉
  label(g, "aiZhiKuResource · 公共空间资源广场", 84, 78, {
    font: FONT.serif(900, 56),
    color: "#f4ead4",
    align: "left",
    spacing: 4,
  });
  label(g, "图片 · 文档 · 视频 统一瀑布流检索", w - 84, 80, {
    font: FONT.sans(600, 34),
    color: "#c8dfd6",
    align: "right",
  });

  // 居中装裱真实截图：公共空间资源.png
  const px = 76, py = 148, pw = w - 152, ph = h - 200;
  shadowed(g, () => {
    g.fillStyle = "#fbf6ec";
    g.beginPath();
    rr(g, px - 14, py - 14, pw + 28, ph + 28, 16);
    g.fill();
  }, { blur: 20, dx: 0, dy: 10, a: 0.25 });

  drawFittedImage(g, screenshots["公共空间资源.png"], px, py, pw, ph, {
    mode: "cover",
    radius: 10,
    paperGrain: 0.04,
  });

  // 四角复古胶带贴纸
  drawTape(g, px + 36, py + 4, 120, 30, -0.35);
  drawTape(g, px + pw - 36, py + 4, 120, 30, 0.35);

  return c;
}

// ------------------------------------------------------------------ 拉舌 1 前景 3 张资源立体卡片
export function drawResourceCard(index, screenshots, w = 960, h = 680) {
  const item = RESOURCE_CARDS[index];
  const c = canvas(w, h), g = c.getContext("2d");
  const card = (g) => rr(g, 24, 24, w - 48, h - 48, 22);
  stickerMargin(g, [card], 14);
  cutPath(g, [[28, 28], [w - 28, 28], [w - 28, h - 28], [28, h - 28]], { seed: 310 + index, wobble: 1.2 });
  g.save();
  g.clip();
  paperFill(g, w, h, "#fbf6ec", { seed: 320 + index, fibres: 0.8 });
  g.fillStyle = item.color;
  g.fillRect(0, 0, w, 96);
  g.restore();

  label(g, item.title, w / 2, 62, {
    font: FONT.serif(900, 44),
    color: "#ffffff",
    spacing: 2,
  });

  drawFittedImage(g, screenshots[item.file], 56, 120, w - 112, h - 172, {
    mode: "cover",
    radius: 12,
    paperGrain: 0.04,
  });

  return c;
}

// ------------------------------------------------------------------ 4 连手风琴屏风外框（奶油纸相框 + 序号）
export function drawPanelFrame(index, w = 1024, h = 840) {
  const c = canvas(w, h), g = c.getContext("2d");
  cutPath(g, [[8, 8], [w - 8, 8], [w - 8, h - 8], [8, h - 8]], { seed: 400 + index, wobble: 1.1 });
  g.save();
  g.clip();
  paperFill(g, w, h, "#f6efe2", { seed: 410 + index, fibres: 1.0 });

  // 顶部手账横条纹
  g.fillStyle = "rgba(28, 59, 51, 0.08)";
  g.fillRect(0, 0, w, 108);
  g.strokeStyle = "rgba(28, 59, 51, 0.22)";
  g.lineWidth = 3;
  g.beginPath();
  g.moveTo(46, 108);
  g.lineTo(w - 46, 108);
  g.stroke();

  // 左上角页面编号
  label(g, `0${index + 1}`, 74, 58, { font: FONT.mono(700, 44), color: "#6c645a", align: "left" });
  label(g, "aiZhiKu · SNAPSHOT", w - 54, 58, { font: FONT.mono(600, 26), color: "#8e857a", align: "right" });

  // 底部手账横线装饰
  g.strokeStyle = "rgba(108, 100, 90, 0.22)";
  g.lineWidth = 2.5;
  for (let y = h - 78; y < h - 24; y += 26) {
    g.beginPath();
    g.moveTo(56, y);
    g.lineTo(w - 56, y);
    g.stroke();
  }
  g.restore();

  return c;
}

// 手风琴单块面板的截图画心（画心区域 928×592，宽屏高清晰度！）
export function drawAccordionShot(stageIdx, panelIdx, screenshots, w = 928, h = 592) {
  const stage = ACCORDION_STAGES[stageIdx];
  const item = stage.items[panelIdx];
  const c = canvas(w, h), g = c.getContext("2d");

  paperFill(g, w, h, "#fbf6ec", { seed: 500 + stageIdx * 10 + panelIdx, fibres: 0.7 });

  // 主截图区（高度占 466px，约 1.92:1 完美适配真实全屏截图！）
  drawFittedImage(g, screenshots[item.file], 16, 16, w - 32, 466, {
    mode: "cover",
    radius: 10,
    paperGrain: 0.03,
  });

  // 下方手账说明条
  g.fillStyle = stage.color;
  g.beginPath();
  rr(g, 16, 502, 10, 68, 5);
  g.fill();

  label(g, item.title, 42, 524, {
    font: FONT.serif(900, 40),
    color: C.ink,
    align: "left",
  });
  label(g, item.tag, 42, 564, {
    font: FONT.sans(600, 26),
    color: stage.color,
    align: "left",
  });

  return c;
}

// 手风琴顶部弹出小纸签
export function drawPanelBadge(text, color, w = 520, h = 144) {
  const c = canvas(w, h), g = c.getContext("2d");
  const pts = [[18, 18], [w - 18, 18], [w - 18, h - 18], [18, h - 18]];
  stickerMargin(g, [(g) => poly(g, pts)], 10);
  cutFill(g, (g) => poly(g, pts), color, 610, { shadow: false });
  label(g, text, w / 2, h / 2 + 2, {
    font: FONT.serif(900, 52),
    color: "#ffffff",
    spacing: 4,
  });
  return c;
}

// ------------------------------------------------------------------ 拉舌 4：AI 四层内容安全精巧纸雕铭牌（不遮挡后排手风琴截图）
export function drawShieldStandee(index, w = 640, h = 270) {
  const item = SHIELD_ITEMS[index];
  const c = canvas(w, h), g = c.getContext("2d");
  const card = (g) => rr(g, 20, 20, w - 40, h - 40, 20);
  stickerMargin(g, [card], 12);
  cutPath(g, [[24, 24], [w - 24, 24], [w - 24, h - 24], [24, h - 24]], { seed: 700 + index, wobble: 1.2 });
  g.save();
  g.clip();
  paperFill(g, w, h, "#fbf6ec", { seed: 710 + index, fibres: 0.9 });
  g.fillStyle = item.color;
  g.fillRect(0, 0, w, 92);
  g.restore();

  label(g, `${item.layer} · ${item.title}`, w / 2, 58, {
    font: FONT.serif(900, 44),
    color: "#ffffff",
    spacing: 2,
  });
  label(g, item.sub, w / 2, 174, {
    font: FONT.sans(700, 38),
    color: "#3c362f",
  });
  return c;
}

// ------------------------------------------------------------------ 拉舌 5：左右两侧技术栈立体铭牌（不含点赞 MQ）
export function drawStackCard(side, w = 680, h = 440) {
  const isLeft = side === "left";
  const accent = isLeft ? C.forest : C.plum;
  const heading = isLeft ? "后端与架构底座" : "前端与 AI 治理引擎";
  const lines = isLeft
    ? ["Spring Boot 3 · Java 17", "MySQL 8 · Redis 7 · Caffeine", "Sa-Token · JWT · Redisson", "WebSocket · LMAX Disruptor"]
    : ["Vue 3 · TypeScript · Vite", "Ant Design Vue · ECharts", "Spring AI Alibaba · Multi-Agent", "Tencent COS · IMS · FFmpeg"];

  const c = canvas(w, h), g = c.getContext("2d");
  const card = (g) => rr(g, 20, 20, w - 40, h - 40, 22);
  stickerMargin(g, [card], 12);
  cutPath(g, [[24, 24], [w - 24, 24], [w - 24, h - 24], [24, h - 24]], { seed: isLeft ? 810 : 820, wobble: 1.2 });
  g.save();
  g.clip();
  paperFill(g, w, h, "#fbf6ec", { seed: isLeft ? 811 : 821, fibres: 0.9 });
  g.fillStyle = accent;
  g.fillRect(0, 0, w, 92);
  g.restore();

  label(g, heading, w / 2, 58, { font: FONT.serif(900, 42), color: "#f6efe0", spacing: 3 });
  lines.forEach((line, idx) => {
    label(g, line, w / 2, 152 + idx * 66, { font: FONT.mono(700, 30), color: "#2d2823" });
  });
  return c;
}
