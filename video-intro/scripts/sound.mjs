#!/usr/bin/env node
// sound.mjs — 纯 Node 零依赖纸艺 Foley 音效 + 柔和八音盒配乐合成器（与 src/timeline.js 毫秒级对点）
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { T, DURATION } from "../src/timeline.js";

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const SR = 48000;
const N = Math.ceil(DURATION * SR);
const TAU = Math.PI * 2;

let seed = 0x51a7c3d9;
const rand = () => {
  seed ^= seed << 13; seed >>>= 0;
  seed ^= seed >>> 17; seed >>>= 0;
  seed ^= seed << 5; seed >>>= 0;
  return seed / 4294967296;
};
const nz = () => rand() * 2 - 1;
const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
const hz = (m) => 440 * Math.pow(2, (m - 69) / 12);

class BQ {
  constructor(type = "bp", f = 1000, q = 1) {
    this.z1 = 0; this.z2 = 0;
    this.set(type, f, q);
  }
  set(type, f, q) {
    f = clamp(f, 20, SR * 0.45);
    q = Math.max(0.1, q);
    const w = (TAU * f) / SR, c = Math.cos(w), s = Math.sin(w), al = s / (2 * q);
    let b0, b1, b2;
    if (type === "lp") { b0 = (1 - c) / 2; b1 = 1 - c; b2 = b0; }
    else if (type === "hp") { b0 = (1 + c) / 2; b1 = -(1 + c); b2 = b0; }
    else { b0 = al; b1 = 0; b2 = -al; }
    const a0 = 1 + al;
    this.b0 = b0 / a0; this.b1 = b1 / a0; this.b2 = b2 / a0;
    this.a1 = (-2 * c) / a0; this.a2 = (1 - al) / a0;
  }
  p(x) {
    const y = this.b0 * x + this.z1;
    this.z1 = this.b1 * x - this.a1 * y + this.z2;
    this.z2 = this.b2 * x - this.a2 * y;
    return y;
  }
}

const stem = () => ({ L: new Float32Array(N), R: new Float32Array(N) });
const foley = stem();
const music = stem();

const panLR = (p) => {
  const a = ((clamp(p, -1, 1) + 1) * Math.PI) / 4;
  return [Math.cos(a), Math.sin(a)];
};

function place(st, t0, buf, pan = 0, gain = 1) {
  const [gl, gr] = panLR(pan);
  const s0 = Math.round(t0 * SR);
  for (let i = 0; i < buf.length; i++) {
    const k = s0 + i;
    if (k < 0 || k >= N) continue;
    st.L[k] += buf[i] * gl * gain;
    st.R[k] += buf[i] * gr * gain;
  }
}

function paper({ dur = 0.28, f0 = 1600, f1 = 3000, q = 1.2, attack = 0.02, decay = 0.6, grit = 0.45, amp = 0.5 }) {
  const n = Math.max(1, Math.floor(dur * SR));
  const out = new Float32Array(n);
  const bq = new BQ("bp", f0, q);
  let g = 1;
  for (let i = 0; i < n; i++) {
    const u = i / n;
    if ((i & 31) === 0) {
      bq.set("bp", f0 * Math.pow(f1 / f0, u), q);
      g = 1 - grit + grit * rand() * 1.5;
    }
    const env = Math.min(1, i / (attack * SR + 1)) * Math.pow(1 - u, decay * 3);
    out[i] = bq.p(nz()) * env * g * amp * 3.0;
  }
  return out;
}

function knock({ f = 220, amp = 0.5, decay = 0.06 }) {
  const n = Math.floor(0.22 * SR);
  const out = new Float32Array(n);
  for (const [r, a] of [[1, 1], [2.3, 0.48], [3.9, 0.22]]) {
    let ph = rand() * TAU;
    const w = (TAU * f * r) / SR;
    for (let i = 0; i < n; i++) {
      ph += w;
      out[i] += Math.sin(ph) * a * Math.exp(-i / ((decay * SR) / r));
    }
  }
  for (let i = 0; i < 180; i++) out[i] += nz() * 0.5 * Math.exp(-i / 36);
  for (let i = 0; i < n; i++) out[i] *= amp;
  return out;
}

function pop({ amp = 0.45, pitch = 1 }) {
  const a = paper({ dur: 0.085, f0: 920 * pitch, f1: 4000 * pitch, q: 1.4, attack: 0.004, decay: 0.3, grit: 0.3, amp: amp * 0.78 });
  const b = knock({ f: 340 * pitch, amp: amp * 0.52, decay: 0.028 });
  const out = new Float32Array(Math.max(a.length, b.length + 2200));
  a.forEach((v, i) => (out[i] += v));
  b.forEach((v, i) => (out[i + 2200] += v));
  return out;
}

function click({ f = 2700, amp = 0.28, decay = 0.011 }) {
  const n = Math.floor(0.055 * SR);
  const out = new Float32Array(n);
  const bq = new BQ("bp", f, 4);
  for (let i = 0; i < n; i++) {
    out[i] = (bq.p(nz()) * 2.8 + Math.sin((TAU * f * 0.5 * i) / SR) * 0.3) * Math.exp(-i / (decay * SR)) * amp;
  }
  return out;
}

// 金属八音盒拨片音色（清澈温暖，带轻微高频泛音）
function note(t0, midi, { amp = 0.14, decay = 1.5, bright = 1, pan = 0 } = {}) {
  const f = hz(midi);
  const dur = Math.min(3.4, decay * 2.2);
  const n = Math.floor(dur * SR);
  const buf = new Float32Array(n);
  const partials = [
    [1, 1.0, 1.0],
    [2.002, 0.28 * bright, 0.55],
    [3.008, 0.12 * bright, 0.32],
    [4.55, 0.06 * bright, 0.14],
  ];
  for (const [r, a, d] of partials) {
    const w = (TAU * f * r) / SR;
    const tau = Math.max(0.02, decay * d) * SR;
    for (let i = 0; i < n; i++) {
      const atk = Math.min(1, i / (0.004 * SR));
      buf[i] += Math.sin(w * i) * a * atk * Math.exp(-i / tau);
    }
  }
  for (let i = 0; i < Math.min(n, 240); i++) buf[i] += nz() * 0.07 * bright * Math.exp(-i / 35);
  place(music, t0, buf, pan || ((midi - 68) / 28) * 0.35, amp);
}

const F = (t, buf, pan = 0, gain = 1) => place(foley, t, buf, pan, gain);

// ---------------------------------------------------------------- Foley 对点编排
// 1. 开书
F(T.bookOpen, paper({ dur: 0.72, f0: 650, f1: 2100, q: 0.85, attack: 0.06, decay: 0.42, amp: 0.42 }), 0);
F(T.bookOpen + 0.62, knock({ f: 165, amp: 0.36, decay: 0.07 }), 0);

// 2. 5 个拉舌滑出 + 标签弹起
for (let i = 0; i < 5; i++) {
  const pan = (i - 2) * 0.28;
  F(T.tabsOut + i * T.tabStep, paper({ dur: 0.22, f0: 1400, f1: 2800, q: 1.8, amp: 0.22 }), pan);
  F(T.tagsUp + i * T.tagStep, pop({ amp: 0.24, pitch: 0.92 + i * 0.06 }), pan);
}

// 3. 5 次拉舌抽拉
T.pull.forEach((tp, i) => {
  const pan = (i - 2) * 0.26;
  F(tp, paper({ dur: 0.26, f0: 1300 + i * 160, f1: 3200 + i * 180, q: 1.9, amp: 0.34, grit: 0.75 }), pan);
  F(tp + 0.14, click({ f: 2400 + i * 220, amp: 0.22 }), pan);
});

// 4. 顶部背景画卷垂落 + 3 张资源立牌弹起
F(T.scroll[0], paper({ dur: T.scroll[1] - T.scroll[0], f0: 800, f1: 1900, q: 0.9, attack: 0.08, decay: 0.3, amp: 0.3 }), 0);
for (let i = 0; i < 3; i++) {
  F(T.resCards + i * T.resStep, pop({ amp: 0.32, pitch: 0.95 + i * 0.1 }), (i - 1) * 0.4);
  F(T.resDown + i * 0.05, paper({ dur: 0.18, f0: 1800, f1: 900, amp: 0.18 }), (i - 1) * 0.35);
}

// 5. 手风琴屏风展开 + 4 张初始卡片滑入
F(T.accRise, paper({ dur: 0.3, f0: 700, f1: 2000, amp: 0.32 }), 0);
F(T.accOpen[0], paper({ dur: 0.85, f0: 950, f1: 2500, q: 1.1, amp: 0.28, grit: 0.65 }), 0);
for (let i = 0; i < 4; i++) {
  F(T.stage1In + i * T.stage1Step, paper({ dur: 0.18, f0: 1900, f1: 3100, amp: 0.2 }), (i - 1.5) * 0.28);
  F(T.stage1In + i * T.stage1Step + 0.14, click({ f: 2500 + i * 180, amp: 0.18 }), (i - 1.5) * 0.28);
}

// 6. 两轮 6 条百叶窗翻面（轻快机械翻页沙沙声）
for (const base of [T.slat1, T.slat2]) {
  for (let i = 0; i < 4; i++) {
    const pan = (i - 1.5) * 0.3;
    for (let k = 0; k < 6; k++) {
      const ts = base + i * T.slat1Step + k * T.slatLag;
      F(ts, click({ f: 2200 + k * 210, amp: 0.13, decay: 0.008 }), pan);
      if (k % 2 === 0) F(ts, paper({ dur: 0.12, f0: 1800, f1: 3600, q: 2.0, amp: 0.11 }), pan);
    }
    F(base + i * T.slat1Step + 0.34, pop({ amp: 0.22, pitch: 1.05 + i * 0.07 }), pan);
  }
}

// 7. 四层 AI 防线盾牌 + 左右技术栈铭牌 + 5 个对勾
for (let i = 0; i < 4; i++) {
  F(T.shields + i * T.shieldStep, pop({ amp: 0.28, pitch: 0.92 + i * 0.1 }), (i - 1.5) * 0.32);
}
F(T.stackCards, pop({ amp: 0.32, pitch: 0.88 }), -0.45);
F(T.stackCards + 0.16, pop({ amp: 0.32, pitch: 1.02 }), 0.45);
for (let i = 0; i < 5; i++) {
  F(T.checks + i * T.checkStep, click({ f: 3000 + i * 240, amp: 0.24 }), (i - 2) * 0.26);
}

// ---------------------------------------------------------------- 八音盒配乐编排（温暖治愈 F 大调）
// 序幕开书琶音
[65, 69, 72, 74, 77].forEach((m, i) => note(T.bookOpen + 0.08 + i * 0.09, m, { amp: 0.11, decay: 1.4 }));
[65, 67, 69, 72, 74].forEach((m, i) => note(T.tagsUp + i * T.tagStep + 0.06, m, { amp: 0.13, decay: 1.4 }));

// 主体随 5 个拉舌逐层丰满的和声分解（4.8s ~ 28.8s）
const STEP = 0.32;
const CHORDS = [
  { from: 0, arp: [65, 69, 72, 69], bass: 41, top: [77, 81] },        // F
  { from: T.pull[1], arp: [62, 65, 69, 65], bass: 38, top: [74, 77] }, // Dm
  { from: T.pull[2], arp: [58, 62, 65, 62], bass: 34, top: [74, 77] }, // Bb
  { from: T.pull[3], arp: [60, 64, 67, 64], bass: 36, top: [72, 76] }, // C
  { from: T.pull[4], arp: [65, 69, 72, 77], bass: 41, top: [81, 84] }, // Fmaj7
];
const chordAt = (t) => {
  let c = CHORDS[0];
  for (const k of CHORDS) if (t >= k.from) c = k;
  return c;
};

let idx = 0;
for (let t = T.pull[0] + 0.05; t < 29.0; t += STEP, idx++) {
  const c = chordAt(t);
  note(t, c.arp[idx % 4], { amp: 0.11, decay: 1.25 });
  if (t >= T.pull[1] && idx % 4 === 0) note(t, c.bass + (idx % 8 === 0 ? 12 : 0), { amp: 0.12, decay: 2.0, bright: 0.45 });
  if (t >= T.pull[2] && idx % 2 === 1) note(t, c.top[(idx >> 1) % 2], { amp: 0.075, decay: 1.1, bright: 1.1 });
}

// 5 个确认对勾清脆上升音
[72, 74, 77, 79, 81].forEach((m, i) => note(T.checks + i * T.checkStep, m, { amp: 0.12, decay: 1.4, bright: 1.25 }));

// 结尾温暖完整和弦 + 余韵
[41, 53, 65, 69, 72, 77, 81].forEach((m, i) => {
  note(29.35 + i * 0.045, m, { amp: m < 55 ? 0.13 : 0.11, decay: 2.6, bright: m < 55 ? 0.5 : 1.05 });
});
note(30.45, 79, { amp: 0.09, decay: 1.4 });
note(30.8, 77, { amp: 0.11, decay: 2.0 });

// ---------------------------------------------------------------- 混响 + 母带平衡 + 导出 WAV
function reverb(st, { wet = 0.25, size = 1, damp = 0.35, fb = 0.83 }) {
  const combs = [1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617].map((l) => Math.round(l * size));
  const aps = [556, 441, 341, 225].map((l) => Math.round(l * size));
  for (const [ch, off] of [["L", 0], ["R", 23]]) {
    const x = st[ch], y = new Float32Array(N);
    const cb = combs.map((l) => ({ b: new Float32Array(l + off), i: 0, f: 0 }));
    const ap = aps.map((l) => ({ b: new Float32Array(l + off), i: 0 }));
    for (let n = 0; n < N; n++) {
      let acc = 0;
      for (const c of cb) {
        const o = c.b[c.i];
        c.f = o * (1 - damp) + c.f * damp;
        c.b[c.i] = x[n] * 0.015 + c.f * fb;
        c.i = (c.i + 1) % c.b.length;
        acc += o;
      }
      for (const a of ap) {
        const bo = a.b[a.i];
        const o = -acc + bo;
        a.b[a.i] = acc + bo * 0.5;
        a.i = (a.i + 1) % a.b.length;
        acc = o;
      }
      y[n] = acc;
    }
    for (let n = 0; n < N; n++) x[n] += y[n] * wet * 8;
  }
}

reverb(music, { wet: 0.34, size: 1.12, damp: 0.3, fb: 0.84 });
reverb(foley, { wet: 0.09, size: 0.55, damp: 0.45, fb: 0.68 });

const peakOf = (st) => { let m = 1e-9; for (let i = 0; i < N; i++) m = Math.max(m, Math.abs(st.L[i]), Math.abs(st.R[i])); return m; };
const rmsOf = (st) => { let s = 0; for (let i = 0; i < N; i++) s += st.L[i] * st.L[i] + st.R[i] * st.R[i]; return Math.sqrt(Math.max(1e-12, s / (2 * N))); };
const scale = (st, g) => { for (let i = 0; i < N; i++) { st.L[i] *= g; st.R[i] *= g; } };
const db = (d) => Math.pow(10, d / 20);
const todb = (v) => (20 * Math.log10(Math.max(1e-9, v))).toFixed(1);

scale(foley, db(-6.0) / peakOf(foley));
scale(music, db(-20.0) / rmsOf(music)); // 无外部人声配音，八音盒清晰温暖

// 结尾 0.8s 平滑淡出
const fadeStart = Math.round((DURATION - 0.8) * SR);
for (const st of [foley, music]) {
  for (let i = fadeStart; i < N; i++) {
    const g = 0.5 + 0.5 * Math.cos((Math.PI * (i - fadeStart)) / (N - fadeStart));
    st.L[i] *= g;
    st.R[i] *= g;
  }
}

const mix = stem();
for (let i = 0; i < N; i++) {
  mix.L[i] = foley.L[i] + music.L[i];
  mix.R[i] = foley.R[i] + music.R[i];
}
const mp = peakOf(mix);
if (mp > db(-1.0)) scale(mix, db(-1.0) / mp);

function writeWav(file, st) {
  const bytes = 44 + N * 4;
  const b = Buffer.alloc(bytes);
  b.write("RIFF", 0); b.writeUInt32LE(bytes - 8, 4); b.write("WAVE", 8); b.write("fmt ", 12);
  b.writeUInt32LE(16, 16); b.writeUInt16LE(1, 20); b.writeUInt16LE(2, 22);
  b.writeUInt32LE(SR, 24); b.writeUInt32LE(SR * 4, 28); b.writeUInt16LE(4, 32); b.writeUInt16LE(16, 34);
  b.write("data", 36); b.writeUInt32LE(N * 4, 40);
  let o = 44;
  for (let i = 0; i < N; i++) {
    const d1 = (rand() - rand()) / 32768;
    const d2 = (rand() - rand()) / 32768;
    b.writeInt16LE(Math.round(clamp(st.L[i] + d1, -1, 1) * 32767), o);
    b.writeInt16LE(Math.round(clamp(st.R[i] + d2, -1, 1) * 32767), o + 2);
    o += 4;
  }
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, b);
}

const outFile = path.join(ROOT, "assets", "audio", "mix.wav");
writeWav(outFile, mix);
console.log(`已合成音轨: ${outFile} (${DURATION}s, ${SR}Hz, mix peak ${todb(peakOf(mix))} dBFS)`);
