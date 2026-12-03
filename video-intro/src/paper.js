// paper.js — 程序化纸张材质、手剪边缘、印章纹理与截图装裱工具
import * as THREE from "three";
import { stream } from "./handmade.js";

// 直接使用系统全量思源宋体/微软雅黑，保证所有中文汉字零缺字
export const FONT = {
  serif: (w, px) => `${w} ${px}px "Noto Serif SC", "STZhongsong", "SimSun", serif`,
  sans: (w, px) => `${w} ${px}px "Noto Sans SC", "Microsoft YaHei", sans-serif`,
  mono: (w, px) => `${w} ${px}px "Consolas", "Cascadia Mono", monospace`,
};

let MAX_ANISO = 8;
export function setMaxAniso(n) { MAX_ANISO = n; }

export function canvas(w, h) {
  const c = document.createElement("canvas");
  c.width = w;
  c.height = h;
  return c;
}

export function toTexture(c, { srgb = true, repeat = null } = {}) {
  const t = new THREE.CanvasTexture(c);
  if (srgb) t.colorSpace = THREE.SRGBColorSpace;
  t.anisotropy = MAX_ANISO;
  t.generateMipmaps = true;
  t.minFilter = THREE.LinearMipmapLinearFilter;
  if (repeat) {
    t.wrapS = t.wrapT = THREE.RepeatWrapping;
    t.repeat.set(repeat[0], repeat[1]);
  }
  return t;
}

// 预加载 ../Z-picture/ 中的真实项目截图
export async function loadScreenshots(files) {
  const map = {};
  await Promise.all(
    files.map(
      (name) =>
        new Promise((resolve, reject) => {
          const img = new Image();
          img.crossOrigin = "anonymous";
          img.onload = () => {
            map[name] = img;
            resolve();
          };
          img.onerror = (e) => reject(new Error(`截图加载失败: ${name}`));
          img.src = `/screenshots/${encodeURIComponent(name)}`;
        })
    )
  );
  return map;
}

// 按 cover/contain 将截图高质量绘制进指定矩形框，并叠一层极轻的纸纤维质感
export function drawFittedImage(g, img, x, y, w, h, { mode = "cover", radius = 10, paperGrain = 0.08 } = {}) {
  if (!img) return;
  g.save();
  g.beginPath();
  const r = Math.min(radius, w / 2, h / 2);
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
  g.clip();

  g.fillStyle = "#f4f2ec";
  g.fillRect(x, y, w, h);

  const ir = img.width / img.height;
  const br = w / h;
  let dw = w, dh = h, dx = x, dy = y;
  if (mode === "cover") {
    if (ir > br) {
      dh = h;
      dw = h * ir;
      dx = x - (dw - w) / 2;
    } else {
      dw = w;
      dh = w / ir;
      dy = y - (dh - h) / 2;
    }
  } else {
    if (ir > br) {
      dw = w;
      dh = w / ir;
      dy = y + (h - dh) / 2;
    } else {
      dh = h;
      dw = h * ir;
      dx = x + (w - dw) / 2;
    }
  }
  g.imageSmoothingEnabled = true;
  g.imageSmoothingQuality = "high";
  g.drawImage(img, dx, dy, dw, dh);

  // 极轻的印刷暖调与细纤维叠层，让屏幕截图和手工纸书视觉融为一体
  if (paperGrain > 0) {
    g.fillStyle = `rgba(244, 234, 214, ${paperGrain})`;
    g.fillRect(x, y, w, h);
  }
  g.restore();

  // 精致纸框描边
  g.save();
  g.strokeStyle = "rgba(42, 36, 30, 0.22)";
  g.lineWidth = 3;
  g.beginPath();
  g.moveTo(x + r, y);
  g.arcTo(x + w, y, x + w, y + h, r);
  g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r);
  g.arcTo(x, y, x + w, y, r);
  g.closePath();
  g.stroke();
  g.restore();
}

export function paperFill(g, w, h, color, { seed = 1, fibres = 1, mottle = 0.05, speck = 1 } = {}) {
  const r = stream(seed);
  g.fillStyle = color;
  g.fillRect(0, 0, w, h);

  const blobs = Math.round((w * h) / 9500);
  for (let i = 0; i < blobs; i++) {
    const x = r() * w, y = r() * h, rad = 20 + r() * 88;
    const gr = g.createRadialGradient(x, y, 0, x, y, rad);
    const a = mottle * (r() * 0.9 + 0.1);
    gr.addColorStop(0, r() < 0.5 ? `rgba(255,255,255,${a})` : `rgba(80,60,40,${a * 0.7})`);
    gr.addColorStop(1, "rgba(0,0,0,0)");
    g.fillStyle = gr;
    g.fillRect(x - rad, y - rad, rad * 2, rad * 2);
  }

  const n = Math.round(((w * h) / 1500) * fibres);
  g.lineCap = "round";
  for (let i = 0; i < n; i++) {
    const x = r() * w, y = r() * h, len = 4 + r() * 15, a = r() * Math.PI;
    g.strokeStyle = r() < 0.55 ? `rgba(255,255,255,${0.1 + r() * 0.15})` : `rgba(60,45,30,${0.05 + r() * 0.08})`;
    g.lineWidth = 0.6 + r() * 0.85;
    g.beginPath();
    g.moveTo(x, y);
    g.quadraticCurveTo(
      x + Math.cos(a) * len * 0.5 + (r() - 0.5) * 4,
      y + Math.sin(a) * len * 0.5 + (r() - 0.5) * 4,
      x + Math.cos(a) * len,
      y + Math.sin(a) * len
    );
    g.stroke();
  }

  const s = Math.round(((w * h) / 5500) * speck);
  for (let i = 0; i < s; i++) {
    g.fillStyle = `rgba(40,30,20,${0.07 + r() * 0.18})`;
    const d = 0.6 + r() * 1.4;
    g.fillRect(r() * w, r() * h, d, d);
  }
}

export function cutPath(g, pts, { seed = 7, wobble = 1.2, step = 12 } = {}) {
  const r = stream(seed);
  g.beginPath();
  for (let i = 0; i < pts.length; i++) {
    const [x0, y0] = pts[i];
    const [x1, y1] = pts[(i + 1) % pts.length];
    const len = Math.hypot(x1 - x0, y1 - y0);
    const n = Math.max(1, Math.round(len / step));
    for (let k = 0; k < n; k++) {
      const u = k / n;
      const x = x0 + (x1 - x0) * u + (r() - 0.5) * wobble * 2;
      const y = y0 + (y1 - y0) * u + (r() - 0.5) * wobble * 2;
      if (i === 0 && k === 0) g.moveTo(x, y);
      else g.lineTo(x, y);
    }
  }
  g.closePath();
}

export function label(g, s, x, y, o = {}) {
  g.save();
  g.translate(x, y);
  if (o.rot) g.rotate(o.rot);
  g.font = o.font || FONT.serif(900, 48);
  g.fillStyle = o.color || "#1e1b18";
  g.textAlign = o.align || "center";
  g.textBaseline = o.baseline || "middle";
  if (o.spacing) g.letterSpacing = `${o.spacing}px`;
  if (o.alpha != null) g.globalAlpha = o.alpha;
  g.fillText(s, 0, 0);
  g.restore();
}

export function stampDistress(g, x, y, w, h, seed = 3, amount = 0.25) {
  const r = stream(seed);
  g.save();
  g.globalCompositeOperation = "destination-out";
  const n = Math.round(((w * h) / 70) * amount);
  for (let i = 0; i < n; i++) {
    g.fillStyle = `rgba(0,0,0,${0.25 + r() * 0.65})`;
    const d = 0.6 + r() * 2.0;
    g.fillRect(x + r() * w, y + r() * h, d, d);
  }
  g.restore();
}
