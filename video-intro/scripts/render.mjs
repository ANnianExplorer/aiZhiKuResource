#!/usr/bin/env node
// render.mjs — 零依赖 3D 立体书逐帧渲染引擎（内置 HTTP 服务 + 原生 WebSocket CDP + FFmpeg 编码）
// 用法：
//   node --experimental-websocket video-intro/scripts/render.mjs --keyframes [输出目录]
//   node --experimental-websocket video-intro/scripts/render.mjs
import http from "node:http";
import fs from "node:fs";
import path from "node:path";
import os from "node:os";
import { spawn, execFileSync } from "node:child_process";
import { fileURLToPath } from "node:url";
import { DURATION } from "../src/timeline.js";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const REPO_ROOT = path.resolve(ROOT, "..");
const SCREENSHOT_DIR = path.join(REPO_ROOT, "Z-picture");
const RENDERS_DIR = path.join(ROOT, "renders");

const args = process.argv.slice(2);
const KEYFRAMES_MODE = args.includes("--keyframes");
const KEYFRAMES_DIR = KEYFRAMES_MODE
  ? path.resolve(args[args.indexOf("--keyframes") + 1] || path.join(RENDERS_DIR, "keyframes"))
  : null;

const MIME = {
  ".html": "text/html; charset=utf-8",
  ".js": "application/javascript; charset=utf-8",
  ".mjs": "application/javascript; charset=utf-8",
  ".css": "text/css; charset=utf-8",
  ".png": "image/png",
  ".jpg": "image/jpeg",
  ".svg": "image/svg+xml",
  ".wav": "audio/wav",
  ".json": "application/json",
};

function findBrowser() {
  const candidates = [
    process.env.CHROME_PATH,
    "C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe",
    "C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe",
    "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe",
    "C:\\Program Files (x86)\\Google\\Chrome\\Application\\chrome.exe",
  ].filter(Boolean);
  for (const p of candidates) if (fs.existsSync(p)) return p;
  throw new Error("未找到本地 Chrome 或 Edge，请通过环境变量 CHROME_PATH 指定路径");
}

function startStaticServer() {
  return new Promise((resolve) => {
    const server = http.createServer((req, res) => {
      const urlPath = decodeURIComponent((req.url || "/").split("?")[0]);
      let filePath;
      if (urlPath.startsWith("/screenshots/")) {
        const rel = urlPath.slice("/screenshots/".length);
        filePath = path.join(SCREENSHOT_DIR, path.basename(rel));
      } else {
        const rel = urlPath === "/" ? "index.html" : urlPath.replace(/^\/+/, "");
        filePath = path.join(ROOT, rel);
      }
      if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
        res.writeHead(404);
        res.end("Not found");
        return;
      }
      const ext = path.extname(filePath).toLowerCase();
      res.writeHead(200, { "Content-Type": MIME[ext] || "application/octet-stream" });
      fs.createReadStream(filePath).pipe(res);
    });
    server.listen(0, "127.0.0.1", () => {
      const addr = server.address();
      resolve({ server, port: addr.port });
    });
  });
}

function launchBrowser(browserPath, url) {
  return new Promise((resolve, reject) => {
    const userDataDir = fs.mkdtempSync(path.join(os.tmpdir(), "aizhiku-video-"));
    const proc = spawn(
      browserPath,
      [
        "--headless=new",
        "--no-sandbox",
        "--disable-background-timer-throttling",
        "--disable-renderer-backgrounding",
        "--enable-webgl",
        "--ignore-gpu-blocklist",
        "--use-gl=angle",
        "--use-angle=swiftshader",
        "--enable-unsafe-swiftshader",
        "--hide-scrollbars",
        "--window-size=1920,1080",
        "--remote-debugging-port=0",
        "--remote-allow-origins=*",
        `--user-data-dir=${userDataDir}`,
        url,
      ],
      { stdio: ["ignore", "pipe", "pipe"] }
    );

    let stderrBuf = "";
    let settled = false;
    const timeout = setTimeout(() => {
      if (!settled) {
        settled = true;
        reject(new Error(`启动浏览器超时:\n${stderrBuf}`));
      }
    }, 20000);

    proc.stderr.on("data", (chunk) => {
      stderrBuf += chunk.toString();
      const m = stderrBuf.match(/DevTools listening on (ws:\/\/[^\s]+)/);
      if (m && !settled) {
        settled = true;
        clearTimeout(timeout);
        resolve({ proc, browserWsUrl: m[1], userDataDir });
      }
    });

    proc.on("exit", (code) => {
      if (!settled) {
        settled = true;
        clearTimeout(timeout);
        reject(new Error(`浏览器提前退出 (${code}):\n${stderrBuf}`));
      }
    });
  });
}

class CDPClient {
  constructor(wsUrl) {
    this.wsUrl = wsUrl;
    this.nextId = 1;
    this.pending = new Map();
  }
  connect() {
    return new Promise((resolve, reject) => {
      this.ws = new WebSocket(this.wsUrl);
      this.ws.addEventListener("open", () => resolve());
      this.ws.addEventListener("error", (e) => reject(new Error(`CDP WebSocket 连接失败: ${e.message || e}`)));
      this.ws.addEventListener("message", (ev) => {
        const msg = JSON.parse(typeof ev.data === "string" ? ev.data : ev.data.toString());
        if (msg.id && this.pending.has(msg.id)) {
          const { resolve, reject } = this.pending.get(msg.id);
          this.pending.delete(msg.id);
          if (msg.error) reject(new Error(msg.error.message || JSON.stringify(msg.error)));
          else resolve(msg.result);
        }
      });
    });
  }
  send(method, params = {}, sessionId = undefined) {
    return new Promise((resolve, reject) => {
      const id = this.nextId++;
      this.pending.set(id, { resolve, reject });
      const payload = { id, method, params };
      if (sessionId) payload.sessionId = sessionId;
      this.ws.send(JSON.stringify(payload));
    });
  }
  close() {
    try { this.ws.close(); } catch {}
  }
}

async function waitForPageTarget(cdp) {
  for (let i = 0; i < 40; i++) {
    const { targetInfos } = await cdp.send("Target.getTargets");
    const page = targetInfos.find((t) => t.type === "page" && t.url.includes("127.0.0.1"));
    if (page) return page.targetId;
    await new Promise((r) => setTimeout(r, 150));
  }
  throw new Error("未找到已加载舞台页面的 Page Target");
}

async function evalJs(cdp, sessionId, expression, awaitPromise = false) {
  const res = await cdp.send(
    "Runtime.evaluate",
    { expression, awaitPromise, returnByValue: true },
    sessionId
  );
  if (res.exceptionDetails) {
    throw new Error(`页面 JS 异常: ${JSON.stringify(res.exceptionDetails)}`);
  }
  return res.result?.value;
}

async function main() {
  if (typeof WebSocket === "undefined") {
    throw new Error("请使用 node --experimental-websocket 运行本脚本（Node 22+ 原生内置）");
  }

  const browserPath = findBrowser();
  const { server, port } = await startStaticServer();
  const url = `http://127.0.0.1:${port}/index.html`;
  let browserProc = null;
  let userDataDir = null;
  let cdp = null;

  try {
    console.log(`启动静态舞台服务: ${url}`);
    const launched = await launchBrowser(browserPath, url);
    browserProc = launched.proc;
    userDataDir = launched.userDataDir;

    cdp = new CDPClient(launched.browserWsUrl);
    await cdp.connect();
    const targetId = await waitForPageTarget(cdp);
    const { sessionId } = await cdp.send("Target.attachToTarget", { targetId, flatten: true });
    await cdp.send("Emulation.setDeviceMetricsOverride", {
      width: 1920,
      height: 1080,
      deviceScaleFactor: 1,
      mobile: false,
    }, sessionId);

    // 等待 Three.js 场景与全部截图纹理加载编译完毕
    for (let i = 0; i < 100; i++) {
      const hasReady = await evalJs(cdp, sessionId, "Boolean(window.aiZhiKuReady)");
      if (hasReady) break;
      await new Promise((r) => setTimeout(r, 150));
    }
    await evalJs(cdp, sessionId, "window.aiZhiKuReady", true);
    console.log("3D 立体书场景与 16 张界面截图纹理加载完成。");

    if (KEYFRAMES_MODE) {
      fs.mkdirSync(KEYFRAMES_DIR, { recursive: true });
      const samples = [
        { name: "kf-01-cover.png", t: 0.6 },
        { name: "kf-02-resources.png", t: 7.5 },
        { name: "kf-03-collab.png", t: 13.6 },
        { name: "kf-04-workflow.png", t: 19.0 },
        { name: "kf-05-ai-safety.png", t: 25.4 },
        { name: "kf-06-finale.png", t: 30.8 },
      ];
      for (const s of samples) {
        await evalJs(cdp, sessionId, `window.renderAt(${s.t}, true)`);
        const shot = await cdp.send("Page.captureScreenshot", { format: "png" }, sessionId);
        const out = path.join(KEYFRAMES_DIR, s.name);
        fs.writeFileSync(out, Buffer.from(shot.data, "base64"));
        console.log(`关键帧已导出: ${out} (t=${s.t}s)`);
      }
      return;
    }

    // 1. 先合成最新对点音轨
    execFileSync(process.execPath, [path.join(ROOT, "scripts", "sound.mjs")], { stdio: "inherit" });
    const wavPath = path.join(ROOT, "assets", "audio", "mix.wav");
    fs.mkdirSync(RENDERS_DIR, { recursive: true });
    const mp4Path = path.join(RENDERS_DIR, "aiZhiKu-intro.mp4");
    const webpPath = path.join(SCREENSHOT_DIR, "aiZhiKu-intro-preview.webp");

    // 2. 启动 FFmpeg 接收 24 fps 帧流并压制适配 GitHub（≤10MB）的 1080p 有声 MP4
    const FPS = 24;
    const totalFrames = Math.round(DURATION * FPS);
    const ffmpeg = spawn(
      "ffmpeg",
      [
        "-y",
        "-f", "image2pipe",
        "-vcodec", "mjpeg",
        "-framerate", String(FPS),
        "-i", "pipe:0",
        "-i", wavPath,
        "-vf", "hqdn3d=1.5:1.5:3:3",
        "-c:v", "libx264",
        "-preset", "slow",
        "-crf", "25",
        "-pix_fmt", "yuv420p",
        "-c:a", "aac",
        "-b:a", "96k",
        "-shortest",
        "-movflags", "+faststart",
        mp4Path,
      ],
      { stdio: ["pipe", "inherit", "pipe"] }
    );

    let ffErr = "";
    ffmpeg.stderr.on("data", (d) => { ffErr += d.toString(); });
    const ffDone = new Promise((resolve, reject) => {
      ffmpeg.on("close", (code) => (code === 0 ? resolve() : reject(new Error(`FFmpeg 失败 (${code}):\n${ffErr}`))));
    });

    // 逐帧步进：一拍二定格索引相同且字幕未变化时直接复用上一帧 JPEG Buffer
    let lastKey = "";
    let lastBuf = null;
    let uniqueCaptures = 0;

    for (let i = 0; i < totalFrames; i++) {
      const t = i / FPS;
      const state = await evalJs(
        cdp,
        sessionId,
        `(() => { const f = window.renderAt(${t.toFixed(4)}); const el = document.getElementById('caption-paper'); return f + '|' + el.style.opacity + '|' + el.textContent; })()`
      );
      if (state !== lastKey || !lastBuf) {
        const shot = await cdp.send("Page.captureScreenshot", { format: "jpeg", quality: 92 }, sessionId);
        lastBuf = Buffer.from(shot.data, "base64");
        lastKey = state;
        uniqueCaptures++;
      }
      if (!ffmpeg.stdin.write(lastBuf)) {
        await new Promise((r) => ffmpeg.stdin.once("drain", r));
      }
      if ((i + 1) % 96 === 0 || i === totalFrames - 1) {
        const pct = Math.round(((i + 1) / totalFrames) * 100);
        console.log(`渲染进度: ${pct}% (${i + 1}/${totalFrames} 帧, 实际截图 ${uniqueCaptures} 次)`);
      }
    }
    ffmpeg.stdin.end();
    await ffDone;

    const mp4SizeMB = (fs.statSync(mp4Path).size / (1024 * 1024)).toFixed(2);
    console.log(`✅ 1080p 有声 MP4 渲染完成: ${mp4Path} (${mp4SizeMB} MB)`);

    // 3. 基于成片 MP4 生成轻量高画质循环动画 WebP（≤5MB，适合 GitHub README 秒开展示）
    console.log("正在生成 GitHub README 循环预览动图 (WebP)...");
    execFileSync("ffmpeg", [
      "-y", "-i", mp4Path,
      "-vf", "fps=8,scale=800:-1:flags=lanczos,hqdn3d=3:3:5:5",
      "-vcodec", "libwebp",
      "-lossless", "0",
      "-compression_level", "5",
      "-q:v", "68",
      "-loop", "0",
      "-an",
      webpPath,
    ], { stdio: "ignore" });
    const webpSizeMB = (fs.statSync(webpPath).size / (1024 * 1024)).toFixed(2);
    console.log(`✅ 预览动图生成完成: ${webpPath} (${webpSizeMB} MB)`);
  } finally {
    if (cdp) cdp.close();
    if (browserProc) {
      try { browserProc.kill(); } catch {}
    }
    server.close();
    if (userDataDir) {
      try { fs.rmSync(userDataDir, { recursive: true, force: true }); } catch {}
    }
  }
}

main().catch((err) => {
  console.error(err);
  process.exit(1);
});
