<template>
  <a-modal
    :open="visible"
    :footer="null"
    :closable="false"
    width="100%"
    wrap-class-name="share-space-fullscreen"
    :destroy-on-close="true"
  >
    <div class="share-space-container">
      <!-- 左侧装饰 -->
      <div class="share-space-left">
        <div class="decoration-ring"></div>
        <div class="decoration-icon">
          <SafetyOutlined />
        </div>
      </div>

      <!-- 右侧内容 -->
      <div class="share-space-right">
        <h2 class="share-title">确认公开分享</h2>
        <p class="share-subtitle">
          你正在将 <strong>{{ resourceTitle || '该资源' }}</strong> 的可见性设置为<em>公开分享</em>
        </p>

        <!-- 醒目警告 -->
        <div class="warning-box">
          <div class="warning-header">
            <ExclamationCircleFilled class="warning-icon" />
            <span>提交前请确认</span>
          </div>
          <ul class="warning-list">
            <li>
              <strong>需要审核</strong> — 公开分享申请提交后，需由<em>管理员审核</em>，通过后资源才会在公共广场展示
            </li>
            <li>
              <strong>内容合规</strong> — 请确保分享内容符合平台规范，不传播违规、侵权或不当内容
            </li>
            <li>
              <strong>审核期间不可撤回</strong> — 审核期间你可在「我的申请」中撤回申请，审核通过后不可撤销
            </li>
          </ul>
        </div>

        <!-- 底部操作 -->
        <div class="share-actions">
          <a-button size="large" @click="handleCancel">取消</a-button>
          <a-button type="primary" size="large" @click="handleConfirm">
            确认，继续提交
          </a-button>
        </div>
      </div>
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { SafetyOutlined, ExclamationCircleFilled } from '@ant-design/icons-vue'

defineProps<{
  visible: boolean
  resourceTitle?: string
}>()

const emit = defineEmits<{
  (e: 'confirm'): void
  (e: 'cancel'): void
}>()

const handleConfirm = () => emit('confirm')
const handleCancel = () => emit('cancel')
</script>

<style>
.share-space-fullscreen {
  backdrop-filter: blur(12px);
  -webkit-backdrop-filter: blur(12px);
}
.share-space-fullscreen .ant-modal {
  max-width: 100vw !important;
  top: 0;
  padding-bottom: 0;
}
.share-space-fullscreen .ant-modal-content {
  min-height: 100vh;
  border-radius: 0;
  background: rgba(255, 255, 255, 0.76);
  backdrop-filter: blur(20px);
  -webkit-backdrop-filter: blur(20px);
}
.share-space-fullscreen .ant-modal-body {
  min-height: calc(100vh - 2px);
  display: flex;
  align-items: center;
  justify-content: center;
}
</style>

<style scoped>
.share-space-container {
  display: flex;
  align-items: center;
  gap: 48px;
  max-width: 720px;
  margin: 0 auto;
  padding: 40px 0;
}

.share-space-left {
  flex-shrink: 0;
  position: relative;
  width: 140px;
  height: 140px;
}

.decoration-ring {
  position: absolute;
  inset: 0;
  border-radius: 50%;
  border: 2px dashed var(--az-accent-strong, #487cc7);
  opacity: 0.3;
  animation: ringSpin 20s linear infinite;
}

@keyframes ringSpin {
  from { transform: rotate(0deg); }
  to { transform: rotate(360deg); }
}

.decoration-icon {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 44px;
  color: var(--az-accent-strong, #487cc7);
}

.share-space-right {
  flex: 1;
  min-width: 0;
}

.share-title {
  margin: 0;
  font-size: 28px;
  font-weight: 800;
  color: var(--az-text-primary);
  letter-spacing: -0.03em;
}

.share-subtitle {
  margin: 8px 0 0;
  font-size: 14px;
  color: var(--az-text-secondary);
}

.share-subtitle strong {
  color: var(--az-text-primary);
}

.share-subtitle em {
  font-style: normal;
  color: #fa8c16;
  font-weight: 600;
}

.warning-box {
  margin-top: 24px;
  padding: 18px 20px;
  border-radius: 16px;
  background: linear-gradient(135deg, rgba(250, 173, 20, 0.08), rgba(250, 140, 22, 0.04));
  border: 1px solid rgba(250, 140, 22, 0.22);
}

.warning-header {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 700;
  color: #ad6800;
}

.warning-icon {
  font-size: 18px;
  color: #fa8c16;
}

.warning-list {
  margin: 10px 0 0;
  padding-left: 18px;
  font-size: 13px;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.warning-list li {
  margin-bottom: 4px;
}

.warning-list em {
  font-style: normal;
  color: var(--az-accent-strong, #487cc7);
  font-weight: 500;
}

.warning-list strong {
  color: var(--az-text-primary);
}

.share-actions {
  display: flex;
  justify-content: flex-end;
  gap: 12px;
  margin-top: 28px;
}

@media (max-width: 640px) {
  .share-space-container {
    flex-direction: column;
    gap: 24px;
  }
  .share-space-left {
    width: 80px;
    height: 80px;
  }
  .decoration-icon {
    font-size: 28px;
  }
}
</style>
