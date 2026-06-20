<template>
  <div class="wechat-panel">

    <!-- 等待扫码状态 -->
    <div v-if="status === WECHAT_LOGIN_STATUS.WAITING">
      <!-- 二维码加载中显示 Loading，加载完成后显示图片 -->
      <div class="qrcode-wrapper">
        <img v-if="qrcodeUrl" :src="qrcodeUrl" class="qrcode" alt="微信扫码登录" />
        <div v-else class="loading">
          <a-spin tip="加载中..." />
        </div>
      </div>
      <p class="tip">{{ tipText }}</p>
      <p class="expire-tip" :class="{ urgent: countdown <= 10 }">二维码 {{ countdown }} 秒后过期</p>
    </div>

    <!-- 扫码成功，等待跳转 -->
    <div v-else-if="status === WECHAT_LOGIN_STATUS.SCANNED" class="scanned">
      <div class="scanned-icon">✅</div>
      <p class="scanned-title">扫码成功！</p>
      <p class="scanned-subtitle">请在微信中完成关注，正在跳转...</p>
      <a-spin size="small" />
    </div>

    <!-- 二维码过期 -->
    <div v-else-if="status === WECHAT_LOGIN_STATUS.EXPIRED" class="expired">
      <p>二维码已过期</p>
      <a-button @click="init">重新获取</a-button>
    </div>

    <!-- 业务错误（如：微信已被其他账号绑定、获取二维码失败等） -->
    <div v-else-if="status === WECHAT_LOGIN_STATUS.ERROR" class="error-state">
      <div class="error-icon">❌</div>
      <p class="error-msg">{{ errorMessage }}</p>
      <a-button @click="init">重新获取</a-button>
    </div>

  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { getLoginQrcode, checkLoginStatus } from '@/api/wechatController'
import { WECHAT_LOGIN_STATUS, type WechatLoginStatusType } from '@/constants/wechat'
import { useCountdown } from '@/utils/useCountdown'

const props = withDefaults(defineProps<{
  /** 获取二维码的 API 函数 */
  initApi?: () => Promise<any>
  /** 轮询状态的 API 函数，参数为 sceneId */
  pollApi?: (params: { sceneId: string }) => Promise<any>
  /** 提示文字 */
  tipText?: string
  /** 为 true 时，done 后不自动存储 token 和跳转（由父组件处理） */
  noAutoNavigate?: boolean
}>(), {
  initApi: getLoginQrcode,
  pollApi: checkLoginStatus,
  tipText: '使用微信扫码，关注公众号即可登录',
  noAutoNavigate: false,
})

const emit = defineEmits<{
  (e: 'done', data: any): void
  (e: 'error', message: string): void
}>()

const router = useRouter()
const route = useRoute()   // 用于读取 ?redirect= 参数，扫码成功后跳回原页面
const loginUserStore = useLoginUserStore()

const qrcodeUrl = ref('')                                 // 后端生成的带参二维码图片 URL
const sceneId = ref('')                                   // 场景值，轮询时用于查询扫码结果
const status = ref<WechatLoginStatusType>(WECHAT_LOGIN_STATUS.WAITING)
const errorMessage = ref('')                              // 业务错误信息（ERROR 状态时展示）
let pollTimer: ReturnType<typeof setInterval> | null = null

// 倒计时：归零时自动标记过期
const { countdown, start: startCountdown, stop: stopCountdown } = useCountdown({
  onFinish: () => {
    stopPoll()
    status.value = WECHAT_LOGIN_STATUS.EXPIRED
  },
})

/**
 * 初始化：获取二维码并开始轮询
 */
const init = async () => {
  status.value = WECHAT_LOGIN_STATUS.WAITING
  qrcodeUrl.value = ''
  errorMessage.value = ''
  try {
    const res = await props.initApi()
    if (res.data.code === 0) {
      qrcodeUrl.value = res.data.data.qrcodeUrl
      sceneId.value = res.data.data.sceneId
      startPoll()
    } else {
      errorMessage.value = '获取二维码失败，请稍后重试'
      status.value = WECHAT_LOGIN_STATUS.ERROR
    }
  } catch {
    errorMessage.value = '网络异常，请稍后重试'
    status.value = WECHAT_LOGIN_STATUS.ERROR
  }
}

/**
 * 每 2 秒轮询一次扫码状态
 */
const startPoll = () => {
  stopPoll()  // 防止重复启动多个定时器
  startCountdown()  // 启动 60s 倒计时

  pollTimer = setInterval(async () => {
    const res = await props.pollApi({ sceneId: sceneId.value })
    if (res.data.code !== 0) return

    const data = res.data.data
    const { status: s } = data

    if (s === WECHAT_LOGIN_STATUS.DONE) {
      stopPoll()

      // 绑定模式：检查是否绑定失败（success === false）
      if (data.success === false) {
        errorMessage.value = data.errorMsg || '绑定失败'
        status.value = WECHAT_LOGIN_STATUS.ERROR
        emit('error', errorMessage.value)
        return
      }

      // 成功：显示扫码成功提示
      status.value = WECHAT_LOGIN_STATUS.SCANNED
      emit('done', data)

      // 登录模式（默认）：自动存储 token 并跳转
      if (!props.noAutoNavigate && data.accessToken) {
        localStorage.setItem('accessToken', data.accessToken)
        loginUserStore.setLoginUser(data.user)
        setTimeout(() => {
          message.success('登录成功')
          const redirect = route.query.redirect as string
          router.push(redirect || '/')
        }, 1500)
      }
    } else if (s === WECHAT_LOGIN_STATUS.EXPIRED) {
      // 二维码过期：停止轮询，显示过期提示和重新获取按钮
      stopPoll()
      status.value = WECHAT_LOGIN_STATUS.EXPIRED
    }
    // 'waiting' 状态不处理，等待下次轮询
  }, 2000)
}

/** 停止轮询和倒计时（组件销毁或二维码过期时调用） */
const stopPoll = () => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
  stopCountdown()
}

// 组件挂载时自动初始化
// 父组件用 v-if="activeTab === 'wechat'" 控制懒加载，只有切换到微信 Tab 时才挂载
onMounted(init)

// 组件销毁时（切换 Tab 或离开页面）停止轮询，避免内存泄漏和无效请求
onUnmounted(stopPoll)
</script>

<style scoped>
.wechat-panel {
  text-align: center;
  padding: 20px 0;
}

.qrcode {
  width: 200px;
  height: 200px;
  border: 1px solid #eee;
  border-radius: 8px;
}

.loading {
  height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.tip {
  margin-top: 12px;
  color: #333;
}

.expire-tip {
  color: #999;
  font-size: 12px;
  transition: color 0.3s;
}

.expire-tip.urgent {
  color: #ff4d4f;
  font-weight: 500;
}

.expired {
  color: #999;
  padding: 40px 0;
}

.scanned {
  padding: 30px 0;
}

.scanned-icon {
  font-size: 48px;
  margin-bottom: 12px;
}

.scanned-title {
  font-size: 18px;
  font-weight: 600;
  color: #52c41a;
  margin: 0 0 8px;
}

.scanned-subtitle {
  color: #666;
  margin: 0 0 16px;
  font-size: 14px;
}

.error-state {
  padding: 30px 0;
}

.error-icon {
  font-size: 36px;
  margin-bottom: 12px;
}

.error-msg {
  color: #ff4d4f;
  margin: 0 0 16px;
  font-size: 14px;
}
</style>
