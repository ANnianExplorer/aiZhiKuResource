<template>
  <!-- standalone 全屏页面，与登录页完全一致的视觉结构 -->
  <div class="register-scene">

    <!-- ══ 背景层（与登录页相同的模拟主页效果） ══════════════════════════ -->
    <div class="bg-layer" aria-hidden="true">
      <div class="bg-orb bg-orb-1"></div>
      <div class="bg-orb bg-orb-2"></div>
      <div class="bg-orb bg-orb-3"></div>
      <div class="bg-orb bg-orb-4"></div>

      <div class="bg-topbar">
        <div class="bg-logo-stub"></div>
        <div class="bg-nav-stubs">
          <div v-for="n in 4" :key="n" class="bg-nav-item"></div>
        </div>
      </div>

      <div class="bg-masonry">
        <div
          v-for="(card, idx) in bgCards"
          :key="idx"
          class="bg-card"
          :style="card"
        ></div>
      </div>
    </div>

    <!-- ══ 右上角：返回主页按钮 ════════════════════════════════════ -->
    <RouterLink to="/" class="back-home-btn">
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <path d="M3 12l2-2m0 0l7-7 7 7M5 10v10a1 1 0 001 1h3m10-11l2 2m-2-2v10a1 1 0 01-1 1h-3m-4 0a1 1 0 01-1-1v-4a1 1 0 011-1h2a1 1 0 011 1v4a1 1 0 01-1 1h-2z"/>
      </svg>
      <span>返回首页</span>
    </RouterLink>

    <!-- ══ 主磨砂玻璃卡片 ════════════════════════════════════════════════ -->
    <div class="reg-card" :class="{ entered: cardEntered }">

      <!-- ─── 左侧：品牌 + 动画小人 ─────────────────────────── -->
      <div class="card-left">
        <div class="brand-section">
          <div class="brand-icon">
            <!-- 系统 logo：使用 public/logo.png -->
            <img src="/logo.png" alt="AI 知识库" class="logo-img" />
          </div>
          <div class="brand-text">
            <h1 class="brand-name">AI 知识库</h1>
            <p class="brand-tagline">加入我们，开始您的创作之旅</p>
          </div>
        </div>

        <!-- 三个小人（注册页有密码框，同样触发遮眼效果） -->
        <div class="characters-area">
          <LoginCharacters
            :password-focused="passwordFocused"
            :is-typing="isTypingAccount"
            :show-password="showPasswordVisible"
            :password-length="formState.userPassword.length"
          />
        </div>

        <div class="left-tags">
          <span class="tag tag-green">免费注册</span>
          <span class="tag tag-purple">海量资源</span>
          <span class="tag tag-blue">安全存储</span>
        </div>
      </div>

      <!-- ─── 中间分隔线 ──────────────────────────────────────── -->
      <div class="card-divider"></div>

      <!-- ─── 右侧：注册表单 ─────────────────────────────────── -->
      <div class="card-right">
        <div class="form-header">
          <h2 class="form-title">创建账号</h2>
          <p class="form-subtitle">填写以下信息完成注册</p>
        </div>

        <div class="form-body">
          <a-form :model="formState" @finish="handleSubmit" autocomplete="off">

            <a-form-item name="userAccount" :rules="[{ required: true, message: '请输入账号' }]">
              <a-input
                v-model:value="formState.userAccount"
                placeholder="账号（4-20位字母或数字）"
                size="large"
                @input="handleAccountInput"
              >
                <template #prefix>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                    <circle cx="12" cy="8" r="4"/><path d="M4 20c0-4 3.6-7 8-7s8 3 8 7"/>
                  </svg>
                </template>
              </a-input>
            </a-form-item>

            <a-form-item
              name="userPassword"
              :rules="[
                { required: true, message: '请输入密码' },
                { min: 6, message: '密码不能小于 6 位' },
              ]"
            >
              <a-input-password
                v-model:value="formState.userPassword"
                v-model:visible="showPasswordVisible"
                placeholder="密码（至少 6 位）"
                size="large"
                @focus="passwordFocused = true"
                @blur="passwordFocused = false"
              >
                <template #prefix>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                    <rect x="3" y="11" width="18" height="11" rx="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/>
                  </svg>
                </template>
              </a-input-password>
            </a-form-item>

            <a-form-item
              name="checkPassword"
              :rules="[
                { required: true, message: '请再次输入密码' },
                { min: 6, message: '密码不能小于 6 位' },
              ]"
            >
              <a-input-password
                v-model:value="formState.checkPassword"
                placeholder="确认密码"
                size="large"
                @focus="passwordFocused = true"
                @blur="passwordFocused = false"
              >
                <template #prefix>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                    <path d="M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z"/>
                  </svg>
                </template>
              </a-input-password>
            </a-form-item>

            <!-- 图形验证码 -->
            <a-form-item name="captchaCode" :rules="[{ required: true, message: '请输入图形验证码' }]">
              <div class="captcha-row">
                <a-input
                  v-model:value="formState.captchaCode"
                  placeholder="图形验证码"
                  size="large"
                  style="flex: 1"
                />
                <!-- 点击刷新验证码（注册失败后也会自动刷新） -->
                <img
                  :src="captchaBase64"
                  alt="验证码"
                  class="captcha-img"
                  title="点击刷新"
                  @click="fetchCaptcha"
                />
              </div>
            </a-form-item>

            <a-form-item>
              <a-button
                type="primary"
                html-type="submit"
                size="large"
                block
                :loading="loading"
                class="submit-btn"
              >
                注册
              </a-button>
            </a-form-item>
          </a-form>
        </div>

        <div class="form-footer">
          已有账号？<RouterLink to="/user/login" class="form-link">立即登录</RouterLink>
        </div>
      </div>

    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { userRegister } from '@/api/userController'
import myAxios from '@/request'
import LoginCharacters from '@/components/login/LoginCharacters.vue'

const router = useRouter()

// ── 背景模拟卡片 ──────────────────────────────────────────────────────────
const BG_PALETTES = [
  ['rgba(127,155,138,0.55)', 'rgba(175,210,190,0.55)'],
  ['rgba(138,168,200,0.55)', 'rgba(180,210,240,0.55)'],
  ['rgba(181,166,203,0.55)', 'rgba(215,200,235,0.55)'],
  ['rgba(200,183,154,0.55)', 'rgba(230,215,188,0.55)'],
  ['rgba(160,185,175,0.5)',  'rgba(195,220,210,0.5)'],
]
const BG_HEIGHTS = [100, 140, 110, 90, 130, 120, 160, 85, 115, 145]
const bgCards = Array.from({ length: 20 }, (_, i) => ({
  background: `linear-gradient(145deg, ${BG_PALETTES[i % BG_PALETTES.length][0]}, ${BG_PALETTES[i % BG_PALETTES.length][1]})`,
  height: `${BG_HEIGHTS[i % BG_HEIGHTS.length]}px`,
}))

// ── 页面状态 ──────────────────────────────────────────────────────────────
const loading = ref(false)
/** 密码框聚焦状态（控制小人遮眼动画） */
const passwordFocused = ref(false)
/** 账号框输入中（角色互相对视） */
const isTypingAccount = ref(false)
let typingTimer = 0
/** 密码是否以明文显示（眼睛图标切换） */
const showPasswordVisible = ref(false)
/** 卡片入场动画 */
const cardEntered = ref(false)

/** 账号输入触发短暂 typing 状态，驱动角色互视动画 */
function handleAccountInput() {
  isTypingAccount.value = true
  clearTimeout(typingTimer)
  typingTimer = window.setTimeout(() => {
    isTypingAccount.value = false
  }, 800)
}

onMounted(() => {
  requestAnimationFrame(() => { cardEntered.value = true })
  fetchCaptcha()
})

// ── 图形验证码 ────────────────────────────────────────────────────────────
const captchaBase64 = ref('')
const captchaKey = ref('')

/**
 * 获取/刷新图形验证码
 * 接口：GET /user/captcha → { base64Image, captchaKey }
 * 注册失败后需主动调用此函数刷新（验证码一次性）
 */
const fetchCaptcha = async () => {
  try {
    const res = await myAxios.get('/user/captcha')
    if (res.data.code === 0) {
      const raw = res.data.data.base64Image as string
      captchaBase64.value = raw.startsWith('data:') ? raw : `data:image/png;base64,${raw}`
      captchaKey.value = res.data.data.captchaKey
    }
  } catch {
    // 静默失败
  }
}

// ── 表单数据 ──────────────────────────────────────────────────────────────
const formState = reactive({
  userAccount: '',
  userPassword: '',
  checkPassword: '',
  captchaCode: '',
})

// ── 提交注册 ──────────────────────────────────────────────────────────────
const handleSubmit = async (values: any) => {
  // 前端二次校验两次密码一致（后端也会校验，此处做快速反馈）
  if (formState.userPassword !== formState.checkPassword) {
    message.error('两次输入的密码不一致')
    return
  }

  loading.value = true
  try {
    const res = await userRegister({
      ...values,
      captchaKey: captchaKey.value,
    })
    if (res.data.code === 0 && res.data.data) {
      message.success('注册成功，请登录')
      router.push({ path: '/user/login', replace: true })
    } else {
      message.error('注册失败：' + res.data.message)
      // 验证码一次性，失败后必须刷新
      fetchCaptcha()
      formState.captchaCode = ''
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
/* ══════════════════════════════════════════════════════
   全屏注册场景（与登录页相同的布局基础）
═══════════════════════════════════════════════════════ */
.register-scene {
  position: fixed;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background:
    radial-gradient(circle at 8% 8%, rgba(127, 155, 138, 0.22), transparent 32%),
    radial-gradient(circle at 90% 10%, rgba(138, 168, 200, 0.22), transparent 30%),
    radial-gradient(circle at 50% 90%, rgba(181, 166, 203, 0.15), transparent 35%),
    linear-gradient(135deg, #f6f7f3, #eef2ec);
  overflow: hidden;
}

/* ══════════════════════════════════════════════════════
   右上角返回主页按钮
═══════════════════════════════════════════════════════ */
.back-home-btn {
  position: fixed;
  top: 20px;
  right: 24px;
  z-index: 100;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.75);
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
  border: 1px solid rgba(255, 255, 255, 0.8);
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
  color: var(--az-text-secondary);
  font-size: 13px;
  font-weight: 500;
  text-decoration: none;
  transition: all 0.25s ease;
  cursor: pointer;
}
.back-home-btn:hover {
  background: rgba(255, 255, 255, 0.95);
  color: var(--az-accent-strong);
  transform: translateY(-1px);
  box-shadow: 0 6px 20px rgba(0, 0, 0, 0.12);
}
.back-home-btn svg {
  flex-shrink: 0;
}

/* ══ 背景层 ══════════════════════════════════════════ */
.bg-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
  filter: blur(2px);
  transform: scale(1.02);
}

.bg-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(60px);
  animation: orbFloat 8s ease-in-out infinite alternate;
}
.bg-orb-1 { width: 380px; height: 380px; top: -100px; left: -80px; background: rgba(127, 155, 138, 0.22); animation-delay: 0s; }
.bg-orb-2 { width: 420px; height: 420px; right: -100px; bottom: 5%; background: rgba(181, 166, 203, 0.2); animation-delay: 2s; }
.bg-orb-3 { width: 300px; height: 300px; bottom: 20%; left: 10%; background: rgba(138, 168, 200, 0.18); animation-delay: 4s; }
.bg-orb-4 { width: 260px; height: 260px; top: 15%; right: 20%; background: rgba(200, 183, 154, 0.15); animation-delay: 1.5s; }

@keyframes orbFloat {
  from { transform: translate(0, 0) scale(1); }
  to   { transform: translate(30px, 20px) scale(1.05); }
}

.bg-topbar {
  position: absolute;
  top: 14px; left: 16px; right: 16px;
  height: 56px;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.7);
  display: flex;
  align-items: center;
  padding: 0 20px;
  gap: 20px;
}
.bg-logo-stub { width: 100px; height: 22px; border-radius: 6px; background: rgba(127, 155, 138, 0.35); }
.bg-nav-stubs { display: flex; gap: 12px; margin-left: auto; }
.bg-nav-item  { width: 52px; height: 14px; border-radius: 6px; background: rgba(180, 180, 180, 0.35); }

.bg-masonry {
  position: absolute;
  top: 88px; left: 16px; right: 16px; bottom: 0;
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
  padding: 10px;
  overflow: hidden;
}
.bg-card { border-radius: 12px; }

/* ══ 主玻璃卡片 ══════════════════════════════════════ */
.reg-card {
  position: relative;
  z-index: 10;
  display: flex;
  width: min(1100px, calc(100vw - 48px));
  min-height: 620px;
  border-radius: 36px;
  overflow: hidden;

  /* 玻璃效果 - 更强的透明感 */
  background: rgba(252, 251, 248, 0.72);
  backdrop-filter: blur(56px) saturate(1.6);
  -webkit-backdrop-filter: blur(56px) saturate(1.6);
  border: 1px solid rgba(255, 255, 255, 0.9);
  box-shadow:
    0 40px 100px rgba(20, 30, 25, 0.22),
    0 16px 40px rgba(40, 60, 50, 0.14),
    0 4px 12px rgba(0, 0, 0, 0.06),
    inset 0 1px 0 rgba(255, 255, 255, 0.95),
    inset 0 -1px 0 rgba(255, 255, 255, 0.4);

  opacity: 0;
  transform: translateY(28px) scale(0.97);
  transition:
    opacity 0.7s cubic-bezier(0.2, 0.8, 0.2, 1),
    transform 0.7s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.reg-card.entered {
  opacity: 1;
  transform: translateY(0) scale(1);
  /* 悬浮动画：入场后持续轻微浮动 */
  animation: regCardFloat 6s ease-in-out infinite;
  animation-delay: 1s;
}

/* 悬浮动画 */
@keyframes regCardFloat {
  0%, 100% {
    transform: translateY(0px);
    box-shadow:
      0 40px 100px rgba(20, 30, 25, 0.22),
      0 16px 40px rgba(40, 60, 50, 0.14),
      0 4px 12px rgba(0, 0, 0, 0.06),
      inset 0 1px 0 rgba(255, 255, 255, 0.95),
      inset 0 -1px 0 rgba(255, 255, 255, 0.4);
  }
  50% {
    transform: translateY(-12px);
    box-shadow:
      0 52px 120px rgba(20, 30, 25, 0.26),
      0 24px 56px rgba(40, 60, 50, 0.18),
      0 8px 20px rgba(0, 0, 0, 0.08),
      inset 0 1px 0 rgba(255, 255, 255, 0.95),
      inset 0 -1px 0 rgba(255, 255, 255, 0.4);
  }
}

/* ── 左侧面板 ─────────────────────────────────────── */
.card-left {
  flex: 0 0 42%;
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 36px 24px 28px;
  background: linear-gradient(
    160deg,
    rgba(127, 155, 138, 0.14) 0%,
    rgba(181, 166, 203, 0.12) 60%,
    rgba(138, 168, 200, 0.1) 100%
  );
  position: relative;
  overflow: hidden;
}
.card-left::before {
  content: '';
  position: absolute;
  top: -60px; left: -60px;
  width: 200px; height: 200px;
  border-radius: 50%;
  background: rgba(127, 155, 138, 0.15);
  filter: blur(40px);
  pointer-events: none;
}

.brand-section {
  display: flex;
  align-items: center;
  gap: 14px;
  align-self: flex-start;
}
.brand-icon { width: 112px; height: 112px; flex-shrink: 0; border-radius: 12px; overflow: hidden; }
.brand-icon svg { width: 100%; height: 100%; }
.logo-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  border-radius: 12px;
}
.brand-text { display: flex; flex-direction: column; gap: 3px; }
.brand-name  { margin: 0; font-size: 20px; font-weight: 800; color: var(--az-text-primary); letter-spacing: -0.02em; }
.brand-tagline { margin: 0; font-size: 12px; color: var(--az-text-tertiary); }

.characters-area {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
}

.left-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}
.tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 5px 12px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 500;
  border: 1px solid;
}
.tag-green  { background: rgba(127,155,138,0.12); border-color: rgba(127,155,138,0.3); color: #5f7f6d; }
.tag-purple { background: rgba(181,166,203,0.12); border-color: rgba(181,166,203,0.3); color: #8b78a8; }
.tag-blue   { background: rgba(138,168,200,0.12); border-color: rgba(138,168,200,0.3); color: #5f86a8; }

/* ── 分隔线 ─────────────────────────────────────────── */
.card-divider {
  width: 1px;
  background: linear-gradient(to bottom, transparent, rgba(200,200,200,0.4) 20%, rgba(200,200,200,0.4) 80%, transparent);
  flex-shrink: 0;
}

/* ── 右侧面板 ─────────────────────────────────────── */
.card-right {
  flex: 1;
  display: flex;
  flex-direction: column;
  padding: 48px 48px 36px;
  min-width: 0;
}

.form-header { margin-bottom: 28px; }
.form-title    { margin: 0 0 8px; font-size: 30px; font-weight: 800; color: var(--az-text-primary); letter-spacing: -0.03em; }
.form-subtitle { margin: 0; font-size: 15px; color: var(--az-text-tertiary); }

.form-body { flex: 1; }

.captcha-row {
  display: flex;
  gap: 12px;
  align-items: center;
}
.captcha-img {
  height: 44px;
  border-radius: 10px;
  border: 1px solid #e8e8e8;
  cursor: pointer;
  flex-shrink: 0;
  transition: opacity 0.2s ease;
}
.captcha-img:hover { opacity: 0.75; }

/* 注册按钮容器 - 增加与表单的间距 */
:deep(.ant-form-item:last-of-type) {
  margin-top: 24px;
  margin-bottom: 0;
  text-align: center;
}

.submit-btn {
  border-radius: 14px !important;
  font-weight: 600;
  font-size: 15px;
  letter-spacing: 0.02em;
  height: 44px;
  width: 180px;
  background: var(--az-accent-strong) !important;
  border-color: var(--az-accent-strong) !important;
  box-shadow: 0 6px 18px rgba(95, 127, 109, 0.3);
  transition: box-shadow 0.2s ease, transform 0.15s ease;
}
.submit-btn:not(:disabled):hover {
  transform: translateY(-1px);
  box-shadow: 0 10px 24px rgba(95, 127, 109, 0.38);
}

/* ── 底部链接 ─────────────────────────────────────── */
.form-footer {
  margin-top: 20px;
  text-align: center;
  font-size: 13px;
  color: var(--az-text-tertiary);
}
.form-link {
  color: var(--az-accent-strong);
  font-weight: 600;
  transition: color 0.2s ease;
}
.form-link:hover { color: var(--az-accent); }
.form-sep { margin: 0 6px; color: var(--az-text-tertiary); }

/* ══ Ant Design 输入框覆盖样式 ══════════════════════ */
:deep(.ant-input-affix-wrapper),
:deep(.ant-input) {
  border-radius: 14px !important;
  border-color: rgba(0, 0, 0, 0.1) !important;
  background: rgba(255, 255, 255, 0.85) !important;
  transition: border-color 0.2s ease, box-shadow 0.2s ease;
  padding: 8px 14px;
  font-size: 15px;
}

:deep(.ant-input-affix-wrapper .ant-input) {
  padding: 0;
  font-size: inherit;
}
:deep(.ant-input-affix-wrapper:hover),
:deep(.ant-input:hover) {
  border-color: var(--az-accent) !important;
}
:deep(.ant-input-affix-wrapper-focused),
:deep(.ant-input:focus) {
  border-color: var(--az-accent-strong) !important;
  box-shadow: 0 0 0 2px rgba(127, 155, 138, 0.18) !important;
}
:deep(.ant-form-item) { margin-bottom: 14px; }

/* ══ 响应式 ══════════════════════════════════════════ */
@media (max-width: 720px) {
  .reg-card {
    flex-direction: column;
    min-height: auto;
    width: calc(100vw - 24px);
    border-radius: 24px;
  }
  .card-left { flex: 0 0 auto; padding: 28px 24px 20px; }
  .characters-area { display: none; }
  .left-tags { display: none; }
  .card-divider { width: auto; height: 1px; }
  .card-right { padding: 28px 24px 24px; }
}
</style>
