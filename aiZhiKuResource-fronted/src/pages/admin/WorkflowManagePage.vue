<template>
  <div id="workflowManagePage" class="az-page">
    <a-flex justify="space-between" align="center">
      <h2>工作流审批</h2>
    </a-flex>

    <!-- 状态统计 -->
    <div class="stats-bar">
      <div class="stat-item pending">
        <span class="stat-num">{{ stats.pending }}</span>
        <span class="stat-text">待审批</span>
      </div>
      <div class="stat-item approved">
        <span class="stat-num">{{ stats.approved }}</span>
        <span class="stat-text">已通过</span>
      </div>
      <div class="stat-item rejected">
        <span class="stat-num">{{ stats.rejected }}</span>
        <span class="stat-text">已拒绝</span>
      </div>
      <div class="stat-item canceled">
        <span class="stat-num">{{ stats.canceled }}</span>
        <span class="stat-text">已取消</span>
      </div>
    </div>

    <!-- 三个 Tab -->
    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange" class="main-tabs">
      <a-tab-pane key="pending" tab="待审批" />
      <a-tab-pane key="all" tab="全部记录" />
      <a-tab-pane key="approvals" tab="审批记录明细" />
    </a-tabs>

    <!-- Tab 1 & 2：实例列表（共用组件） -->
    <template v-if="activeTab !== 'approvals'">
      <WorkflowInstanceTable
        :key="activeTab"
        scope="admin"
        :default-status="activeTab === 'pending' ? WF_STATUS_ENUM.PENDING : undefined"
        :initial-target-type="routeQueryTargetType"
        :initial-target-id="routeQueryTargetId"
        @changed="fetchStats"
      />
    </template>

    <!-- Tab 3：审批记录明细 -->
    <template v-else>
      <!-- 搜索表单 -->
      <a-form
        layout="inline"
        :model="approvalSearchForm"
        @finish="doApprovalSearch"
        class="search-form"
      >
        <a-form-item label="实例ID">
          <a-input
            v-model:value="approvalSearchForm.instanceId"
            placeholder="实例ID"
            allow-clear
            style="width: 120px"
            type="number"
          />
        </a-form-item>
        <a-form-item label="步骤">
          <a-input
            v-model:value="approvalSearchForm.step"
            placeholder="步骤序号"
            allow-clear
            style="width: 100px"
            type="number"
          />
        </a-form-item>
        <a-form-item label="审批人类型">
          <a-select
            v-model:value="approvalSearchForm.approverType"
            placeholder="全部"
            allow-clear
            style="min-width: 130px"
          >
            <a-select-option
              v-for="(label, value) in WF_APPROVER_TYPE_MAP"
              :key="value"
              :value="value"
            >{{ label }}</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="动作">
          <a-select
            v-model:value="approvalSearchForm.action"
            placeholder="全部"
            allow-clear
            style="min-width: 100px"
          >
            <a-select-option value="approve">通过</a-select-option>
            <a-select-option value="reject">拒绝</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="模糊搜索">
          <a-input
            v-model:value="approvalSearchForm.searchText"
            placeholder="步骤名 / 审批意见 / AI审核内容"
            allow-clear
            style="width: 220px"
          />
        </a-form-item>
        <a-form-item label="时间范围">
          <a-range-picker
            v-model:value="approvalTimeRange"
            format="YYYY-MM-DD"
            :placeholder="['开始日期', '结束日期']"
            @change="onApprovalTimeChange"
            style="min-width: 220px"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
        </a-form-item>
      </a-form>

      <!-- 审批记录表格 -->
      <a-table
        :columns="approvalColumns"
        :data-source="approvalDataList"
        :pagination="approvalPagination"
        :loading="approvalLoading"
        :scroll="{ x: 'max-content' }"
        @change="handleApprovalTableChange"
        row-key="id"
      >
        <template #bodyCell="{ column, record }">
          <!-- 所属实例 -->
          <template v-if="column.dataIndex === 'instance'">
            <a-button
              type="link"
              size="small"
              @click="openInstanceDetail(record.instanceId)"
            >
              查看 #{{ record.instanceId }}
            </a-button>
          </template>

          <!-- 审批人 -->
          <template v-if="column.dataIndex === 'approver'">
            <div class="applicant-cell">
              <a-avatar :src="record.approver?.userAvatar" size="small" />
              <span>{{ record.approver?.userName || '未知用户' }}</span>
            </div>
          </template>

          <!-- 审批人类型 -->
          <template v-if="column.dataIndex === 'approverTypeText'">
            <a-tag
              v-if="record.approverTypeText"
              :color="record.approverTypeText === WF_APPROVER_TYPE_MAP[WF_APPROVER_TYPE_ENUM.SYSTEM_ADMIN] ? 'red' : 'blue'"
            >
              {{ record.approverTypeText }}
            </a-tag>
            <span v-else>{{ record.approverTypeText }}</span>
          </template>

          <!-- 动作 -->
          <template v-if="column.dataIndex === 'action'">
            <span
              :style="{ color: WF_ACTION_COLOR_MAP[record.action || ''] || 'inherit', fontWeight: 600 }"
            >
              {{ record.actionText || WF_ACTION_MAP[record.action || ''] || record.action }}
            </span>
          </template>

          <!-- 意见 -->
          <template v-if="column.dataIndex === 'comment'">
            <a-typography-paragraph
              v-if="record.comment"
              :ellipsis="{ rows: 2, expandable: true }"
              style="margin: 0; max-width: 260px"
            >
              {{ record.comment }}
            </a-typography-paragraph>
            <span v-else style="color: var(--az-text-tertiary); font-style: italic">未填写意见</span>
          </template>

          <!-- 时间 -->
          <template v-if="column.dataIndex === 'createTime'">
            {{ formatTime(record.createTime) }}
          </template>

        </template>
      </a-table>
    </template>

    <!-- 实例详情 Drawer（审批记录明细中查看） -->
    <WorkflowDetailDrawer
      :visible="detailVisible"
      :instance-id="detailInstanceId"
      viewer-role="systemAdmin"
      @close="detailVisible = false"
      @refreshed="handleRefreshed"
    />
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { workflowApprovalPage, getWorkflowStats } from '@/api/adminWorkflowController'
import { WF_ACTION_COLOR_MAP, WF_ACTION_MAP, WF_APPROVER_TYPE_MAP, WF_APPROVER_TYPE_ENUM, WF_STATUS_ENUM } from '@/constants/workflow'
import { RESOURCE_TYPE } from '@/constants/resource'
import WorkflowInstanceTable from '@/components/workflow/WorkflowInstanceTable.vue'
import WorkflowDetailDrawer from '@/components/workflow/WorkflowDetailDrawer.vue'
import dayjs from 'dayjs'

// 读取 URL query 参数（从资源管理页"去审批"跳转时带入）
const route = useRoute()
const routeQueryTargetType = ref<string | undefined>(undefined)
const routeQueryTargetId = ref<number | undefined>(undefined)

onMounted(() => {
  fetchStats()
  const tt = route.query.targetType
  const tid = route.query.targetId
  if (tt && typeof tt === 'string' && [RESOURCE_TYPE.PICTURE, RESOURCE_TYPE.DOCUMENT, RESOURCE_TYPE.VIDEO].includes(tt)) {
    routeQueryTargetType.value = tt
  }
  if (tid && typeof tid === 'string' && tid) {
    routeQueryTargetId.value = Number(tid)
  }
})

// 统计
const stats = reactive({ pending: 0, approved: 0, rejected: 0, canceled: 0 })

const fetchStats = async () => {
  try {
    const res = await getWorkflowStats()
    if (res.data.code === 0 && res.data.data) {
      Object.assign(stats, res.data.data)
    }
  } catch {
    // ignore
  }
}

// Tab
const activeTab = ref('pending')

// 审批记录搜索
const approvalSearchForm = reactive({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  instanceId: undefined as number | undefined,
  step: undefined as number | undefined,
  approverType: undefined as string | undefined,
  action: undefined as string | undefined,
  startTime: undefined as string | undefined,
  endTime: undefined as string | undefined,
  searchText: undefined as string | undefined,
})

const approvalTimeRange = ref<[string, string] | null>(null)
const approvalDataList = ref<API.WorkflowApprovalVO[]>([])
const approvalLoading = ref(false)
const approvalTotal = ref(0)

const approvalPagination = computed(() => ({
  current: approvalSearchForm.current,
  pageSize: approvalSearchForm.pageSize,
  total: approvalTotal.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const approvalColumns = [
  { title: '所属实例', dataIndex: 'instance', key: 'instance', width: 120 },
  { title: '步骤', dataIndex: 'step', key: 'step', width: 60 },
  { title: '步骤名称', dataIndex: 'stepName', key: 'stepName', width: 160 },
  { title: '审批人', dataIndex: 'approver', key: 'approver', width: 140 },
  { title: '审批人类型', dataIndex: 'approverTypeText', key: 'approverTypeText', width: 140 },
  { title: '动作', dataIndex: 'action', key: 'action', width: 80 },
  { title: '意见', dataIndex: 'comment', key: 'comment', width: 200 },
  { title: '创建时间', dataIndex: 'createTime', key: 'createTime', width: 160 },
]

// 详情 Drawer
const detailVisible = ref(false)
const detailInstanceId = ref<number>()

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// Tab 切换
const handleTabChange = (key: string) => {
  if (key === 'approvals') {
    fetchApprovalRecords()
  }
}

// 加载审批记录
const fetchApprovalRecords = async () => {
  approvalLoading.value = true
  try {
    const res = await workflowApprovalPage({
      request: {
        current: approvalSearchForm.current,
        pageSize: approvalSearchForm.pageSize,
        sortField: approvalSearchForm.sortField,
        sortOrder: approvalSearchForm.sortOrder,
        instanceId: approvalSearchForm.instanceId,
        step: approvalSearchForm.step,
        approverType: approvalSearchForm.approverType,
        action: approvalSearchForm.action,
        startTime: approvalSearchForm.startTime,
        endTime: approvalSearchForm.endTime,
        searchText: approvalSearchForm.searchText,
      },
    })
    if (res.data.code === 0 && res.data.data) {
      approvalDataList.value = res.data.data.records ?? []
      approvalTotal.value = res.data.data.total ?? 0
    } else {
      message.error('获取审批记录失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    approvalLoading.value = false
  }
}

const doApprovalSearch = () => {
  approvalSearchForm.current = 1
  fetchApprovalRecords()
}

const handleApprovalTableChange = (pag: { current: number; pageSize: number }) => {
  approvalSearchForm.current = pag.current
  approvalSearchForm.pageSize = pag.pageSize
  fetchApprovalRecords()
}

const onApprovalTimeChange = (_: any, dateStrings: [string, string]) => {
  approvalSearchForm.startTime = dateStrings[0] ? dateStrings[0] + ' 00:00:00' : undefined
  approvalSearchForm.endTime = dateStrings[1] ? dateStrings[1] + ' 23:59:59' : undefined
}

const openInstanceDetail = (instanceId?: number) => {
  if (!instanceId) return
  detailInstanceId.value = instanceId
  detailVisible.value = true
}

const handleRefreshed = () => {
  // 审批记录详情页刷新无意义，主要是列表页刷新
}
</script>

<style scoped>
#workflowManagePage {
  padding-bottom: 24px;
}

.stats-bar {
  display: flex;
  gap: 32px;
  padding: 16px 24px;
  margin-bottom: 18px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
}

.stat-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
}

.stat-item.pending .stat-num { color: #fa8c16; }
.stat-item.approved .stat-num { color: var(--az-accent-strong); }
.stat-item.rejected .stat-num { color: var(--az-error, #ff4d4f); }
.stat-item.canceled .stat-num { color: var(--az-text-tertiary); }

.stat-num {
  font-size: 28px;
  font-weight: 800;
  letter-spacing: -0.03em;
  line-height: 1;
}

.stat-text {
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

.search-form {
  padding: 16px;
  margin-bottom: 16px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  flex-wrap: wrap;
  gap: 8px 0;
}

.applicant-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--az-text-primary);
}
</style>
