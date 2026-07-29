<template>
  <a-drawer
    :open="visible"
    :title="null"
    placement="right"
    :width="640"
    @close="handleClose"
    :destroy-on-close="true"
  >
    <template v-if="instance">
      <!-- 顶部资源信息条 -->
      <div class="drawer-resource-bar">
        <div class="resource-thumb" @click="goToResource">
          <img
            v-if="instance.resourceThumbnail && isBrowserLoadableUrl(instance.resourceThumbnail)"
            :src="instance.resourceThumbnail"
            :alt="instance.resourceTitle || '资源封面'"
          />
          <div v-else class="thumb-placeholder">
            <FileOutlined />
          </div>
        </div>
        <div class="resource-info">
          <a
            v-if="instance.resourceTitle"
            class="resource-title"
            @click.prevent="goToResource"
          >
            {{ instance.resourceTitle }}
          </a>
          <span v-else class="resource-title deleted">资源已删除</span>
          <!-- 申请人行 -->
          <div class="resource-applicant">
            <a-avatar
              v-if="instance.applicant?.userAvatar"
              :src="instance.applicant.userAvatar"
              :size="20"
            />
            <UserOutlined v-else class="applicant-icon" />
            <span class="applicant-name">{{ instance.applicant?.userName || '未知用户' }}</span>
          </div>
          <!-- 时间 + 空间行 -->
          <div class="resource-meta">
            <span>{{ formatTime(instance.createTime) }}</span>
            <span v-if="instance.spaceName">· {{ instance.spaceName }}</span>
            <span v-else>· 公共库</span>
          </div>
        </div>
      </div>

      <!-- 状态标签 -->
      <div class="drawer-status-bar">
        <WorkflowStatusTag :status="instance.status || ''" />
        <span v-if="instance.status === WF_STATUS_ENUM.PENDING && instance.currentStepName" class="current-step-hint">
          {{ instance.currentStepName }}
        </span>
      </div>

      <!-- Tabs：审批进度 / 审批历史 -->
      <a-tabs v-model:activeKey="activeTab" class="drawer-tabs">
        <a-tab-pane key="progress" tab="审批进度">
          <WorkflowStepTimeline :instance="instance" />
        </a-tab-pane>
        <a-tab-pane key="history" tab="审批历史">
          <WorkflowApprovalHistoryList :records="instance.approvalRecords || []" />
        </a-tab-pane>
      </a-tabs>
    </template>

    <a-spin v-else :spinning="loading" tip="加载中..." />

    <!-- 底部操作区 -->
    <template #footer>
      <div class="drawer-footer">
        <!-- 申请人本人 + pending → 撤回 -->
        <a-popconfirm
          v-if="isApplicant && instance?.status === 'pending'"
          title="确定撤回该申请吗？撤回后资源将恢复到申请前的可见性"
          ok-text="确定撤回"
          cancel-text="取消"
          @confirm="handleRevoke"
        >
          <a-button danger>撤回申请</a-button>
        </a-popconfirm>

        <!-- 审批人 + pending → 通过/拒绝（需二次确认） -->
        <template v-if="canApprove && instance?.status === 'pending'">
          <a-popconfirm
            title="确定通过该申请？"
            ok-text="确定"
            cancel-text="取消"
            @confirm="openApproveModal(true)"
          >
            <a-button type="primary">通过</a-button>
          </a-popconfirm>
          <a-popconfirm
            title="确定拒绝该申请？"
            ok-text="确定拒绝"
            cancel-text="取消"
            @confirm="openApproveModal(false)"
          >
            <a-button danger>拒绝</a-button>
          </a-popconfirm>
        </template>

        <!-- 系统管理员 + pending → 强制取消 -->
        <a-popconfirm
          v-if="viewerRole === 'systemAdmin' && instance?.status === 'pending'"
          title="确定强制取消该申请吗？"
          ok-text="确定取消"
          cancel-text="返回"
          @confirm="handleForceCancel"
        >
          <a-button danger type="dashed">强制取消</a-button>
        </a-popconfirm>
      </div>
    </template>

    <!-- 审批弹窗 -->
    <WorkflowApproveModal
      :visible="approveModalVisible"
      :is-approve="approveModalIsApprove"
      :step-name="instance?.currentStepName"
      @submit="handleApproveSubmit"
      @cancel="approveModalVisible = false"
    />
  </a-drawer>
</template>

<script setup lang="ts">
import { ref, computed, watch } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { FileOutlined, UserOutlined } from '@ant-design/icons-vue'
import { getWorkflowInstanceById } from '@/api/workflowController'
import { getWorkflowInstanceById1 as getWorkflowInstanceByIdAdmin } from '@/api/adminWorkflowController'
import { cancelPendingWorkflow } from '@/api/workflowController'
import { approve, cancelPendingWorkflow1 as cancelForceWorkflow } from '@/api/adminWorkflowController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { WF_BIZ_TYPE_ROUTE_PREFIX, WF_STATUS_ENUM } from '@/constants/workflow'
import { isBrowserLoadableUrl } from '@/utils/documentCover'
import WorkflowStatusTag from './WorkflowStatusTag.vue'
import WorkflowStepTimeline from './WorkflowStepTimeline.vue'
import WorkflowApprovalHistoryList from './WorkflowApprovalHistoryList.vue'
import WorkflowApproveModal from './WorkflowApproveModal.vue'
import dayjs from 'dayjs'

const props = defineProps<{
  visible: boolean
  instanceId?: number
  viewerRole: 'applicant' | 'spaceAdmin' | 'systemAdmin'
}>()

const emit = defineEmits<{
  (e: 'close'): void
  (e: 'refreshed'): void
}>()

const router = useRouter()
const loginUserStore = useLoginUserStore()
const instance = ref<API.WorkflowInstanceVO | null>(null)
const loading = ref(false)
const activeTab = ref('progress')

// 审批弹窗
const approveModalVisible = ref(false)
const approveModalIsApprove = ref(true)

const isApplicant = computed(() => {
  if (!instance.value) return false
  return loginUserStore.loginUser?.id === instance.value.applicantId
})

const canApprove = computed(() => {
  // 宽松策略：只要 role 是审批方 + status=pending 就展示按钮
  // 实际权限由后端 validateApprover 校验
  return props.viewerRole === 'spaceAdmin' || props.viewerRole === 'systemAdmin'
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('MM-DD HH:mm')
}

const goToResource = () => {
  if (!instance.value?.bizType || !instance.value?.bizId) return
  if (!instance.value.resourceTitle) return // 资源已删除
  const prefix = WF_BIZ_TYPE_ROUTE_PREFIX[instance.value.bizType]
  if (prefix) {
    router.push(`${prefix}/${instance.value.bizId}`)
  }
}

const fetchDetail = async () => {
  if (!props.instanceId) return
  loading.value = true
  try {
    let res
    if (props.viewerRole === 'applicant') {
      res = await getWorkflowInstanceById({ id: props.instanceId })
    } else {
      res = await getWorkflowInstanceByIdAdmin({ id: props.instanceId })
    }
    if (res.data.code === 0 && res.data.data) {
      instance.value = res.data.data
    } else {
      if (res.data.code === 40101) {
        message.error('无权查看该申请')
        handleClose()
        return
      }
      message.error('获取详情失败：' + res.data.message)
    }
  } catch (e: any) {
    if (e?.response?.data?.code === 40101) {
      message.error('无权查看该申请')
      handleClose()
      return
    }
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const handleClose = () => {
  instance.value = null
  activeTab.value = 'progress'
  emit('close')
}

// 撤回
const handleRevoke = async () => {
  if (!instance.value?.bizType || !instance.value?.bizId) return
  try {
    const res = await cancelPendingWorkflow({
      bizType: instance.value.bizType,
      bizId: instance.value.bizId,
    })
    if (res.data.code === 0) {
      message.success('已撤回申请')
      emit('refreshed')
      handleClose()
    } else {
      message.error('撤回失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('撤回失败：' + (e.message || '网络错误'))
  }
}

// 通过/拒绝
const openApproveModal = (isApprove: boolean) => {
  approveModalIsApprove.value = isApprove
  approveModalVisible.value = true
}

const handleApproveSubmit = async (payload: { comment: string }) => {
  if (!instance.value?.id) return
  try {
    const res = await approve({
      instanceId: instance.value.id,
      approved: approveModalIsApprove.value,
      comment: payload.comment || undefined,
    })
    if (res.data.code === 0) {
      message.success(approveModalIsApprove.value ? '已通过' : '已拒绝')
      approveModalVisible.value = false
      emit('refreshed')
      // 重新加载详情，即时展示审批后的状态变化
      await fetchDetail()
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  }
}

// 强制取消（系统管理员）
const handleForceCancel = async () => {
  if (!instance.value?.bizType || !instance.value?.bizId) return
  try {
    const res = await cancelForceWorkflow({
      bizType: instance.value.bizType,
      bizId: instance.value.bizId,
      reason: '',
    })
    if (res.data.code === 0) {
      message.success('已强制取消')
      emit('refreshed')
      handleClose()
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  }
}

watch(
  () => [props.visible, props.instanceId],
  ([visible, id]) => {
    if (visible && id) {
      fetchDetail()
    }
  },
  { immediate: true },
)
</script>

<style scoped>
.drawer-resource-bar {
  display: flex;
  gap: 14px;
  padding: 8px 0 16px;
  border-bottom: 1px solid var(--az-border-subtle);
}

.resource-thumb {
  width: 72px;
  height: 72px;
  border-radius: 12px;
  overflow: hidden;
  flex-shrink: 0;
  cursor: pointer;
  background: rgba(0, 0, 0, 0.04);
}

.resource-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.thumb-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 24px;
  color: var(--az-text-tertiary);
}

.resource-info {
  flex: 1;
  min-width: 0;
}

.resource-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--az-text-primary);
  display: block;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.resource-title.deleted {
  color: var(--az-text-tertiary);
  cursor: default;
}

.resource-applicant {
  margin-top: 8px;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--az-text-secondary);
}

.applicant-icon {
  font-size: 14px;
  color: var(--az-text-tertiary);
}

.applicant-name {
  font-weight: 500;
}

.resource-meta {
  margin-top: 4px;
  font-size: 12px;
  color: var(--az-text-tertiary);
  line-height: 1.6;
}

.drawer-status-bar {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 16px 0 8px;
}

.current-step-hint {
  font-size: 13px;
  color: var(--az-text-secondary);
}

.drawer-tabs {
  margin-top: 4px;
}

.drawer-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}
</style>
