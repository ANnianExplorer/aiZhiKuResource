<template>
  <div id="userLoginPage">
    <h2 class="title">AiZhiKuResource - 用户登录</h2>
    <div class="desc">AiZhiKuResource</div>

    <!-- Tab 切换：密码 / 手机号 / 邮箱 / 微信 -->
    <a-tabs v-model:activeKey="activeTab" centered>

      <!-- ────── Tab 1：账号密码 ────── -->
      <a-tab-pane key="password" tab="账号密码">
        <a-form :model="passwordForm" @finish="handlePasswordLogin" autocomplete="off">

          <a-form-item name="userAccount" :rules="[{ required: true, message: '请输入账号' }]">
            <a-input v-model:value="passwordForm.userAccount" placeholder="请输入账号" />
          </a-form-item>

          <a-form-item
            name="userPassword"
            :rules="[
              { required: true, message: '请输入密码' },
              { min: 6, message: '密码不能小于 6 位' },
            ]"
          >
            <a-input-password v-model:value="passwordForm.userPassword" placeholder="请输入密码" />
          </a-form-item>

          <!-- 图形验证码：后端 PasswordLoginStrategy 会校验，防止机器人暴力破解 -->
          <a-form-item name="captchaCode" :rules="[{ required: true, message: '请输入图形验证码' }]">
            <a-row :gutter="8" align="middle">
              <a-col :flex="1">
                <a-input v-model:value="passwordForm.captchaCode" placeholder="图形验证码" />
              </a-col>
              <a-col>
                <!-- 点击图片刷新验证码（一次性使用，失败后会自动刷新） -->
                <img
                  :src="captchaBase64"
                  alt="验证码"
                  class="captcha-img"
                  title="点击刷新"
                  @click="fetchCaptcha"
                />
              </a-col>
            </a-row>
          </a-form-item>

          <a-form-item>
            <a-button type="primary" html-type="submit" style="width: 100%" :loading="loading">
              登录
            </a-button>
          </a-form-item>

          <div class="tips">
            没有账号？<RouterLink to="/user/register">去注册</RouterLink>
          </div>
        </a-form>
      </a-tab-pane>

      <!-- ────── Tab 2：手机号验证码 ────── -->
      <a-tab-pane key="phone" tab="手机号">
        <a-form :model="phoneForm" @finish="handlePhoneLogin" autocomplete="off">

          <a-form-item
            name="phone"
            :rules="[
              { required: true, message: '请输入手机号' },
              { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确' },
            ]"
          >
            <a-input v-model:value="phoneForm.phone" placeholder="请输入手机号" />
          </a-form-item>

          <a-form-item name="verifyCode" :rules="[{ required: true, message: '请输入验证码' }]">
            <a-row :gutter="8">
              <a-col :span="16">
                <a-input v-model:value="phoneForm.verifyCode" placeholder="短信验证码" />
              </a-col>
              <a-col :span="8">
                <!-- 发送后倒计时 60s，防止重复发送 -->
                <a-button block :disabled="phoneCountdown > 0" @click="sendSms">
                  {{ phoneCountdown > 0 ? `${phoneCountdown}s 后重发` : '获取验证码' }}
                </a-button>
              </a-col>
            </a-row>
          </a-form-item>

          <a-form-item>
            <a-button type="primary" html-type="submit" style="width: 100%" :loading="loading">
              登录 / 注册
            </a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- ────── Tab 3：邮箱验证码 ────── -->
      <a-tab-pane key="email" tab="邮箱">
        <a-form :model="emailForm" @finish="handleEmailLogin" autocomplete="off">

          <a-form-item
            name="email"
            :rules="[
              { required: true, message: '请输入邮箱' },
              { type: 'email' as const, message: '邮箱格式不正确' },
            ]"
          >
            <a-input v-model:value="emailForm.email" placeholder="请输入邮箱" />
          </a-form-item>

          <a-form-item name="verifyCode" :rules="[{ required: true, message: '请输入验证码' }]">
            <a-row :gutter="8">
              <a-col :span="16">
                <a-input v-model:value="emailForm.verifyCode" placeholder="邮箱验证码" />
              </a-col>
              <a-col :span="8">
                <a-button block :disabled="emailCountdown > 0" @click="sendEmail">
                  {{ emailCountdown > 0 ? `${emailCountdown}s 后重发` : '获取验证码' }}
                </a-button>
              </a-col>
            </a-row>
          </a-form-item>

          <a-form-item>
            <a-button type="primary" html-type="submit" style="width: 100%" :loading="loading">
              登录 / 注册
            </a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- ────── Tab 4：微信扫码（v-if 懒加载，切换到此 Tab 才挂载组件和发请求） ────── -->
      <a-tab-pane key="wechat" tab="微信">
        <WechatLoginPanel v-if="activeTab === 'wechat'" />
      </a-tab-pane>

    </a-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import myAxios from '@/request'
import WechatLoginPanel from '@/components/login/WechatLoginPanel.vue'

const router = useRouter()
const route = useRoute()   // 用于读取 ?redirect= 参数，登录后跳回原页面
const loginUserStore = useLoginUserStore()
const loading = ref(false)
const activeTab = ref('password')

// ── 图形验证码 ────────────────────────────────────────────────────────────
const captchaBase64 = ref('')  // base64 图片，直接赋给 <img :src>
const captchaKey = ref('')     // 服务端 key，提交时一并发给后端做比对

/**
 * 获取/刷新图形验证码
 * 接口：GET /user/captcha → { base64Image, captchaKey }
 * 调用时机：页面加载时 + 密码登录失败后
 */
const fetchCaptcha = async () => {
  const res = await myAxios.get('/user/captcha')
  if (res.data.code === 0) {
    // 后端返回纯 base64 字符串，img 标签需要完整 data URL 才能渲染
    // 若后端已包含 "data:image/png;base64," 前缀则直接赋值即可
    const raw = res.data.data.base64Image as string
    captchaBase64.value = raw.startsWith('data:') ? raw : `data:image/png;base64,${raw}`
    captchaKey.value = res.data.data.captchaKey
  }
}

// 页面加载时预取验证码（密码 Tab 默认展示）
onMounted(fetchCaptcha)

// ── 表单数据 ──────────────────────────────────────────────────────────────
const passwordForm = ref({ userAccount: '', userPassword: '', captchaCode: '' })
const phoneForm = ref({ phone: '', verifyCode: '' })
const emailForm = ref({ email: '', verifyCode: '' })
const phoneCountdown = ref(0)  // 手机号验证码发送倒计时（秒）
const emailCountdown = ref(0)  // 邮箱验证码发送倒计时（秒）

// ── 登录成功统一处理 ──────────────────────────────────────────────────────
/**
 * 所有登录方式成功后调用：
 * 1. accessToken 存入 localStorage，request.ts 请求拦截器会自动注入 Authorization 头
 * 2. 用户信息存入 Pinia store，页面头部立即显示用户名
 * 3. 检查是否需要重置密码（手机号/邮箱首次自动注册的用户）
 * 4. 跳转回 access/index.ts 路由守卫保存的 redirect 地址（无则去首页）
 */
const handleLoginSuccess = (accessToken: string, user: any) => {
  localStorage.setItem('accessToken', accessToken)
  loginUserStore.setLoginUser(user)

  // 检查是否需要重置密码
  if (user.needResetPassword === 1) {
    message.warning('您的账号使用默认密码登录，请尽快修改密码以保障账号安全')
    // 标记需要显示重置密码提示（存储到 localStorage，供导航栏读取）
    localStorage.setItem('needResetPassword', '1')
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
      captchaKey: captchaKey.value,  // 后端用 key 从 Redis 取验证码原文进行比对
    })
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
    } else {
      message.error(res.data.message || '登录失败')
      // 验证码一次性，失败后必须刷新，否则再次提交一定失败
      fetchCaptcha()
      passwordForm.value.captchaCode = ''
    }
  } finally {
    loading.value = false
  }
}

// ── 手机号验证码登录 ──────────────────────────────────────────────────────
const handlePhoneLogin = async () => {
  loading.value = true
  try {
    const res = await myAxios.post('/user/login/phone', phoneForm.value)
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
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
    const res = await myAxios.post('/user/login/email', emailForm.value)
    if (res.data.code === 0) {
      const { accessToken, user } = res.data.data
      handleLoginSuccess(accessToken, user)
    } else {
      message.error(res.data.message || '登录失败')
    }
  } finally {
    loading.value = false
  }
}

// ── 验证码倒计时工具 ──────────────────────────────────────────────────────
/**
 * 启动 60s 倒计时，期间禁用发送按钮，防止重复触发
 * @param counter 对应的 ref（phoneCountdown 或 emailCountdown）
 */
const startCountdown = (counter: typeof phoneCountdown) => {
  counter.value = 60
  const timer = setInterval(() => {
    counter.value--
    if (counter.value <= 0) clearInterval(timer)
  }, 1000)
}

// ── 发送短信验证码 ────────────────────────────────────────────────────────
const sendSms = async () => {
  if (!phoneForm.value.phone) {
    message.warning('请先输入手机号')
    return
  }
  try {
    // 接口：POST /user/send-verify-code?type=phone&target=手机号
    // 后端有 IP + 账号双维度限流，超限会返回具体错误信息
    const res = await myAxios.post('/user/send-verify-code', null, {
      params: { type: 'phone', target: phoneForm.value.phone },
    })
    if (res.data.code === 0) {
      message.success('验证码已发送，请注意查收')
      startCountdown(phoneCountdown)
    } else {
      message.error(res.data.message || '发送失败，请稍后重试')
    }
  } catch {
    message.error('网络异常，请稍后重试')
  }
}

// ── 发送邮箱验证码 ────────────────────────────────────────────────────────
const sendEmail = async () => {
  if (!emailForm.value.email) {
    message.warning('请先输入邮箱')
    return
  }
  try {
    const res = await myAxios.post('/user/send-verify-code', null, {
      params: { type: 'email', target: emailForm.value.email },
    })
    if (res.data.code === 0) {
      message.success('验证码已发送，请注意查收')
      startCountdown(emailCountdown)
    } else {
      message.error(res.data.message || '发送失败，请稍后重试')
    }
  } catch {
    message.error('网络异常，请稍后重试')
  }
}
</script>

<style scoped>
#userLoginPage {
  max-width: 420px;
  margin: 0 auto;
}

.title {
  text-align: center;
  margin-bottom: 8px;
}

.desc {
  text-align: center;
  color: #bbb;
  margin-bottom: 16px;
}

/* 图形验证码图片：与输入框等高，点击可刷新 */
.captcha-img {
  height: 32px;
  cursor: pointer;
  border-radius: 4px;
  border: 1px solid #d9d9d9;
  vertical-align: middle;
}

.tips {
  margin-bottom: 16px;
  color: #bbb;
  font-size: 13px;
  text-align: right;
}
</style>
