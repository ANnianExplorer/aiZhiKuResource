// scene.js — aiZhiKuResource 3D 纸艺立体书主舞台与时间轴状态机
import * as THREE from "three";
import { makeClock, createPost, srnd } from "./handmade.js";
import { toTexture, setMaxAniso, loadScreenshots } from "./paper.js";
import * as A from "./art.js";
import { T, SHOTS, CUES } from "./timeline.js";

const W = 1920, H = 1080, HP = Math.PI / 2, DEG = Math.PI / 180;

// ---------------------------------------------------------------- renderer
const cnv = document.getElementById("stage");
const renderer = new THREE.WebGLRenderer({
  canvas: cnv,
  antialias: false,
  preserveDrawingBuffer: true,
  powerPreference: "high-performance",
});
renderer.setPixelRatio(1);
renderer.setSize(W, H, false);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFShadowMap;
setMaxAniso(Math.min(8, renderer.capabilities.getMaxAnisotropy()));

const VARS = { fps: 12, jitter: 0.85, boil: 0.65, matter: 0.8, flicker: 0.75 };
const frameAt = makeClock(VARS.fps);

const scene = new THREE.Scene();
scene.background = new THREE.Color(0x130d09);
scene.fog = new THREE.Fog(0x130d09, 22, 46);
const camera = new THREE.PerspectiveCamera(28, W / H, 0.5, 90);
const post = createPost(renderer, W, H);

// ---------------------------------------------------------------- math & easing
const clamp = (v, a, b) => (v < a ? a : v > b ? b : v);
const lerp = (a, b, u) => a + (b - a) * u;
const E = {
  lin: (u) => u,
  out: (u) => 1 - Math.pow(1 - u, 3),
  in: (u) => u * u * u,
  inOut: (u) => (u < 0.5 ? 4 * u * u * u : 1 - Math.pow(-2 * u + 2, 3) / 2),
  sine: (u) => -(Math.cos(Math.PI * u) - 1) / 2,
  back: (u) => 1 + 2.5 * Math.pow(u - 1, 3) + 1.5 * Math.pow(u - 1, 2),
};

function tr(keys) {
  const isArr = Array.isArray(keys[0][1]);
  return (t) => {
    if (t <= keys[0][0]) return keys[0][1];
    for (let i = 1; i < keys.length; i++) {
      if (t < keys[i][0]) {
        const [t0, v0] = keys[i - 1];
        const [t1, v1, e] = keys[i];
        const u = t1 > t0 ? (e || E.inOut)((t - t0) / (t1 - t0)) : 1;
        return isArr ? v0.map((a, k) => a + (v1[k] - a) * u) : v0 + (v1 - v0) * u;
      }
    }
    return keys[keys.length - 1][1];
  };
}

// ---------------------------------------------------------------- mesh helpers
function tex(c, o) { return toTexture(c, o); }
function paperMat(map, { alpha = false, side = THREE.DoubleSide, rough = 0.9, color = 0xffffff } = {}) {
  return new THREE.MeshStandardMaterial({ map, color, roughness: rough, metalness: 0, side, alphaTest: alpha ? 0.45 : 0 });
}
function geoPlane(w, h, anchor = "center") {
  const g = new THREE.PlaneGeometry(w, h);
  if (anchor === "bottom") g.translate(0, h / 2, 0);
  else if (anchor === "top") g.translate(0, -h / 2, 0);
  else if (anchor === "leftBottom") g.translate(w / 2, h / 2, 0);
  else if (anchor === "left") g.translate(w / 2, 0, 0);
  return g;
}
function flatGeo(w, h) { return new THREE.PlaneGeometry(w, h).rotateX(-HP); }
function mk(geo, mat, { cast = true, receive = true } = {}) {
  const m = new THREE.Mesh(geo, mat);
  m.castShadow = cast;
  m.receiveShadow = receive;
  return m;
}
const group = (parent) => { const g = new THREE.Group(); (parent || scene).add(g); return g; };

function jit(o, id, fr, amt, rotAmt) {
  const j = VARS.jitter;
  if (j <= 0 || amt <= 0) return;
  o.position.x += srnd(id, fr, 1) * amt * j;
  o.position.z += srnd(id, fr, 2) * amt * j;
  o.position.y += srnd(id, fr, 3) * amt * 0.28 * j;
  const ra = (rotAmt == null ? amt * 0.85 : rotAmt) * j;
  o.rotation.y += srnd(id, fr, 4) * ra;
  o.rotation.z += srnd(id, fr, 5) * ra * 0.55;
}

// ---------------------------------------------------------------- 舞台几何参数
const BW = 6.6, BD = 3.2, FLOOR_Y = 0.062, PIV_Y = 0.085;
// 4 连手风琴屏风（宽屏截图友好比例）
const L = 1.42, PH = L * 840 / 1024;
const PIC_W = L * 928 / 1024, PIC_H = PH * 592 / 840;
const PIC_X = L * 0.5, PIC_Y = PH * 0.51;
const ACC_X0 = -2.78, ACC_Z0 = 1.52, ALPHA_OPEN = 11 * DEG, ALPHA_SHUT = 87 * DEG;
const TAB_X = [-2.6, -1.3, 0, 1.3, 2.6], TAB_LEN = 1.02, FAN = 0.17, TAB_Z = 2.62, PULL = 0.28, TAG_TILT = -0.44;

function chain(alpha) {
  const pts = [[ACC_X0, 0]], yaws = [];
  for (let i = 0; i < 4; i++) {
    const s = i % 2 === 0 ? 1 : -1;
    const [x, z] = pts[i];
    pts.push([x + L * Math.cos(alpha), z + s * L * Math.sin(alpha)]);
    yaws.push(-s * alpha);
  }
  return { pts, yaws };
}
const OPEN_CHAIN = chain(ALPHA_OPEN);
const PANEL_CX = [0, 1, 2, 3].map((i) => (OPEN_CHAIN.pts[i][0] + OPEN_CHAIN.pts[i + 1][0]) / 2);

const O = {};
const TR = {};

// ---------------------------------------------------------------- 场景构建
async function build() {
  const screenshots = await loadScreenshots(A.SCREENSHOT_FILES);

  // 灯光：温暖书桌主聚光 + 柔冷背光 + 右侧暖反光 + 半球环境光
  const key = new THREE.SpotLight(0xffe4c2, 3.2, 0, 0.68, 0.85, 0);
  key.position.set(-7.2, 12.6, 10.6);
  key.target.position.set(0, 0.3, 1.5);
  key.castShadow = true;
  key.shadow.mapSize.set(4096, 4096);
  key.shadow.camera.near = 4;
  key.shadow.camera.far = 40;
  key.shadow.bias = -0.00018;
  key.shadow.normalBias = 0.012;
  key.shadow.radius = 3;
  scene.add(key, key.target);

  const rim = new THREE.DirectionalLight(0xdce6f7, 0.55);
  rim.position.set(6, 7, -9);
  const bounce = new THREE.DirectionalLight(0xffd9b0, 0.48);
  bounce.position.set(9, 4.5, 7);
  const fill = new THREE.HemisphereLight(0xfff1e0, 0x2a1f18, 0.72);
  scene.add(rim, bounce, fill);
  O.key = key;
  O.keyBase = key.intensity;

  // 胡桃木桌面
  const tableTex = tex(A.drawTable(2048), { repeat: [7, 7] });
  const table = mk(
    new THREE.PlaneGeometry(56, 56).rotateX(-HP),
    new THREE.MeshStandardMaterial({ map: tableTex, roughness: 0.78, metalness: 0 }),
    { cast: false }
  );
  scene.add(table);

  // 精装立体书主体
  const forestTex = tex(A.drawCover(1024, 512, false), { repeat: [3, 2] });
  const forestMat = new THREE.MeshStandardMaterial({ map: forestTex, roughness: 0.85 });
  const creamTex = tex(A.drawPaperSheet(2048, 960, "#f4ede0", 801));

  const book = group();
  O.book = book;
  const bottomBoard = mk(new THREE.BoxGeometry(6.82, 0.05, 3.38), forestMat);
  bottomBoard.position.set(0, 0.025, 1.62);
  const floorPage = mk(flatGeo(BW, BD), paperMat(creamTex));
  floorPage.position.set(0, FLOOR_Y, 1.6);
  const spine = mk(new THREE.BoxGeometry(6.82, 0.13, 0.1), forestMat);
  spine.position.set(0, 0.065, -0.04);
  const block = mk(new THREE.BoxGeometry(6.5, 0.026, 3.16), new THREE.MeshStandardMaterial({ color: 0xefe6d6, roughness: 0.95 }));
  block.position.set(0, 0.068, 1.6);
  book.add(bottomBoard, floorPage, spine, block);
  O.block = block;

  // 书本上封面（绕书脊旋转翻开）
  const cover = group(book);
  cover.position.set(0, PIV_Y, 0);
  const bf = group(cover);
  bf.rotation.x = HP;
  const backPage = mk(geoPlane(BW, BD, "bottom"), paperMat(creamTex));
  backPage.position.z = 0.003;
  const topBoard = mk(new THREE.BoxGeometry(6.82, 3.38, 0.05).translate(0, 1.62, 0), forestMat);
  topBoard.position.z = -0.03;
  const titleTex = tex(A.drawCover(2048, 980, true));
  const title = mk(
    new THREE.PlaneGeometry(6.62, 3.18).rotateX(Math.PI),
    new THREE.MeshStandardMaterial({ map: titleTex, roughness: 0.58, metalness: 0.08 }),
    { cast: false }
  );
  title.position.set(0, 1.62, -0.057);
  bf.add(backPage, topBoard, title);
  O.cover = cover;
  O.bf = bf;

  // 拉舌 1：顶部背景卷轴（公共空间资源.png）+ 卷轴木滚筒
  const worldTex = tex(A.drawBackdropScroll(screenshots));
  const scrollMesh = mk(geoPlane(BW - 0.02, BD - 0.02, "top"), paperMat(worldTex, { rough: 0.82 }), { cast: false });
  scrollMesh.position.set(0, BD - 0.01, 0.01);
  const roller = mk(
    new THREE.CylinderGeometry(0.072, 0.072, 6.72, 24).rotateZ(HP),
    paperMat(tex(A.drawPaperSheet(512, 256, "#efe6d4", 802)))
  );
  bf.add(scrollMesh, roller);
  O.scroll = scrollMesh;
  O.worldTex = worldTex;
  O.roller = roller;

  const standee = (w, h, map, parent = book) => {
    const pivot = group(parent);
    const m = mk(geoPlane(w, h, "bottom"), paperMat(map, { alpha: true, rough: 0.85 }));
    pivot.add(m);
    return pivot;
  };

  // 拉舌 1 前景 3 张三类型资源立牌（图片上传 / 文档详情 / 视频详情）
  const resXs = [-2.05, 0, 2.05];
  const resYaws = [0.14, 0, -0.14];
  O.resCards = [0, 1, 2].map((i) => {
    const p = standee(1.88, 1.33, tex(A.drawResourceCard(i, screenshots)));
    p.position.set(resXs[i], FLOOR_Y, 1.48 + (i === 1 ? -0.12 : 0.08));
    p.userData.yaw = resYaws[i];
    return p;
  });

  // 拉舌 2–4 中央 4 连手风琴屏风（带 6 条百叶窗翻片，三阶段无缝切换 12 张真实截图！）
  const acc = group(book);
  acc.position.set(0, FLOOR_Y, ACC_Z0);
  O.acc = acc;
  O.panels = [];
  for (let i = 0; i < 4; i++) {
    const hinge = group(acc);
    const body = group(hinge);
    const frame = mk(geoPlane(L, PH, "leftBottom"), paperMat(tex(A.drawPanelFrame(i)), { alpha: true }));
    body.add(frame);

    const t1 = tex(A.drawAccordionShot(0, i, screenshots));
    const t2 = tex(A.drawAccordionShot(1, i, screenshots));
    const t3 = tex(A.drawAccordionShot(2, i, screenshots));

    // 初始滑入卡（用于第 1 阶段优雅落入相框）
    const slideCard = mk(geoPlane(PIC_W, PIC_H), paperMat(t1, { rough: 0.82 }), { cast: false });
    slideCard.position.set(PIC_X, PIC_Y, 0.006);
    body.add(slideCard);

    // 6 条百叶窗翻片：正面默认 Stage 1，背面 Stage 2；第二次翻面时正面趁背面朝前动态替换为 Stage 3
    const slats = [];
    const SW = PIC_W / 6;
    for (let k = 0; k < 6; k++) {
      const s = group(body);
      s.position.set(PIC_X - PIC_W / 2 + SW * (k + 0.5), PIC_Y, 0.009);
      const mkFace = (map, back) => {
        const g = new THREE.PlaneGeometry(SW, PIC_H);
        const uv = g.attributes.uv;
        for (let q = 0; q < uv.count; q++) uv.setX(q, (k + uv.getX(q)) / 6);
        if (back) g.rotateY(Math.PI);
        const mat = new THREE.MeshStandardMaterial({ map, roughness: 0.84, side: THREE.FrontSide });
        return { mesh: mk(g, mat, { cast: false }), mat };
      };
      const front = mkFace(t1, false);
      const back = mkFace(t2, true);
      s.add(front.mesh, back.mesh);
      slats.push({ group: s, frontMat: front.mat, backMat: back.mat });
    }

    // 阶段顶部弹出小纸签（阶段 2 工作流 / 阶段 3 AI 安全）
    const badge2 = mk(
      geoPlane(0.76, 0.21, "bottom"),
      paperMat(tex(A.drawPanelBadge(["发起申请", "多级审批", "链路明细", "流程编排"][i], A.C.amber)), { alpha: true })
    );
    badge2.position.set(PIC_X, PH - 0.01, 0.015);
    body.add(badge2);

    const badge3 = mk(
      geoPlane(0.76, 0.21, "bottom"),
      paperMat(tex(A.drawPanelBadge(["多Agent", "统计监测", "违规复核", "DFA热更"][i], A.C.crimson)), { alpha: true })
    );
    badge3.position.set(PIC_X, PH - 0.01, 0.016);
    body.add(badge3);

    O.panels.push({ hinge, body, slideCard, slats, t1, t2, t3, badge2, badge3 });
  }

  // 拉舌 4 前景：AI 内容安全四层精巧铭牌（矮比例不挡后排手风琴）
  O.shields = [0, 1, 2, 3].map((i) => {
    const p = standee(1.22, 0.52, tex(A.drawShieldStandee(i)));
    p.position.set(PANEL_CX[i], FLOOR_Y, 2.52 + (i % 2 ? -0.04 : 0.04));
    return p;
  });

  // 拉舌 5 左右两侧技术栈铭牌（紧凑立于书本两侧，全景完整入镜）
  O.stackLeft = standee(1.62, 1.05, tex(A.drawStackCard("left")), scene);
  O.stackLeft.position.set(-4.12, 0.01, 1.88);
  O.stackLeft.userData.yaw = 0.34;

  O.stackRight = standee(1.62, 1.05, tex(A.drawStackCard("right")), scene);
  O.stackRight.position.set(4.12, 0.01, 1.88);
  O.stackRight.userData.yaw = -0.34;

  // 底部 5 个抽拉拉舌 + 标签卡 + 确认对勾
  const checkTex = tex(A.drawCheck());
  O.tabs = A.K.map((col, i) => {
    const pivot = group(book);
    const slide = group(pivot);
    const strip = mk(
      new THREE.PlaneGeometry(0.34, TAB_LEN).rotateX(-HP).translate(0, 0, TAB_LEN / 2),
      paperMat(tex(A.drawTab(i)))
    );
    slide.add(strip);
    const tagPivot = group(slide);
    tagPivot.position.z = TAB_LEN - 0.02;
    const tag = mk(geoPlane(1.14, 0.44, "bottom"), paperMat(tex(A.drawTag(i)), { alpha: true }));
    tagPivot.add(tag);
    const check = mk(geoPlane(0.28, 0.28), paperMat(checkTex, { alpha: true }), { cast: false });
    check.position.set(0.47, 0.4, 0.014);
    tagPivot.add(check);
    return { pivot, slide, tagPivot, check };
  });

  renderer.compile(scene, camera);
}

// ---------------------------------------------------------------- 时间轨道
function buildTracks() {
  TR.cover = tr([
    [0, 0],
    [T.bookOpen, 0],
    [T.bookOpen + 0.72, 1.06, E.out],
    [T.bookOpen + 0.96, 1.0, E.inOut],
  ]);

  TR.scroll = tr([[T.scroll[0], 0], [T.scroll[1], 1, E.out]]);

  TR.resCards = [0, 1, 2].map((i) => {
    const up = T.resCards + i * T.resStep;
    const down = T.resDown + i * 0.05;
    return tr([[up, 0], [up + 0.34, 1, E.back], [down, 1], [down + 0.22, 0, E.in]]);
  });

  TR.accRise = tr([[T.accRise, 0], [T.accRise + 0.28, 1, E.back]]);
  TR.alpha = tr([[T.accOpen[0], ALPHA_SHUT], [T.accOpen[1], ALPHA_OPEN, E.inOut]]);

  TR.stage1Card = [0, 1, 2, 3].map((i) => {
    const t0 = T.stage1In + i * T.stage1Step;
    return tr([[t0, 0.95], [t0 + 0.24, 0, E.out]]);
  });

  // 6 条百叶窗经历两次翻面：0 → π（工作流）→ 2π（AI 内容安全）
  TR.slat = [0, 1, 2, 3].map((i) =>
    [0, 1, 2, 3, 4, 5].map((k) => {
      const a0 = T.slat1 + i * T.slat1Step + k * T.slatLag;
      const b0 = T.slat2 + i * T.slat2Step + k * T.slatLag;
      return tr([
        [a0, 0],
        [a0 + T.slatDur, Math.PI, E.inOut],
        [b0, Math.PI],
        [b0 + T.slatDur, Math.PI * 2, E.inOut],
      ]);
    })
  );

  TR.badge2 = [0, 1, 2, 3].map((i) => {
    const up = T.slat1 + i * T.slat1Step + 0.34;
    const down = T.slat2 + i * T.slat2Step - 0.05;
    return tr([[up, 0], [up + 0.24, 1, E.back], [down, 1], [down + 0.16, 0, E.in]]);
  });

  TR.badge3 = [0, 1, 2, 3].map((i) => {
    const up = T.slat2 + i * T.slat2Step + 0.34;
    return tr([[up, 0], [up + 0.24, 1, E.back]]);
  });

  TR.shields = [0, 1, 2, 3].map((i) => {
    const up = T.shields + i * T.shieldStep;
    return tr([[up, 0], [up + 0.3, 1, E.back]]);
  });

  TR.stackLeft = tr([[T.stackCards, 0], [T.stackCards + 0.36, 1, E.back]]);
  TR.stackRight = tr([[T.stackCards + 0.16, 0], [T.stackCards + 0.52, 1, E.back]]);

  TR.tabs = [0, 1, 2, 3, 4].map((i) => {
    const o = T.tabsOut + i * T.tabStep;
    return {
      slide: tr([
        [0, -1.08],
        [o, -1.08],
        [o + 0.3, 0, E.out],
        [T.pull[i], 0],
        [T.pull[i] + 0.24, PULL, E.back],
      ]),
      yaw: tr([[T.fan + i * 0.04, 0], [T.fan + i * 0.04 + 0.38, (i - 2) * FAN, E.back]]),
      tilt: tr([[0, -HP], [T.tagsUp + i * T.tagStep, -HP], [T.tagsUp + i * T.tagStep + 0.28, TAG_TILT, E.back]]),
      check: tr([[T.checks + i * T.checkStep, 0], [T.checks + i * T.checkStep + 0.22, 1, E.back]]),
    };
  });

  TR.spot = tr([[T.spot[0], 0], [T.spot[1], 0.56]]);
}

function rise(pivot, v, yaw = 0) {
  pivot.rotation.set(-HP * (1 - v), yaw, 0);
  pivot.visible = v > 0.004;
}

// ---------------------------------------------------------------- 更新世界姿态 + 纸条字幕
const _v = new THREE.Vector3();
const captionEl = document.getElementById("caption-paper");

function updateCaption(t) {
  let active = null;
  let idx = 0;
  for (let i = 0; i < CUES.length; i++) {
    const c = CUES[i];
    if (t >= c.start && t <= c.end) {
      active = c;
      idx = i;
      break;
    }
  }
  if (!active) {
    captionEl.style.opacity = "0";
    return;
  }
  captionEl.textContent = active.text;
  const enter = clamp((t - active.start) / 0.22, 0, 1);
  const exit = clamp((active.end - t) / 0.14, 0, 1);
  const vis = Math.min(enter, exit);
  // 一拍二定格阶跃感
  const stepped = Math.round(vis * 3) / 3;
  const rot = ((idx % 5) - 2) * 0.3;
  captionEl.style.opacity = String(stepped);
  captionEl.style.transform = `translateY(${(1 - stepped) * 14}px) scale(${0.97 + stepped * 0.03}) rotate(${rot}deg)`;
}

function update(t, fr) {
  const a = TR.cover(t);
  O.cover.position.set(0, PIV_Y, 0);
  O.cover.rotation.set(-a * HP, 0, 0);
  jit(O.cover, 901, fr, a > 0.02 && a < 0.98 ? 0.003 : 0.0006, 0.0015);
  O.block.visible = a < 0.45;
  const open = a > 0.55;

  // 背景卷轴垂落
  const h = TR.scroll(t);
  O.scroll.visible = h > 0.002;
  O.scroll.scale.y = Math.max(0.002, h);
  O.worldTex.repeat.set(1, Math.max(0.002, h));
  O.worldTex.offset.set(0, 1 - Math.max(0.002, h));
  O.roller.visible = h > 0.002 && h < 0.995;
  O.roller.position.set(0, BD * (1 - h) + 0.02, 0.085);
  O.roller.rotation.x = (BD * h) / 0.072;

  // 拉舌 1 前景 3 张资源立牌
  O.resCards.forEach((p, i) => {
    const v = TR.resCards[i](t) * (open ? 1 : 0);
    rise(p, v, p.userData.yaw);
    if (p.visible) jit(p, 904 + i, fr, 0.0018, 0.0025);
  });

  // 4 连手风琴屏风与两轮百叶窗翻面
  const accR = TR.accRise(t) * (open ? 1 : 0);
  O.acc.visible = t >= T.accRise && accR > 0.004;
  O.acc.rotation.x = -HP * (1 - accR);
  const ch = chain(TR.alpha(t));
  O.panels.forEach((p, i) => {
    p.hinge.position.set(ch.pts[i][0], 0, ch.pts[i][1]);
    p.hinge.rotation.set(0, ch.yaws[i], 0);
    jit(p.hinge, 910 + i, fr, 0.0015, 0.003);

    const t0 = T.stage1In + i * T.stage1Step;
    const sliding = t >= t0 && t < t0 + 0.26;
    p.slideCard.visible = sliding;
    p.slideCard.position.y = PIC_Y + TR.stage1Card[i](t);

    const showSlats = t >= t0 + 0.26;
    p.slats.forEach((s, k) => {
      s.group.visible = showSlats;
      const rot = TR.slat[i][k](t);
      s.group.rotation.y = rot;
      // 当百叶窗已翻至背面朝前（rot >= 0.75π）时，将背对镜头的正面无缝替换为 Stage 3（AI 内容安全）
      const targetFront = rot >= Math.PI * 0.75 ? p.t3 : p.t1;
      if (s.frontMat.map !== targetFront) {
        s.frontMat.map = targetFront;
        s.frontMat.needsUpdate = true;
      }
    });

    const b2 = TR.badge2[i](t);
    p.badge2.visible = b2 > 0.01;
    p.badge2.scale.setScalar(Math.max(0.001, b2));

    const b3 = TR.badge3[i](t);
    p.badge3.visible = b3 > 0.01;
    p.badge3.scale.setScalar(Math.max(0.001, b3));
  });

  // 拉舌 4：AI 四层防线盾牌立牌
  O.shields.forEach((p, i) => {
    const v = TR.shields[i](t) * (open ? 1 : 0);
    rise(p, v, (i - 1.5) * -0.06);
    if (p.visible) jit(p, 930 + i, fr, 0.0015, 0.002);
  });

  // 拉舌 5：左右技术栈铭牌
  rise(O.stackLeft, TR.stackLeft(t), O.stackLeft.userData.yaw);
  if (O.stackLeft.visible) jit(O.stackLeft, 940, fr, 0.0015);
  rise(O.stackRight, TR.stackRight(t), O.stackRight.userData.yaw);
  if (O.stackRight.visible) jit(O.stackRight, 941, fr, 0.0015);

  // 底部 5 个抽拉拉舌与确认勾
  O.tabs.forEach((tb, i) => {
    const trk = TR.tabs[i];
    const s = trk.slide(t);
    tb.pivot.visible = s > -1.04;
    tb.pivot.position.set(TAB_X[i], 0.056, TAB_Z);
    tb.pivot.rotation.set(0, trk.yaw(t), 0);
    tb.slide.position.set(0, 0, s);
    tb.tagPivot.rotation.set(trk.tilt(t), 0, 0);
    const ck = trk.check(t);
    tb.check.visible = ck > 0.01;
    tb.check.scale.setScalar(Math.max(0.001, ck));
    jit(tb.slide, 950 + i, fr, 0.0012, 0.002);
  });

  // 相机机位平滑推拉
  let k = 1;
  while (k < SHOTS.length - 1 && t >= SHOTS[k].t) k++;
  const s0 = SHOTS[k - 1], s1 = SHOTS[k];
  const u = E.sine(clamp((t - s0.t) / Math.max(1e-6, s1.t - s0.t), 0, 1));
  const tgt = s0.tgt.map((v, i) => lerp(v, s1.tgt[i], u));
  const dist = lerp(s0.dist, s1.dist, u);
  const el = lerp(s0.elev, s1.elev, u) * DEG;
  const az = lerp(s0.azim, s1.azim, u) * DEG;
  camera.position.set(
    tgt[0] + dist * Math.cos(el) * Math.sin(az),
    tgt[1] + dist * Math.sin(el),
    tgt[2] + dist * Math.cos(el) * Math.cos(az)
  );
  camera.position.x += srnd(970, fr) * 0.005 * VARS.jitter;
  camera.position.y += srnd(971, fr) * 0.003 * VARS.jitter;
  camera.lookAt(tgt[0], tgt[1], tgt[2]);
  camera.updateMatrixWorld();

  // 后处理参数
  const U = post.uniforms;
  U.focusDist.value = dist;
  U.focusRange.value = 7.2;
  U.maxBlur.value = 2.0;
  U.seed.value = fr % 113;
  U.boil.value = 0.36 * VARS.boil;
  U.grain.value = 0.025 * VARS.matter;
  U.flicker.value = 1 + srnd(972, fr) * 0.012 * VARS.flicker;
  O.key.intensity = O.keyBase * (1 + srnd(973, fr) * 0.018 * VARS.flicker);
  const spot = TR.spot(t);
  if (spot > 0) {
    _v.set(0, 1.0, 1.5).project(camera);
    U.spot.value.set((_v.x + 1) / 2, (_v.y + 1) / 2, spot);
  } else {
    U.spot.value.set(0.5, 0.5, 0);
  }
}

// ---------------------------------------------------------------- 对外确定性逐帧渲染接口
let ready = false;
let lastFrame = -1;

window.renderAt = function renderAt(time, force = false) {
  if (!ready) return -1;
  const { frame, t } = frameAt(Math.max(0, time));
  updateCaption(t);
  if (force || frame !== lastFrame) {
    lastFrame = frame;
    update(t, frame);
    post.render(scene, camera);
  }
  return frame;
};

window.aiZhiKuReady = build().then(() => {
  buildTracks();
  ready = true;
  window.renderAt(0, true);
  return true;
});
