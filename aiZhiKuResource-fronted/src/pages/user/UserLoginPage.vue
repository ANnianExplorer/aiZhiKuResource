<template>
  <!-- standalone 全屏页面，覆盖在系统背景之上 -->
  <div class="login-scene">

    <!-- ══ 背景层：模拟系统主页（模糊处理营造纵深感） ══════════════════ -->
    <div class="bg-layer" aria-hidden="true">
      <!-- 浮动光球（与 BasicLayout 设计语言一致） -->
      <div class="bg-orb bg-orb-1"></div>
      <div class="bg-orb bg-orb-2"></div>
      <div class="bg-orb bg-orb-3"></div>
      <div class="bg-orb bg-orb-4"></div>

      <!-- 模拟导航栏 -->
      <div class="bg-topbar">
        <div class="bg-logo-stub"></div>
        <div class="bg-nav-stubs">
          <div v-for="n in 4" :key="n" class="bg-nav-item"></div>
        </div>
      </div>

      <!-- 模拟图片瀑布流（代表系统主页的图片列表） -->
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

    <!-- ══ 主浮层：磨砂玻璃登录卡片 ════════════════════════════════════ -->
    <div class="login-card" :class="{ entered: cardEntered }">

      <!-- ─── 左侧：品牌 + 动画小人 ─────────────────────────── -->
      <div class="card-left">
        <!-- 品牌区 -->
        <div class="brand-section">
          <div class="brand-icon">
            <!-- 系统 logo：使用 public/logo.png -->
            <img src="/logo.png" alt="AI 知识库" class="logo-img" />
          </div>
          <div class="brand-text">
            <h1 class="brand-name">AI 知识库</h1>
            <p class="brand-tagline">智能资源管理与分享平台</p>
          </div>
        </div>

        <!-- 三个可爱小人（眼睛跟随鼠标） -->
        <div class="characters-area">
          <LoginCharacters
            :password-focused="passwordFocused"
            :is-typing="isTypingAccount"
            :show-password="showPasswordVisible"
            :password-length="passwordForm.userPassword.length"
          />
        </div>

        <!-- 左侧装饰标签（代表系统功能） -->
        <div class="left-tags">
          <span class="tag tag-green">图片资源</span>
          <span class="tag tag-purple">AI 助手</span>
          <span class="tag tag-blue">云端存储</span>
        </div>
      </div>

      <!-- ─── 中间分隔线 ──────────────────────────────────────── -->
      <div class="card-divider"></div>

      <!-- ─── 右侧：登录表单 ─────────────────────────────────── -->
      <div class="card-right">
        <!-- 表单头部 -->
        <div class="form-header">
          <h2 class="form-title">欢迎回来</h2>
          <p class="form-subtitle">
            <span v-if="activeMode === 'password'">账号密码登录</span>
            <span v-else-if="activeMode === 'phone'">手机号快捷登录</span>
            <span v-else-if="activeMode === 'email'">邮箱快捷登录</span>
            <span v-else>微信扫码登录</span>
          </p>
        </div>

        <!-- ── 密码登录表单 ──────────────────────────────── -->
        <div v-show="activeMode === 'password'" class="form-body">
          <a-form :model="passwordForm" @finish="handlePasswordLogin" autocomplete="off">

            <a-form-item name="userAccount" :rules="[{ required: true, message: '请输入账号' }]">
              <a-input
                v-model:value="passwordForm.userAccount"
                placeholder="账号"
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
                v-model:value="passwordForm.userPassword"
                v-model:visible="showPasswordVisible"
                placeholder="密码"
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

            <!-- 图形验证码 -->
            <a-form-item name="captchaCode" :rules="[{ required: true, message: '请输入图形验证码' }]">
              <div class="captcha-row">
                <a-input
                  v-model:value="passwordForm.captchaCode"
                  placeholder="图形验证码"
                  size="large"
                  style="flex: 1"
                />
                <!-- 点击图片可刷新验证码（一次性）  -->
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
                登录
              </a-button>
            </a-form-item>
          </a-form>
        </div>

        <!-- ── 手机号登录表单 ────────────────────────────── -->
        <div v-show="activeMode === 'phone'" class="form-body">
          <a-form ref="phoneFormRef" :model="phoneForm" @finish="handlePhoneLogin" autocomplete="off">

            <a-form-item
              name="phone"
              :rules="[
                { required: true, message: '请输入手机号' },
                { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确' },
              ]"
            >
              <a-input v-model:value="phoneForm.phone" placeholder="手机号" size="large">
                <template #prefix>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                    <rect x="5" y="2" width="14" height="20" rx="3"/><circle cx="12" cy="18" r="1" fill="currentColor"/>
                  </svg>
                </template>
              </a-input>
            </a-form-item>

            <a-form-item name="verifyCode" :rules="[{ required: true, message: '请输入验证码' }]">
              <div class="code-row">
                <a-input
                  v-model:value="phoneForm.verifyCode"
                  placeholder="短信验证码"
                  size="large"
                  style="flex: 1"
                />
                <!-- 发送后倒计时 60s -->
                <a-button
                  size="large"
                  :disabled="phoneCountdown > 0"
                  class="send-code-btn"
                  @click="sendVerifyCode(CREDENTIAL_TYPE_ENUM.PHONE)"
                >
                  {{ phoneCountdown > 0 ? `${phoneCountdown}s` : '获取验证码' }}
                </a-button>
              </div>
            </a-form-item>

            <a-form-item>
              <a-button type="primary" html-type="submit" size="large" block :loading="loading" class="submit-btn">
                登录
              </a-button>
            </a-form-item>
          </a-form>
        </div>

        <!-- ── 邮箱登录表单 ────────────────────────────── -->
        <div v-show="activeMode === 'email'" class="form-body">
          <a-form ref="emailFormRef" :model="emailForm" @finish="handleEmailLogin" autocomplete="off">

            <a-form-item
              name="email"
              :rules="[
                { required: true, message: '请输入邮箱' },
                { type: 'email' as const, message: '邮箱格式不正确' },
              ]"
            >
              <a-auto-complete
                v-model:value="emailForm.email"
                :options="emailOptions"
                placeholder="邮箱地址"
                size="large"
                @search="onEmailSearch"
                @select="onEmailSelect"
              >
                <template #prefix>
                  <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                    <rect x="2" y="4" width="20" height="16" rx="2"/><polyline points="2,4 12,13 22,4"/>
                  </svg>
                </template>
              </a-auto-complete>
            </a-form-item>

            <a-form-item name="verifyCode" :rules="[{ required: true, message: '请输入验证码' }]">
              <div class="code-row">
                <a-input
                  v-model:value="emailForm.verifyCode"
                  placeholder="邮箱验证码"
                  size="large"
                  style="flex: 1"
                />
                <a-button
                  size="large"
                  :disabled="emailCountdown > 0"
                  class="send-code-btn"
                  @click="sendVerifyCode(CREDENTIAL_TYPE_ENUM.EMAIL)"
                >
                  {{ emailCountdown > 0 ? `${emailCountdown}s` : '获取验证码' }}
                </a-button>
              </div>
            </a-form-item>

            <a-form-item>
              <a-button type="primary" html-type="submit" size="large" block :loading="loading" class="submit-btn">
                登录
              </a-button>
            </a-form-item>
          </a-form>
        </div>

        <!-- ── 微信扫码（切到此模式才挂载，避免提前发请求） ── -->
        <div v-if="activeMode === 'wechat'" class="form-body wechat-body">
          <WechatLoginPanel />
        </div>

        <!-- ── 其他登录方式小图标 ────────────────────────── -->
        <div class="alt-methods">
          <div class="alt-divider">
            <span class="alt-text">其他登录方式</span>
          </div>
          <div class="alt-icons">
            <!-- 手机号 -->
            <button
              class="alt-btn"
              :class="{ active: activeMode === 'phone' }"
              title="手机号登录"
              @click="setMode('phone')"
            >
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                <rect x="5" y="2" width="14" height="20" rx="3"/>
                <circle cx="12" cy="18" r="1" fill="currentColor" stroke="none"/>
              </svg>
            </button>
            <!-- 邮箱 -->
            <button
              class="alt-btn"
              :class="{ active: activeMode === 'email' }"
              title="邮箱登录"
              @click="setMode('email')"
            >
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                <rect x="2" y="4" width="20" height="16" rx="2"/>
                <polyline points="2,4 12,13 22,4"/>
              </svg>
            </button>
            <!-- 微信 -->
            <button
              class="alt-btn"
              :class="{ active: activeMode === 'wechat' }"
              title="微信扫码登录"
              @click="setMode('wechat')"
            >
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"/>
                <path d="M15.5 7.5c3.2 0 5.5 2.1 5.5 4.8 0 1.4-.6 2.6-1.6 3.5l1.6 3-3.3-1.2a6 6 0 0 1-2.2.4c-3.2 0-5.5-2.1-5.5-4.8"/>
              </svg>
            </button>
            <!-- 返回密码登录（非密码模式时显示） -->
            <button
              v-if="activeMode !== 'password'"
              class="alt-btn"
              title="账号密码登录"
              @click="setMode('password')"
            >
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                <circle cx="8" cy="15" r="4"/>
                <path d="M13 10l8.5-8.5M21 4l-3 3M18 4l3 3"/>
              </svg>
            </button>
          </div>
        </div>

        <!-- ── 注册入口 ─────────────────────────────────── -->
        <div class="form-footer">
          没有账号？<RouterLink to="/user/register" class="form-link">立即注册</RouterLink>
        </div>
      </div>

    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message, Modal } from 'ant-design-vue'
import type { FormInstance } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import myAxios from '@/request'
import WechatLoginPanel from '@/components/login/WechatLoginPanel.vue'
import LoginCharacters from '@/components/login/LoginCharacters.vue'
import { CREDENTIAL_TYPE_ENUM, CREDENTIAL_TYPE_MAP, type CredentialType } from '@/constants/credential'
import { useCountdown } from '@/utils/useCountdown'

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()

// ── 背景模拟卡片数据 ──────────────────────────────────────────────────────
/** 生成背景中模拟图片瀑布流的卡片样式（共 20 张） */
const BG_PALETTES = [
  ['rgba(127,155,138,0.55)', 'rgba(175,210,190,0.55)'],
  ['rgba(138,168,200,0.55)', 'rgba(180,210,240,0.55)'],
  ['rgba(181,166,203,0.55)', 'rgba(215,200,235,0.55)'],
  ['rgba(200,183,154,0.55)', 'rgba(230,215,188,0.55)'],
  ['rgba(160,185,175,0.5)',  'rgba(195,220,210,0.5)'],
]
const BG_HEIGHTS = [100, 140, 110, 90, 130, 120, 160, 85, 115, 145]
const bgCards = Array.from({ length: 20 }, (_, i) => {
  const [c1, c2] = BG_PALETTES[i % BG_PALETTES.length]
  return {
    background: `linear-gradient(145deg, ${c1}, ${c2})`,
    height: `${BG_HEIGHTS[i % BG_HEIGHTS.length]}px`,
  }
})

// ── 页面状态 ──────────────────────────────────────────────────────────────
const loading = ref(false)
/** 当前激活的登录模式 */
const activeMode = ref<'password' | 'phone' | 'email' | 'wechat'>('password')
/** 密码框聚焦状态（控制小人遮眼动作） */
const passwordFocused = ref(false)
/** 账号框输入中（角色互相对视） */
const isTypingAccount = ref(false)
let typingTimer = 0
/** 密码是否以明文显示（眼睛图标切换） */
const showPasswordVisible = ref(false)
/** 卡片入场动画状态 */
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
  // 延迟触发入场动画，让 CSS transition 生效
  requestAnimationFrame(() => {
    cardEntered.value = true
  })
  // 预取验证码（密码登录默认激活）
  fetchCaptcha()
})

/** 切换登录模式，切到密码模式时重新拉验证码 */
function setMode(mode: typeof activeMode.value) {
  activeMode.value = mode
  if (mode === 'password') fetchCaptcha()
}

// ── 图形验证码 ────────────────────────────────────────────────────────────
const captchaBase64 = ref('')  // img 的 src（完整 data URL）
const captchaKey = ref('')     // 服务端 key，用于后端比对

/**
 * 获取/刷新图形验证码
 * 接口：GET /user/captcha → { base64Image, captchaKey }
 * 登录失败后需主动调用此函数刷新（验证码一次性）
 */
const fetchCaptcha = async () => {
  try {
    const res = await myAxios.get('/user/captcha')
    if (res.data.code === 0) {
      const raw = res.data.data.base64Image as string
      // 补充 data URL 前缀（后端可能只返回纯 base64 字符串）
      captchaBase64.value = raw.startsWith('data:') ? raw : `data:image/png;base64,${raw}`
      captchaKey.value = res.data.data.captchaKey
    }
  } catch {
    // 静默失败，不影响页面使用
  }
}

// ── 表单数据 ──────────────────────────────────────────────────────────────
const passwordForm = ref({ userAccount: '', userPassword: '', captchaCode: '' })
const phoneForm = ref({ phone: '', verifyCode: '' })
const emailForm = ref({ email: '', verifyCode: '' })
const phoneFormRef = ref<FormInstance>()
const emailFormRef = ref<FormInstance>()
const { countdown: phoneCountdown, start: startPhoneCountdown } = useCountdown()
const { countdown: emailCountdown, start: startEmailCountdown } = useCountdown()

// ── 邮箱自动补全 ──────────────────────────────────────────────────────────
/** 常用邮箱后缀列表 */
const EMAIL_SUFFIXES = [
  'qq.com',
  '163.com',
  '126.com',
  'gmail.com',
  'outlook.com',
  'hotmail.com',
  'yahoo.com',
  'sina.com',
  'sohu.com',
  'foxmail.com',
]

/** 邮箱自动补全选项 */
const emailOptions = ref<{ value: string }[]>([])

/**
 * 邮箱输入搜索处理
 * 当用户输入 @ 后，根据输入的后缀过滤邮箱选项
 */
const onEmailSearch = (searchText: string) => {
  if (!searchText) {
    emailOptions.value = []
    return
  }

  // 找到 @ 符号的位置
  const atIndex = searchText.indexOf('@')

  if (atIndex === -1) {
    // 还没输入 @，不显示选项
    emailOptions.value = []
    return
  }

  // 获取 @ 后面的部分
  const prefix = searchText.substring(0, atIndex)
  const suffixPart = searchText.substring(atIndex + 1)

  if (!prefix) {
    // @ 前面没有内容，不显示选项
    emailOptions.value = []
    return
  }

  // 过滤匹配的邮箱后缀
  emailOptions.value = EMAIL_SUFFIXES
    .filter(suffix => suffix.startsWith(suffixPart))
    .map(suffix => ({
      value: `${prefix}@${suffix}`,
    }))
}

/**
 * 邮箱选项选择处理
 */
const onEmailSelect = (value: string) => {
  emailForm.value.email = value
}

// ── 登录成功统一处理 ──────────────────────────────────────────────────────
/**
 * 所有登录方式成功后调用：
 * 1. accessToken 存入 localStorage，request.ts 拦截器自动注入 Authorization 头
 * 2. 用户信息写入 Pinia store，页面头部立即显示用户名
 * 3. 检查首次登录是否需要重置密码（手机号/邮箱自动注册的用户）
 * 4. 跳转回路由守卫保存的 redirect 地址（无则去首页）
 */
const handleLoginSuccess = (accessToken: string, user: any) => {
  localStorage.setItem('accessToken', accessToken)
  loginUserStore.setLoginUser(user)

  if (user.needResetPassword === 1) {
    message.warning('可在个人资料中设置密码，以后也能用密码登录')
    localStorage.setItem('needResetPassword', '1')
  } else {
    localStorage.removeItem('needResetPassword')
  }

  message.success('登录成功')
  const redirect = route.query.redirect as string
  router.push(redirect || '/')
}

// ── 账号密码登录 ──────────────────────────────────────────────────────────
const handlePasswordLogin = async () => {
  loading.value = true
  try {
    const res = await myAxios.post('/user/login', {
      ...passwordForm.value,
      captchaKey: captchaKey.value,
    })
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
    } else {
      message.error(res.data.message || '登录失败')
      // 验证码一次性，失败后必须刷新
      fetchCaptcha()
      passwordForm.value.captchaCode = ''
    }
  } finally {
    loading.value = false
  }
}

// ── 手机号验证码登录 ──────────────────────────────────────────────────────
/**
 * 手机号登录流程：
 * 1. confirmRegister=false 试登录
 * 2. 后端返回 40301（凭证未注册）→ 弹出选择框
 * 3. 用户选"注册新账号" → confirmRegister=true 重试
 * 4. 用户选"绑定已有账号" → 引导密码登录后到设置页绑定
 */
const handlePhoneLogin = async () => {
  loading.value = true
  try {
    const res = await myAxios.post('/user/login/phone', {
      ...phoneForm.value,
      confirmRegister: false,
    })
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
    } else if (res.data.code === 40301) {
      showCredentialChoice(CREDENTIAL_TYPE_ENUM.PHONE, phoneForm.value.phone)
    } else {
      message.error(res.data.message || '登录失败')
    }
  } finally {
    loading.value = false
  }
}

// ── 邮箱验证码登录 ────────────────────────────────────────────────────────
const handleEmailLogin = async () => {
  loading.value = true
  try {
    const res = await myAxios.post('/user/login/email', {
      ...emailForm.value,
      confirmRegister: false,
    })
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
    } else if (res.data.code === 40301) {
      showCredentialChoice(CREDENTIAL_TYPE_ENUM.EMAIL, emailForm.value.email)
    } else {
      message.error(res.data.message || '登录失败')
    }
  } finally {
    loading.value = false
  }
}

// ── 凭证选择弹窗（首次使用手机号/邮箱时） ───────────────────────────────
/**
 * @param type   凭证类型：CREDENTIAL_TYPE_ENUM.PHONE | CREDENTIAL_TYPE_ENUM.EMAIL
 * @param value  凭证值（手机号或邮箱地址）
 */
const showCredentialChoice = (type: CredentialType, value: string) => {
  const typeName = CREDENTIAL_TYPE_MAP[type] || '凭证'
  Modal.confirm({
    title: `${typeName} ${value} 尚未注册`,
    content: '请选择操作方式：',
    okText: '注册新账号',
    cancelText: '我已有账号，去绑定',
    okButtonProps: { type: 'primary' },
    onOk: async () => {
      loading.value = true
      try {
        const loginData = type === 'phone'
          ? { ...phoneForm.value, confirmRegister: true }
          : { ...emailForm.value, confirmRegister: true }
        const res = await myAxios.post(`/user/login/${type}`, loginData)
        if (res.data.code === 0) {
          const { accessToken, user } = res.data.data
          handleLoginSuccess(accessToken, user)
        } else {
          message.error(res.data.message || '注册失败')
        }
      } finally {
        loading.value = false
      }
    },
    onCancel: () => {
      message.info('请先用账号密码登录，然后在"设置 → 账号安全"中绑定该' + typeName)
      setMode('password')
    },
  })
}

// ── 统一发送验证码（手机 / 邮箱） ─────────────────────────────────────────
/**
 * 改进点（相比原来的 sendSms / sendEmail 两个重复函数）：
 * 1. 合并为单一函数，通过 type 参数区分，消除重复代码
 * 2. 发送前先触发 ADesign 表单字段级校验（格式/必填），
 *    格式不合法时直接拦截，不浪费短信/邮件配额
 */
const sendVerifyCode = async (type: CredentialType) => {
  const isPhone = type === CREDENTIAL_TYPE_ENUM.PHONE
  const formRef = isPhone ? phoneFormRef : emailFormRef
  const target  = isPhone ? phoneForm.value.phone : emailForm.value.email
  const startCountdown = isPhone ? startPhoneCountdown : startEmailCountdown
  const fieldName = isPhone ? 'phone' : 'email'

  // 触发对应字段的表单校验（必填 + 格式），不通过则拦截
  // ADesign 已在输入框下方展示具体错误提示，这里不再重复 message
  try {
    await formRef.value?.validate([fieldName])
  } catch {
    return
  }

  try {
    const res = await myAxios.post('/user/send-verify-code', null, {
      params: { type, target },
    })
    if (res.data.code === 0) {
      message.success('验证码已发送，请注意查收')
      startCountdown()
    } else {
      message.error(res.data.message || '发送失败，请稍后重试')
    }
  } catch {
    message.error('网络异常，请稍后重试')
  }
}
</script>

<style scoped>
/* ══════════════════════════════════════════════════════
   全屏登录场景
═══════════════════════════════════════════════════════ */
.login-scene {
  position: fixed;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  /* 背景继承 body 的 radial-gradient，保持与系统设计一致 */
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

/* ══════════════════════════════════════════════════════
   背景层（模拟主页内容，在玻璃卡片后方）
═══════════════════════════════════════════════════════ */
.bg-layer {
  position: absolute;
  inset: 0;
  pointer-events: none;
  /* 整体轻微模糊，增强纵深感；scale 避免边缘漏白 */
  filter: blur(2px);
  transform: scale(1.02);
}

/* 浮动光球 */
.bg-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(60px);
  animation: orbFloat 8s ease-in-out infinite alternate;
}
.bg-orb-1 {
  width: 380px; height: 380px;
  top: -100px; left: -80px;
  background: rgba(127, 155, 138, 0.22);
  animation-delay: 0s;
}
.bg-orb-2 {
  width: 420px; height: 420px;
  right: -100px; bottom: 5%;
  background: rgba(181, 166, 203, 0.2);
  animation-delay: 2s;
}
.bg-orb-3 {
  width: 300px; height: 300px;
  bottom: 20%; left: 10%;
  background: rgba(138, 168, 200, 0.18);
  animation-delay: 4s;
}
.bg-orb-4 {
  width: 260px; height: 260px;
  top: 15%; right: 20%;
  background: rgba(200, 183, 154, 0.15);
  animation-delay: 1.5s;
}

@keyframes orbFloat {
  from { transform: translate(0, 0) scale(1); }
  to   { transform: translate(30px, 20px) scale(1.05); }
}

/* 模拟顶部导航栏 */
.bg-topbar {
  position: absolute;
  top: 14px;
  left: 16px; right: 16px;
  height: 56px;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid rgba(255, 255, 255, 0.7);
  display: flex;
  align-items: center;
  padding: 0 20px;
  gap: 20px;
}
.bg-logo-stub {
  width: 100px; height: 22px;
  border-radius: 6px;
  background: rgba(127, 155, 138, 0.35);
}
.bg-nav-stubs {
  display: flex;
  gap: 12px;
  margin-left: auto;
}
.bg-nav-item {
  width: 52px; height: 14px;
  border-radius: 6px;
  background: rgba(180, 180, 180, 0.35);
}

/* 模拟图片瀑布流 */
.bg-masonry {
  position: absolute;
  top: 88px; left: 16px; right: 16px; bottom: 0;
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px;
  padding: 10px;
  overflow: hidden;
}
.bg-card {
  border-radius: 12px;
  /* 高度由内联样式动态生成 */
}

/* ══════════════════════════════════════════════════════
   主玻璃卡片（磨砂透明浮层）
═══════════════════════════════════════════════════════ */
.login-card {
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

  /* 入场动画初始状态 */
  opacity: 0;
  transform: translateY(28px) scale(0.97);
  transition:
    opacity 0.7s cubic-bezier(0.2, 0.8, 0.2, 1),
    transform 0.7s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.login-card.entered {
  opacity: 1;
  transform: translateY(0) scale(1);
  /* 悬浮动画：入场后持续轻微浮动 */
  animation: cardFloat 6s ease-in-out infinite;
  animation-delay: 1s;
}

/* 悬浮动画 */
@keyframes cardFloat {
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
  /* 绿紫渐变背景，营造品牌感 */
  background: linear-gradient(
    160deg,
    rgba(127, 155, 138, 0.14) 0%,
    rgba(181, 166, 203, 0.12) 60%,
    rgba(138, 168, 200, 0.1) 100%
  );
  position: relative;
  overflow: hidden;
}

/* 左侧装饰光晕 */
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
.brand-icon {
  width: 112px; height: 112px;
  flex-shrink: 0;
  border-radius: 12px;
  overflow: hidden;
}
.brand-icon svg { width: 100%; height: 100%; }
.logo-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  border-radius: 12px;
}

.brand-text {
  display: flex;
  flex-direction: column;
  gap: 3px;
}
.brand-name {
  margin: 0;
  font-size: 20px;
  font-weight: 800;
  color: var(--az-text-primary);
  letter-spacing: -0.02em;
}
.brand-tagline {
  margin: 0;
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.characters-area {
  flex: 1;
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
}

/* 左侧功能标签 */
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
.tag-green {
  background: rgba(127, 155, 138, 0.12);
  border-color: rgba(127, 155, 138, 0.3);
  color: #5f7f6d;
}
.tag-purple {
  background: rgba(181, 166, 203, 0.12);
  border-color: rgba(181, 166, 203, 0.3);
  color: #8b78a8;
}
.tag-blue {
  background: rgba(138, 168, 200, 0.12);
  border-color: rgba(138, 168, 200, 0.3);
  color: #5f86a8;
}

/* ── 分隔线 ─────────────────────────────────────────── */
.card-divider {
  width: 1px;
  background: linear-gradient(
    to bottom,
    transparent,
    rgba(200, 200, 200, 0.4) 20%,
    rgba(200, 200, 200, 0.4) 80%,
    transparent
  );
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

.form-header {
  margin-bottom: 32px;
}
.form-title {
  margin: 0 0 8px;
  font-size: 30px;
  font-weight: 800;
  color: var(--az-text-primary);
  letter-spacing: -0.03em;
}
.form-subtitle {
  margin: 0;
  font-size: 15px;
  color: var(--az-text-tertiary);
}

.form-body {
  flex: 1;
}

.wechat-body {
  display: flex;
  align-items: center;
  justify-content: center;
}

/* 验证码行 */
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
  transition: opacity 0.2s ease;
  flex-shrink: 0;
}
.captcha-img:hover { opacity: 0.75; }

/* 验证码发送行 */
.code-row {
  display: flex;
  gap: 12px;
}
.send-code-btn {
  flex-shrink: 0;
  min-width: 120px;
  border-radius: 14px !important;
  font-size: 14px;
}

/* 登录按钮容器 - 增加与表单的间距 */
:deep(.ant-form-item:last-of-type) {
  margin-top: 24px;
  margin-bottom: 0;
  text-align: center;
}

/* 登录按钮 */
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
.submit-btn:not(:disabled):active {
  transform: translateY(0);
}

/* ── 其他登录方式 ──────────────────────────────────── */
.alt-methods {
  margin-top: 20px;
}
.alt-divider {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}
.alt-divider::before,
.alt-divider::after {
  content: '';
  flex: 1;
  height: 1px;
  background: rgba(0, 0, 0, 0.08);
}
.alt-text {
  font-size: 12px;
  color: var(--az-text-tertiary);
  white-space: nowrap;
}

.alt-icons {
  display: flex;
  justify-content: center;
  gap: 14px;
}

.alt-btn {
  width: 44px; height: 44px;
  border-radius: 14px;
  border: 1px solid rgba(0, 0, 0, 0.1);
  background: rgba(255, 255, 255, 0.8);
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--az-text-secondary);
  transition:
    background 0.2s ease,
    border-color 0.2s ease,
    transform 0.15s ease,
    color 0.2s ease,
    box-shadow 0.2s ease;
}
.alt-btn svg {
  width: 20px; height: 20px;
}
.alt-btn:hover {
  background: rgba(255, 255, 255, 1);
  border-color: var(--az-accent);
  color: var(--az-accent-strong);
  transform: translateY(-2px);
  box-shadow: 0 4px 12px rgba(127, 155, 138, 0.2);
}
.alt-btn.active {
  background: rgba(127, 155, 138, 0.12);
  border-color: var(--az-accent-strong);
  color: var(--az-accent-strong);
  box-shadow: 0 2px 8px rgba(95, 127, 109, 0.2);
}

/* ── 注册入口 ─────────────────────────────────────── */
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
.form-link:hover {
  color: var(--az-accent);
}
.form-sep {
  margin: 0 6px;
  color: var(--az-text-tertiary);
}

/* ══════════════════════════════════════════════════════
   Ant Design 覆盖样式（贴合玻璃面板风格）
═══════════════════════════════════════════════════════ */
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

:deep(.ant-form-item) {
  margin-bottom: 16px;
}

/* ══════════════════════════════════════════════════════
   响应式：窄屏时隐藏左侧，全宽显示表单
═══════════════════════════════════════════════════════ */
@media (max-width: 720px) {
  .login-card {
    flex-direction: column;
    min-height: auto;
    width: calc(100vw - 24px);
    border-radius: 24px;
  }
  .card-left {
    flex: 0 0 auto;
    padding: 28px 24px 20px;
    /* 窄屏时简化左侧：只显示品牌，隐藏小人和标签 */
  }
  .characters-area { display: none; }
  .left-tags { display: none; }
  .card-divider { width: auto; height: 1px; }
  .card-right { padding: 28px 24px 24px; }
}
</style>
