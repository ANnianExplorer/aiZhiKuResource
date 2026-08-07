<template>
  <div class="wf-instance-table">
    <!-- 搜索表单 -->
    <a-form
      layout="inline"
      :model="searchForm"
      @finish="doSearch"
      class="search-form"
    >
      <a-form-item label="状态">
        <a-select
          v-model:value="searchForm.status"
          placeholder="全部"
          allow-clear
          style="min-width: 120px"
          :options="statusOptions"
        />
      </a-form-item>

      <a-form-item label="资源类型">
        <a-select
          v-model:value="searchForm.targetType"
          placeholder="全部"
          allow-clear
          style="min-width: 100px"
          :options="RESOURCE_TYPE_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="关键词" v-if="false">
        <a-input
          v-model:value="searchForm.searchText"
          placeholder="搜索（功能建设中）"
          allow-clear
          style="width: 180px"
        />
      </a-form-item>

      <a-form-item label="时间范围">
        <a-range-picker
          v-model:value="timeRange"
          format="YYYY-MM-DD"
          :placeholder="['开始日期', '结束日期']"
          @change="onTimeRangeChange"
          style="min-width: 220px"
        />
      </a-form-item>

      <!-- 空间范围（仅系统管理员） -->
      <a-form-item v-if="scope === 'admin'" label="空间范围">
        <a-select
          v-model:value="searchForm.spaceScope"
          placeholder="不限"
          allow-clear
          style="min-width: 120px"
          :options="WF_SPACE_SCOPE_OPTIONS"
        />
      </a-form-item>

      <!-- 申请人筛选（仅系统管理员） -->
      <a-form-item v-if="scope === 'admin'" label="申请人ID">
        <a-input
          v-model:value="searchForm.applicantId"
          placeholder="用户ID"
          allow-clear
          style="width: 120px"
          type="number"
        />
      </a-form-item>

      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
      </a-form-item>
    </a-form>

    <!-- 表格 -->
    <a-table
      :columns="tableColumns"
      :data-source="dataList"
      :pagination="pagination"
      :loading="loading"
      :scroll="{ x: 'max-content' }"
      @change="handleTableChange"
      row-key="id"
    >
      <template #bodyCell="{ column, record }">
        <!-- 资源列 -->
        <template v-if="column.dataIndex === 'resource'">
          <div class="resource-cell" @click="openDetail(record)">
            <div class="resource-cell-thumb">
              <img
                v-if="record.resourceThumbnail && isBrowserLoadableUrl(record.resourceThumbnail)"
                :src="record.resourceThumbnail"
                :alt="record.resourceTitle || '封面'"
              />
              <FileOutlined v-else class="thumb-icon" />
            </div>
            <div class="resource-cell-info">
              <span class="resource-cell-title">{{ record.resourceTitle || '资源已删除' }}</span>
              <a-tag size="small" style="margin-top: 2px">
                {{ WF_BIZ_TYPE_MAP[record.bizType || ''] || record.bizType }}
              </a-tag>
            </div>
          </div>
        </template>

        <!-- 申请人 -->
        <template v-if="column.dataIndex === 'applicant'">
          <div class="applicant-cell">
            <a-avatar :src="record.applicant?.userAvatar" size="small" />
            <span>{{ record.applicant?.userName || '未知用户' }}</span>
          </div>
        </template>

        <!-- 所属空间 -->
        <template v-if="column.dataIndex === 'spaceName'">
          <a-tag v-if="record.spaceName" color="blue">{{ record.spaceName }}</a-tag>
          <a-tag v-else color="default">公共库</a-tag>
        </template>

        <!-- 状态 -->
        <template v-if="column.dataIndex === 'status'">
          <WorkflowStatusTag :status="record.status || ''" />
        </template>

        <!-- AI 预审（仅系统管理员——AI 预审信息权限门控；悬停弹出详情卡片 + 点击跳转 AI 审核记录页） -->
        <template v-if="column.dataIndex === 'aiVerdict'">
          <a-tooltip
            v-if="record.aiVerdict"
            placement="top"
            :mouse-enter-delay="0.15"
            overlay-class-name="ai-verdict-tooltip"
          >
            <template #title>
              <div class="ai-verdict-tip">
                <div class="tip-head">
                  <span class="tip-head-title">AI 预审</span>
                  <a-tag :color="wfAiVerdictTagType(record.aiVerdict)" size="small">
                    {{ WF_AI_VERDICT_MAP[record.aiVerdict] || record.aiVerdict }}
                  </a-tag>
                </div>
                <div v-if="record.aiSuggestion" class="tip-row">
                  <span class="tip-label">建议</span>
                  <span class="tip-value tip-value-blue">{{ record.aiSuggestion }}</span>
                </div>
                <div v-if="record.aiAvgConfidence != null" class="tip-row">
                  <span class="tip-label">置信度</span>
                  <span class="tip-value tip-value-purple">{{ record.aiAvgConfidence }}</span>
                </div>
                <div v-if="record.aiAuditSummary" class="tip-summary">{{ record.aiAuditSummary }}</div>
                <div class="tip-footer" @click="goAiAuditRecord(record)">查看审核记录 →</div>
              </div>
            </template>
            <a-tag
              :color="wfAiVerdictTagType(record.aiVerdict)"
              size="small"
              class="ai-verdict-tag"
              @click="goAiAuditRecord(record)"
            >
              {{ WF_AI_VERDICT_MAP[record.aiVerdict] || record.aiVerdict }}
            </a-tag>
          </a-tooltip>
          <a-tooltip v-else placement="top" :mouse-enter-delay="0.15" title="该实例未触发 AI 审核（跨空间共享场景属预期）">
            <a-tag size="small" color="default">未 AI 审核</a-tag>
          </a-tooltip>
        </template>

        <!-- 当前步骤 -->
        <template v-if="column.dataIndex === 'currentStepName'">
          <!-- pending：正常显示当前待审步骤 -->
          <span v-if="record.status === WF_STATUS_ENUM.PENDING && record.currentStepName">
            {{ record.currentStepName }}
          </span>
          <!-- 非 pending：弱化显示最后步骤名（后端按 currentStep 保留的最后序号解析） -->
          <span v-else-if="record.currentStepName" class="last-step" :title="`最后步骤：${record.currentStepName}`">
            {{ record.currentStepName }}
          </span>
          <span v-else>-</span>
        </template>

        <!-- 申请时间 -->
        <template v-if="column.dataIndex === 'createTime'">
          {{ formatTime(record.createTime) }}
        </template>

        <!-- 更新时间 -->
        <template v-if="column.dataIndex === 'updateTime'">
          {{ formatTime(record.updateTime) }}
        </template>

        <!-- 操作列 -->
        <template v-if="column.dataIndex === 'actions'">
          <a-space>
            <a-button type="link" size="small" @click="openDetail(record)">查看详情</a-button>

            <!-- 行内快速审批（仅 pending 状态 + 审批角色） -->
            <template v-if="record.status === WF_STATUS_ENUM.PENDING && canApprove">
              <a-button type="link" size="small" style="color: var(--az-accent-strong)" @click="handleQuickApprove(record, true)">
                通过
              </a-button>
              <a-button type="link" size="small" danger @click="handleQuickApprove(record, false)">
                拒绝
              </a-button>
            </template>

            <!-- 系统管理员强制取消 -->
            <a-popconfirm
              v-if="scope === 'admin' && record.status === WF_STATUS_ENUM.PENDING"
              title="确定强制取消该申请？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="handleForceCancel(record)"
            >
              <a-button type="link" size="small" danger>强制取消</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 审批弹窗（行内快速审批复用） -->
    <WorkflowApproveModal
      :visible="quickApproveVisible"
      :is-approve="quickApproveIsApprove"
      :step-name="quickApproveTarget?.currentStepName"
      @submit="handleQuickApproveSubmit"
      @cancel="quickApproveVisible = false"
    />

    <!-- 详情 Drawer -->
    <WorkflowDetailDrawer
      :visible="detailVisible"
      :instance-id="detailInstanceId"
      :viewer-role="scope === 'admin' ? 'systemAdmin' : 'spaceAdmin'"
      @close="detailVisible = false"
      @refreshed="handleRefreshed"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { FileOutlined } from '@ant-design/icons-vue'
import { listWorkflowInstances, approve, cancelPendingWorkflow1 as cancelForceWorkflow } from '@/api/adminWorkflowController'
import { WF_STATUS_MAP, WF_SPACE_SCOPE_OPTIONS, WF_STATUS_ENUM, WF_AI_VERDICT_MAP, wfAiVerdictTagType } from '@/constants/workflow'
import { RESOURCE_TYPE, RESOURCE_TYPE_LABEL, RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
import { isBrowserLoadableUrl } from '@/utils/documentCover'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import WorkflowStatusTag from './WorkflowStatusTag.vue'
import WorkflowApproveModal from './WorkflowApproveModal.vue'
import WorkflowDetailDrawer from './WorkflowDetailDrawer.vue'
import dayjs from 'dayjs'

const WF_BIZ_TYPE_MAP: Record<string, string> = {
  [RESOURCE_TYPE.PICTURE]: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.PICTURE],
  [RESOURCE_TYPE.DOCUMENT]: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.DOCUMENT],
  [RESOURCE_TYPE.VIDEO]: RESOURCE_TYPE_LABEL[RESOURCE_TYPE.VIDEO],
}

const emit = defineEmits<{
  (e: 'changed'): void
}>()

const props = defineProps<{
  scope: 'space' | 'admin'
  spaceId?: number
  defaultStatus?: string
  initialTargetType?: string
  initialTargetId?: number
}>()

const loginUserStore = useLoginUserStore()
const router = useRouter()

// AI 预审列点击 → 跳转 AI 审核记录页并按资源预筛（记录页 onMounted 读 query 参数）
const goAiAuditRecord = (record: API.WorkflowInstanceVO) => {
  if (!record.bizType || !record.bizId) return
  router.push({
    path: '/admin/aiAuditRecord',
    query: { targetType: record.bizType, targetId: String(record.bizId) },
  })
}

// 搜索表单
const initialStatus = props.defaultStatus
const searchForm = reactive<API.WorkflowInstanceQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  status: initialStatus,
  targetType: props.initialTargetType || undefined,
  targetId: props.initialTargetId || undefined,
})

const timeRange = ref<[string, string] | null>(null)

const statusOptions = [
  { label: '全部', value: undefined },
  ...Object.keys(WF_STATUS_MAP).map((key) => ({
    label: WF_STATUS_MAP[key],
    value: key,
  })),
]

// 数据
const dataList = ref<API.WorkflowInstanceVO[]>([])
const loading = ref(false)
const total = ref(0)

const canApprove = computed(() => {
  // 宽松策略：只要 scope 不是 applicant 就展示按钮
  // 实际权限由后端 validateApprover 校验
  return true
})

const pagination = computed(() => ({
  current: searchForm.current ?? 1,
  pageSize: searchForm.pageSize ?? 10,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

// 表格列
const tableColumns = computed(() => {
  const cols = [
    { title: '资源', dataIndex: 'resource', key: 'resource', width: 260 },
    { title: '申请人', dataIndex: 'applicant', key: 'applicant', width: 120 },
  ]
  if (props.scope === 'admin') {
    cols.push({ title: '所属空间', dataIndex: 'spaceName', key: 'spaceName', width: 140 })
  }
  cols.push(
    { title: '当前状态', dataIndex: 'status', key: 'status', width: 100 },
    // AI 预审列：仅系统管理员（scope=admin）可见——AI 预审信息权限门控（决策 2026-08-06）
    ...(props.scope === 'admin' ? [{ title: 'AI 预审', dataIndex: 'aiVerdict', key: 'aiVerdict', width: 110 }] : []),
    { title: '当前步骤', dataIndex: 'currentStepName', key: 'currentStepName', width: 150 },
    { title: '申请时间', dataIndex: 'createTime', key: 'createTime', width: 140 },
    { title: '更新时间', dataIndex: 'updateTime', key: 'updateTime', width: 140 },
    { title: '操作', dataIndex: 'actions', key: 'actions', width: 240, fixed: 'right' },
  )
  return cols
})

// 详情 Drawer
const detailVisible = ref(false)
const detailInstanceId = ref<number>()

// 快速审批弹窗
const quickApproveVisible = ref(false)
const quickApproveIsApprove = ref(true)
const quickApproveTarget = ref<API.WorkflowInstanceVO | null>(null)

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// 数据加载
const fetchData = async () => {
  loading.value = true
  try {
    const params: API.WorkflowInstanceQueryRequest = {
      ...searchForm,
      spaceId: props.spaceId,
    }
    const res = await listWorkflowInstances(params)
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取列表失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  searchForm.current = 1
  fetchData()
}

const handleTableChange = (pag: { current: number; pageSize: number }) => {
  searchForm.current = pag.current
  searchForm.pageSize = pag.pageSize
  fetchData()
}

const onTimeRangeChange = (_: any, dateStrings: [string, string]) => {
  searchForm.startTime = dateStrings[0] ? dateStrings[0] + ' 00:00:00' : undefined
  searchForm.endTime = dateStrings[1] ? dateStrings[1] + ' 23:59:59' : undefined
}

// 详情
const openDetail = (record: API.WorkflowInstanceVO) => {
  detailInstanceId.value = record.id
  detailVisible.value = true
}

const handleRefreshed = () => {
  fetchData()
}

// 行内快速审批
const handleQuickApprove = (record: API.WorkflowInstanceVO, isApprove: boolean) => {
  quickApproveTarget.value = record
  quickApproveIsApprove.value = isApprove
  quickApproveVisible.value = true
}

const handleQuickApproveSubmit = async (payload: { comment: string }) => {
  if (!quickApproveTarget.value?.id) return
  try {
    const res = await approve({
      instanceId: quickApproveTarget.value.id,
      approved: quickApproveIsApprove.value,
      comment: payload.comment || undefined,
    })
    if (res.data.code === 0) {
      message.success(quickApproveIsApprove.value ? '已通过' : '已拒绝')
      quickApproveVisible.value = false
      fetchData()
      emit('changed')
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  }
}

// 强制取消
const handleForceCancel = async (record: API.WorkflowInstanceVO) => {
  if (!record.bizType || !record.bizId) return
  try {
    const res = await cancelForceWorkflow({
      bizType: record.bizType,
      bizId: record.bizId,
      reason: '',
    })
    if (res.data.code === 0) {
      message.success('已强制取消')
      fetchData()
      emit('changed')
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  }
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
.wf-instance-table {
  min-height: 400px;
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

.resource-cell {
  display: flex;
  align-items: center;
  gap: 10px;
  cursor: pointer;
}

.resource-cell-thumb {
  width: 44px;
  height: 44px;
  border-radius: 8px;
  overflow: hidden;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.04);
}

.resource-cell-thumb img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.thumb-icon {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  color: var(--az-text-tertiary);
}

.resource-cell-info {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.resource-cell-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--az-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.applicant-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--az-text-primary);
}

/* 已完成实例的最后步骤名（弱化，悬停 title 提示） */
.last-step {
  font-size: 12px;
  color: var(--az-text-tertiary);
}
</style>

<!-- AI 预审列悬停弹出：tooltip 内容 teleport 到 body，scoped 样式不生效，需全局（非 scoped）样式 -->
<style>
/* 卡片：白底主题风格（替换 antd 默认黑底），带边框阴影圆角 */
.ai-verdict-tooltip .ant-tooltip-inner {
  max-width: 380px;
  background: #ffffff;
  border-radius: 12px;
  padding: 12px 14px;
  border: 1px solid rgba(95, 127, 109, 0.18);
  box-shadow: 0 10px 30px rgba(30, 45, 38, 0.18);
  color: var(--az-text-primary);
}

/* 箭头与卡片同色（antd 5：--antd-arrow-background-color 变量 + ::before 兜底） */
.ai-verdict-tooltip .ant-tooltip-arrow {
  --antd-arrow-background-color: #ffffff;
}
.ai-verdict-tooltip .ant-tooltip-arrow::before {
  background: #ffffff !important;
}

.ai-verdict-tooltip .ai-verdict-tip {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

/* 头部：标题 + 裁决标签 */
.ai-verdict-tooltip .tip-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 6px;
  border-bottom: 1px solid rgba(95, 127, 109, 0.14);
}
.ai-verdict-tooltip .tip-head-title {
  font-size: 12px;
  font-weight: 700;
  color: var(--az-text-secondary);
  letter-spacing: 0.08em;
}
.ai-verdict-tooltip .tip-head .ant-tag {
  margin: 0;
}

.ai-verdict-tooltip .tip-row {
  display: flex;
  align-items: baseline;
  gap: 8px;
  font-size: 12.5px;
  line-height: 1.6;
}
.ai-verdict-tooltip .tip-label {
  flex-shrink: 0;
  font-size: 11.5px;
  color: var(--az-text-tertiary);
  letter-spacing: 0.04em;
}
.ai-verdict-tooltip .tip-value-blue {
  color: #1677ff;
}
.ai-verdict-tooltip .tip-value-purple {
  color: #722ed1;
  font-weight: 600;
}

/* 摘要：浅绿底块 + 滚动 */
.ai-verdict-tooltip .tip-summary {
  padding: 8px 10px;
  background: rgba(95, 127, 109, 0.08);
  border-radius: 8px;
  border: 1px solid rgba(95, 127, 109, 0.14);
  font-size: 12px;
  line-height: 1.65;
  color: var(--az-text-secondary);
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 150px;
  overflow: auto;
}

/* 尾部：跳转链接 */
.ai-verdict-tooltip .tip-footer {
  padding-top: 8px;
  border-top: 1px dashed rgba(95, 127, 109, 0.25);
  font-size: 12px;
  font-weight: 600;
  color: var(--az-accent-strong);
  text-align: right;
  cursor: pointer;
}
.ai-verdict-tooltip .tip-footer:hover {
  text-decoration: underline;
}

/* 列表内裁决标签可点击跳转 */
.ai-verdict-tag {
  cursor: pointer;
  transition: opacity 0.15s;
}
.ai-verdict-tag:hover {
  opacity: 0.75;
}
</style>
