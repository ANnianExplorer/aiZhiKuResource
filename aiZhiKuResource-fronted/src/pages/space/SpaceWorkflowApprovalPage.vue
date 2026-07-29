<template>
  <div id="spaceWorkflowApprovalPage" class="az-page">
    <!-- 顶部：返回 + 空间名 + 标题 -->
    <section class="page-heading az-glass">
      <div class="heading-top">
        <a-button
          shape="round"
          :href="`/space/${spaceId}`"
          class="back-btn"
        >
          <template #icon><LeftOutlined /></template>
          返回空间
        </a-button>
      </div>
      <div class="heading-left">
        <h2>审批中心</h2>
        <p class="heading-desc">管理本空间内资源的审核申请</p>
      </div>
      <div class="heading-stats">
        <div class="stat-item pending">
          <span class="stat-number">{{ stats.pending }}</span>
          <span class="stat-label">待审批</span>
        </div>
        <div class="stat-item approved">
          <span class="stat-number">{{ stats.approved }}</span>
          <span class="stat-label">已通过</span>
        </div>
        <div class="stat-item rejected">
          <span class="stat-number">{{ stats.rejected }}</span>
          <span class="stat-label">已拒绝</span>
        </div>
        <div class="stat-item canceled">
          <span class="stat-number">{{ stats.canceled }}</span>
          <span class="stat-label">已取消</span>
        </div>
      </div>
    </section>

    <!-- Tab：待审批 / 全部记录 -->
    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange" class="main-tabs">
      <a-tab-pane key="pending" tab="待审批" />
      <a-tab-pane key="all" tab="全部记录" />
    </a-tabs>

    <!-- 表格 -->
    <WorkflowInstanceTable
      :key="tableKey"
      scope="space"
      :space-id="spaceId"
      :default-status="activeTab === 'pending' ? WF_STATUS_ENUM.PENDING : undefined"
      ref="tableRef"
      @changed="fetchStats"
    />

    <!-- 无权限拦截 -->
    <a-modal
      :open="noAccess"
      title="无权限"
      :footer="null"
      :closable="false"
      :mask-closable="false"
    >
      <a-result
        status="403"
        title="你不是该空间的管理员"
        sub-title="只有空间管理员可以访问审批中心"
      >
        <template #extra>
          <a-button type="primary" :href="`/space/${spaceId}`">返回空间</a-button>
        </template>
      </a-result>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { LeftOutlined } from '@ant-design/icons-vue'
import { getSpaceVoById } from '@/api/spaceController'
import { getWorkflowStats } from '@/api/adminWorkflowController'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { hasSpacePermission } from '@/utils/spacePermission'
import { WF_STATUS_ENUM } from '@/constants/workflow'
import WorkflowInstanceTable from '@/components/workflow/WorkflowInstanceTable.vue'

const props = defineProps<{
  id: number | string
}>()

const router = useRouter()
const spaceId = ref(props.id)
const activeTab = ref('pending')
const stats = reactive({ pending: 0, approved: 0, rejected: 0, canceled: 0 })
const noAccess = ref(false)
const tableKey = ref(0)

// 权限检查
const checkAccess = async () => {
  try {
    const res = await getSpaceVoById({ id: props.id as unknown as number })
    if (res.data.code === 0 && res.data.data) {
      const space = res.data.data
      const permissionList = space.permissionList ?? []
      if (!hasSpacePermission(permissionList, SPACE_PERMISSION_ENUM.SPACE_USER_MANAGE)) {
        noAccess.value = true
        return
      }
    } else {
      noAccess.value = true
    }
  } catch {
    noAccess.value = true
  }
}

// 获取各状态统计
const fetchStats = async () => {
  try {
    const res = await getWorkflowStats({ spaceId: props.id })
    if (res.data.code === 0 && res.data.data) {
      Object.assign(stats, res.data.data)
    }
  } catch {
    // ignore
  }
}

const handleTabChange = (key: string) => {
  activeTab.value = key
  tableKey.value++ // 强制刷新表格组件
}

onMounted(async () => {
  await checkAccess()
  if (!noAccess.value) {
    fetchStats()
  }
})
</script>

<style scoped>
#spaceWorkflowApprovalPage {
  padding-bottom: 44px;
}

.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  margin-bottom: 18px;
  padding: 22px 24px;
  border-radius: var(--az-radius-xl);
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease;
}

.page-heading:hover {
  transform: translateY(-4px);
  box-shadow: var(--az-shadow-float);
}

.heading-top {
  width: 100%;
}

.back-btn {
  border: 1px solid var(--az-border-subtle);
}

.heading-left h2 {
  margin: 0;
  color: var(--az-text-primary);
  font-size: 26px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.heading-desc {
  margin: 6px 0 0;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.heading-stats {
  display: flex;
  gap: 28px;
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.stat-item.pending .stat-number { color: #fa8c16; }
.stat-item.approved .stat-number { color: var(--az-accent-strong); }
.stat-item.rejected .stat-number { color: var(--az-error, #ff4d4f); }
.stat-item.canceled .stat-number { color: var(--az-text-tertiary); }

.stat-number {
  font-size: 32px;
  font-weight: 800;
  letter-spacing: -0.04em;
  line-height: 1;
}

.stat-label {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.main-tabs {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}

@media (max-width: 640px) {
  .page-heading {
    flex-direction: column;
    align-items: flex-start;
  }
}
</style>
