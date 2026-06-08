<template>
  <div class="wechat-panel">

    <!-- 等待扫码状态 -->
    <div v-if="status === 'waiting'">
      <!-- 二维码加载中显示 Loading，加载完成后显示图片 -->
      <img v-if="qrcodeUrl" :src="qrcodeUrl" class="qrcode" alt="微信扫码登录" />
      <div v-else class="loading">
        <a-spin tip="加载中..." />
      </div>
      <p class="tip">使用微信扫码，关注公众号即可登录</p>
      <p class="expire-tip">二维码 5 分钟内有效</p>
    </div>

    <!-- 二维码过期 -->
    <div v-else-if="status === 'expired'" class="expired">
      <p>二维码已过期</p>
      <a-button @click="init">重新获取</a-button>
    </div>

  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import myAxios from '@/request'

const router = useRouter()
const route = useRoute()   // 用于读取 ?redirect= 参数，扫码成功后跳回原页面
const loginUserStore = useLoginUserStore()

const qrcodeUrl = ref('')                                 // 后端生成的带参二维码图片 URL
const sceneId = ref('')                                   // 场景值，轮询时用于查询扫码结果
const status = ref<'waiting' | 'expired'>('waiting')
let pollTimer: ReturnType<typeof setInterval> | null = null

/**
 * 初始化：获取二维码并开始轮询
 * 接口：GET /wechat/qrcode → { qrcodeUrl, sceneId }
 */
const init = async () => {
  status.value = 'waiting'
  qrcodeUrl.value = ''
  const res = await myAxios.get('/wechat/qrcode')
  if (res.data.code === 0) {
    qrcodeUrl.value = res.data.data.qrcodeUrl
    sceneId.value = res.data.data.sceneId
    startPoll()
  }
}

/**
 * 每 2 秒轮询一次扫码状态
 * 接口：GET /wechat/login-status?sceneId=xxx
 * 后端返回 status: 'done'（扫码完成）| 'expired'（二维码过期）| 'waiting'（等待中）
 */
const startPoll = () => {
  stopPoll()  // 防止重复启动多个定时器
  pollTimer = setInterval(async () => {
    const res = await myAxios.get('/wechat/login-status', {
      params: { sceneId: sceneId.value },
    })
    if (res.data.code !== 0) return

    const { status: s, accessToken, user } = res.data.data
    if (s === 'done') {
      // 扫码成功：存 token，更新 store，跳转回原页面
      stopPoll()
      localStorage.setItem('accessToken', accessToken)
      loginUserStore.setLoginUser(user)
      message.success('登录成功')
      const redirect = route.query.redirect as string
      router.push(redirect || '/')
    } else if (s === 'expired') {
      // 二维码过期：停止轮询，显示过期提示和重新获取按钮
      stopPoll()
      status.value = 'expired'
    }
    // 'waiting' 状态不处理，等待下次轮询
  }, 2000)
}

/** 停止轮询（组件销毁或二维码过期时调用） */
const stopPoll = () => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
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
}

.expired {
  color: #999;
  padding: 40px 0;
}
</style>
