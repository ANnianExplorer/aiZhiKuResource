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
          <SendOutlined />
        </div>
      </div>

      <!-- 右侧内容 -->
      <div class="share-space-right">
        <h2 class="share-title">共享到团队空间</h2>
        <p class="share-subtitle">
          你正在将 <strong>{{ resourceTitle || '该资源' }}</strong> 共享到团队空间
        </p>

        <!-- 空间选择 -->
        <div class="space-select-area">
          <label class="select-label">选择目标团队空间</label>
          <a-select
            v-model:value="selectedSpaceId"
            placeholder="请选择你要共享到的团队空间"
            :loading="loadingSpaces"
            size="large"
            style="width: 100%"
            :options="spaceOptions"
          >
          </a-select>
        </div>

        <!-- 前置条件 -->
        <div v-if="!prerequisiteMet" class="prerequisite-banner">
          <ExclamationCircleFilled class="prerequisite-icon" />
          <div class="prerequisite-text">
            <strong>跨空间共享前置条件</strong>
            <span>该资源需先在编辑页<em>将可见性设为「公开分享」</em>并通过审核，才能在公共广场展示及跨空间共享</span>
          </div>
        </div>

        <!-- 关键警告 -->
        <div class="warning-box">
          <div class="warning-header">
            <ExclamationCircleFilled class="warning-icon" />
            <span>提交前请确认</span>
          </div>
          <ul class="warning-list">
            <li>
              <strong>需要审批</strong> — 共享申请提交后，需由<em>目标空间管理员审核</em>，通过后资源才会在目标空间中可见
            </li>
            <li>
              <strong>内容合规</strong> — 请确保共享内容符合目标空间的规范要求，不传播违规、侵权或不当内容
            </li>
            <li>
              <strong>不可撤回</strong> — 审核期间你可在「我的申请」中撤回，审核通过后不可撤销共享
            </li>
            <li>
              <strong>不支持协同编辑</strong> — 共享到团队空间的私人资源归属权仍在原私人空间，团队空间内不支持多人协同编辑；如需多人协同编辑请直接上传到团队空间
            </li>
          </ul>
        </div>

        <!-- 底部操作 -->
        <div class="share-actions">
          <a-button size="large" @click="handleCancel" :disabled="submitting">取消</a-button>
          <a-button
            v-if="prerequisiteMet"
            type="primary"
            size="large"
            :loading="submitting"
            :disabled="!selectedSpaceId"
            @click="handleSubmit"
          >
            <template #icon><SendOutlined /></template>
            确认共享，提交审核
          </a-button>
          <a-tooltip v-else title="该资源尚未公开分享并通过审核，无法发起跨空间共享">
            <a-button type="primary" danger size="large" disabled>
              <template #icon><ExclamationCircleFilled /></template>
              请先完成公开分享审核
            </a-button>
          </a-tooltip>
        </div>
      </div>
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { message } from 'ant-design-vue'
import { SendOutlined, ExclamationCircleFilled } from '@ant-design/icons-vue'
import { listMyTeamSpace } from '@/api/spaceUserController'
import { crossSpaceShare } from '@/api/adminWorkflowController'
import { SPACE_TYPE_ENUM } from '@/constants/space'

interface SpaceOption {
  label: string
  value: number
}

const props = defineProps<{
  visible: boolean
  bizType: string
  bizId?: number
  sourceSpaceId?: number
  resourceTitle?: string
  /** 资源可见性（用于跨空间共享前置校验） */
  visibility?: string
  /** 资源审核状态：1=PASS（用于跨空间共享前置校验） */
  reviewStatus?: number
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'submitted'): void
}>()

const selectedSpaceId = ref<number>()
const submitting = ref(false)
const loadingSpaces = ref(false)
const teamSpaces = ref<{ id: number; spaceName: string; spaceType: number }[]>([])

const spaceOptions = computed<SpaceOption[]>(() =>
  teamSpaces.value
    .filter((s) => s.spaceType === SPACE_TYPE_ENUM.TEAM)
    .map((s) => ({ label: s.spaceName, value: s.id })),
)

/** 跨空间共享前置条件：资源需已公开分享（visibility=shared）且审核通过（reviewStatus=1=PASS） */
const prerequisiteMet = computed(() => {
  return props.visibility === 'shared' && props.reviewStatus === 1
})

const fetchSpaces = async () => {
  loadingSpaces.value = true
  try {
    const res = await listMyTeamSpace()
    if (res.data.code === 0 && res.data.data) {
      teamSpaces.value = (res.data.data as any[]).map((item) => ({
        id: item.spaceId ?? item.id,
        spaceName: item.spaceName ?? item.space?.spaceName ?? '未知空间',
        spaceType: item.spaceType ?? item.space?.spaceType ?? SPACE_TYPE_ENUM.PRIVATE,
      }))
    }
  } catch (e: any) {
    message.error('获取团队空间列表失败：' + (e.message || '网络错误'))
  } finally {
    loadingSpaces.value = false
  }
}

watch(
  () => props.visible,
  (v) => {
    if (v) {
      selectedSpaceId.value = undefined
      fetchSpaces()
    }
  },
)

const handleCancel = () => {
  if (submitting.value) return
  emit('close')
}

const handleSubmit = async () => {
  if (!selectedSpaceId.value || !props.bizId || !props.sourceSpaceId) {
    message.warning('请选择目标空间')
    return
  }
  submitting.value = true
  try {
    const res = await crossSpaceShare({
      sourceBizType: props.bizType,
      sourceBizId: props.bizId,
      sourceSpaceId: props.sourceSpaceId,
      targetSpaceId: selectedSpaceId.value,
    })
    if (res.data.code === 0) {
      message.success('共享申请已提交，请等待目标空间管理员审批')
      emit('submitted')
      emit('close')
    } else {
      message.error(res.data.message || '提交失败')
    }
  } catch (e: any) {
    message.error('提交失败：' + (e.message || '网络错误'))
  } finally {
    submitting.value = false
  }
}
</script>

<style>
/* 全局：全屏遮罩 + 模糊 */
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

.space-select-area {
  margin-top: 28px;
}

.select-label {
  display: block;
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--az-text-secondary);
}

.prerequisite-banner {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  margin-top: 24px;
  padding: 14px 18px;
  border-radius: 14px;
  background: rgba(255, 77, 79, 0.08);
  border: 1px solid rgba(255, 77, 79, 0.3);
}

.prerequisite-icon {
  font-size: 18px;
  color: #ff4d4f;
  flex-shrink: 0;
  margin-top: 2px;
}

.prerequisite-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.prerequisite-text strong {
  font-size: 14px;
  font-weight: 700;
  color: #cf1322;
}

.prerequisite-text span {
  font-size: 12px;
  color: #a8071a;
  line-height: 1.6;
}

.prerequisite-text em {
  font-style: normal;
  font-weight: 600;
  color: #cf1322;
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