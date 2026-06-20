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
        <div class="bind-icon wechat-icon">
          <svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2">
            <path d="M9 11a3 3 0 1 0 0-6 3 3 0 0 0 0 6z"/>
            <path d="M15.5 7.5c3.2 0 5.5 2.1 5.5 4.8 0 1.4-.6 2.6-1.6 3.5l1.6 3-3.3-1.2a6 6 0 0 1-2.2.4c-3.2 0-5.5-2.1-5.5-4.8"/>
          </svg>
        </div>
        <h2 class="bind-title">绑定微信</h2>
        <p class="bind-subtitle">扫码关注公众号，即可绑定微信登录</p>
      </div>

      <!-- 微信扫码组件 -->
      <div class="wechat-bind-panel">
        <WechatLoginPanel
          :init-api="getBindWechatQrcode"
          :poll-api="checkBindWechatStatus"
          tip-text="使用微信扫码，关注公众号即可绑定"
          :no-auto-navigate="true"
          @done="onBindSuccess"
          @error="onBindError"
        />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import WechatLoginPanel from '@/components/login/WechatLoginPanel.vue'
import { getBindWechatQrcode, checkBindWechatStatus } from '@/api/userBindController'

const router = useRouter()
const cardEntered = ref(false)

onMounted(() => {
  requestAnimationFrame(() => { cardEntered.value = true })
})

/** 绑定成功 */
const onBindSuccess = () => {
  message.success('微信绑定成功')
  setTimeout(() => {
    router.push({ path: '/', query: { openSettings: 'true' } })
  }, 1500)
}

/** 绑定失败（微信已被其他账号绑定） */
const onBindError = (errorMsg: string) => {
  message.error(errorMsg)
}

/** 返回 */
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
  margin-bottom: 24px;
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

.wechat-icon {
  background: rgba(7, 193, 96, 0.15);
  color: #07c160;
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

.wechat-bind-panel {
  margin-top: 8px;
}
</style>