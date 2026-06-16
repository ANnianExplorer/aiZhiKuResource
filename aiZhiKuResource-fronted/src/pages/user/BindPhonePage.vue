<template>
  <div class="bind-scene">
    <!-- 右上角返回按钮 -->
    <button class="back-btn" @click="goBack">
      <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <path d="M19 12H5M12 19l-7-7 7-7"/>
      </svg>
      <span>返回</span>
    </button>

    <!-- 绑定卡片 -->
    <div class="bind-card" :class="{ entered: cardEntered }">
      <div class="bind-header">
        <div class="bind-icon phone-icon">
          <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <rect x="5" y="2" width="14" height="20" rx="3"/>
            <circle cx="12" cy="18" r="1" fill="currentColor" stroke="none"/>
          </svg>
        </div>
        <h2 class="bind-title">绑定手机号</h2>
        <p class="bind-subtitle">绑定后可使用手机号快速登录</p>
      </div>

      <a-form :model="form" @finish="handleSubmit" layout="vertical" class="bind-form">
        <a-form-item
          name="phone"
          :rules="[
            { required: true, message: '请输入手机号' },
            { pattern: /^1[3-9]\d{9}$/, message: '手机号格式不正确' },
          ]"
        >
          <a-input
            v-model:value="form.phone"
            placeholder="请输入手机号"
            size="large"
            @blur="checkPhoneExists"
          >
            <template #prefix>
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" opacity="0.5">
                <rect x="5" y="2" width="14" height="20" rx="3"/>
                <circle cx="12" cy="18" r="1" fill="currentColor" stroke="none"/>
              </svg>
            </template>
          </a-input>
          <div v-if="phoneExistsError" class="exists-error">{{ phoneExistsError }}</div>
        </a-form-item>

        <a-form-item name="verifyCode" :rules="[{ required: true, message: '请输入验证码' }]">
          <div class="code-row">
            <a-input v-model:value="form.verifyCode" placeholder="短信验证码" size="large" style="flex: 1" />
            <a-button size="large" :disabled="countdown > 0 || !!phoneExistsError" class="send-code-btn" @click="sendCode">
              {{ countdown > 0 ? `${countdown}s` : '获取验证码' }}
            </a-button>
          </div>
        </a-form-item>

        <a-form-item>
          <a-button type="primary" html-type="submit" size="large" block :loading="loading" class="submit-btn">
            绑定
          </a-button>
        </a-form-item>
      </a-form>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import myAxios from '@/request'
import { bindPhone, checkCredentialExists } from '@/api/userBindController'
import { CREDENTIAL_TYPE_ENUM } from '@/constants/credential'

const router = useRouter()
const loading = ref(false)
const countdown = ref(0)
const cardEntered = ref(false)
const phoneExistsError = ref('')
const form = ref({ phone: '', verifyCode: '' })

onMounted(() => {
  requestAnimationFrame(() => { cardEntered.value = true })
})

/** 检查手机号是否已被其他用户绑定 */
const checkPhoneExists = async () => {
  if (!form.value.phone || form.value.phone.length < 11) {
    phoneExistsError.value = ''
    return
  }
  try {
    const res = await checkCredentialExists({
      type: CREDENTIAL_TYPE_ENUM.PHONE,
      identifier: form.value.phone,
    })
    if (res.data.code === 0 && res.data.data === true) {
      phoneExistsError.value = '该手机号已被其他账号绑定'
    } else {
      phoneExistsError.value = ''
    }
  } catch {
    phoneExistsError.value = ''
  }
}

/** 发送验证码 */
const sendCode = async () => {
  if (!form.value.phone) {
    message.warning('请先输入手机号')
    return
  }
  try {
    const res = await myAxios.post('/user/send-verify-code', null, {
      params: { type: CREDENTIAL_TYPE_ENUM.PHONE, target: form.value.phone },
    })
    if (res.data.code === 0) {
      message.success('验证码已发送')
      startCountdown()
    } else {
      message.error(res.data.message || '发送失败')
    }
  } catch {
    message.error('网络异常')
  }
}

/** 倒计时 */
const startCountdown = () => {
  countdown.value = 60
  const timer = setInterval(() => {
    countdown.value--
    if (countdown.value <= 0) clearInterval(timer)
  }, 1000)
}

/** 提交绑定 */
const handleSubmit = async () => {
  loading.value = true
  try {
    const res = await bindPhone(form.value)
    if (res.data.code === 0) {
      message.success('手机号绑定成功')
      // 跳转回首页，并携带参数自动打开设置弹窗
      router.push({ path: '/', query: { openSettings: 'true' } })
    } else {
      message.error(res.data.message || '绑定失败')
    }
  } catch {
    message.error('绑定失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

/** 返回（携带 openSettings 参数，自动打开设置弹窗） */
const goBack = () => {
  router.push({ path: '/', query: { openSettings: 'true' } })
}
</script>

<style scoped>
.bind-scene {
  position: fixed;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background:
    radial-gradient(circle at 8% 8%, rgba(127, 155, 138, 0.22), transparent 32%),
    radial-gradient(circle at 90% 10%, rgba(138, 168, 200, 0.22), transparent 30%),
    linear-gradient(135deg, #f6f7f3, #eef2ec);
}

.back-btn {
  position: fixed;
  top: 20px;
  left: 24px;
  z-index: 100;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 16px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.75);
  backdrop-filter: blur(12px);
  border: 1px solid rgba(255, 255, 255, 0.8);
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.08);
  color: var(--az-text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.25s ease;
}

.back-btn:hover {
  background: rgba(255, 255, 255, 0.95);
  color: var(--az-accent-strong);
  transform: translateY(-1px);
}

.bind-card {
  width: 420px;
  padding: 40px 36px;
  border-radius: 28px;
  background: rgba(252, 251, 248, 0.82);
  backdrop-filter: blur(48px) saturate(1.5);
  border: 1px solid rgba(255, 255, 255, 0.88);
  box-shadow:
    0 32px 80px rgba(20, 30, 25, 0.16),
    0 8px 24px rgba(40, 60, 50, 0.1);
  opacity: 0;
  transform: translateY(24px) scale(0.97);
  transition: opacity 0.6s cubic-bezier(0.2, 0.8, 0.2, 1), transform 0.6s cubic-bezier(0.2, 0.8, 0.2, 1);
}

.bind-card.entered {
  opacity: 1;
  transform: translateY(0) scale(1);
}

.bind-header {
  text-align: center;
  margin-bottom: 32px;
}

.bind-icon {
  width: 64px;
  height: 64px;
  border-radius: 20px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin: 0 auto 16px;
}

.phone-icon {
  background: rgba(127, 155, 138, 0.15);
  color: #5f7f6d;
}

.bind-title {
  margin: 0 0 8px;
  font-size: 24px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.bind-subtitle {
  margin: 0;
  font-size: 14px;
  color: var(--az-text-tertiary);
}

.bind-form {
  margin-top: 8px;
}

.code-row {
  display: flex;
  gap: 12px;
}

.send-code-btn {
  flex-shrink: 0;
  min-width: 120px;
  border-radius: 12px !important;
}

.submit-btn {
  border-radius: 12px !important;
  font-weight: 600;
  height: 44px;
  background: var(--az-accent-strong) !important;
  border-color: var(--az-accent-strong) !important;
  box-shadow: 0 6px 18px rgba(95, 127, 109, 0.3);
}

:deep(.ant-input-affix-wrapper),
:deep(.ant-input) {
  border-radius: 12px !important;
  border-color: rgba(0, 0, 0, 0.1) !important;
  background: rgba(255, 255, 255, 0.85) !important;
}

.exists-error {
  margin-top: 4px;
  font-size: 12px;
  color: #ff4d4f;
}
</style>
