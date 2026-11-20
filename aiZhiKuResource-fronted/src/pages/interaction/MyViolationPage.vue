<template>
  <div id="myViolationPage" class="az-page account-records">
    <header class="records-heading">
      <h1>我的违规内容</h1>
      <span class="records-count">{{ total }} 条</span>
    </header>
    <p class="records-note">如认为审核判定有误，可在对应记录中申请人工复核。</p>
    <div class="records-filters">
      <a-select
        v-model:value="filters.targetType"
        aria-label="资源类型"
        placeholder="全部资源类型"
        allow-clear
        :options="RESOURCE_TYPE_OPTIONS"
        @change="doSearch"
      />
      <a-select
        v-model:value="filters.appealStatus"
        aria-label="复核状态"
        placeholder="全部复核状态"
        allow-clear
        :options="APPEAL_STATUS_OPTIONS"
        @change="doSearch"
      />
    </div>

    <a-table
      class="records-table"
      size="small"
      :columns="tableColumns"
      :data-source="dataList"
      :pagination="pagination"
      :loading="loading"
      :show-header="!!dataList.length"
      :scroll="dataList.length ? { x: 960 } : undefined"
      @change="handleTableChange"
      row-key="id"
    >
      <template #emptyText><p class="records-empty">{{ loading ? '加载中…' : '暂无符合条件的违规记录' }}</p></template>
      <template #bodyCell="{ column, record }">
        <!-- 资源：缩略图 + 标题（违规内容识别） -->
        <template v-if="column.dataIndex === 'resource'">
          <div class="resource-cell">
            <img
              v-if="isBrowserLoadableUrl(record.resourceThumbnail)"
              :src="record.resourceThumbnail"
              class="resource-thumb"
              alt=""
              loading="lazy"
            />
            <span v-else class="resource-thumb placeholder">{{ RESOURCE_TYPE_LABEL[record.targetType || ''] || '?' }}</span>
            <div class="resource-meta">
              <span class="resource-title">{{ record.resourceTitle || '未知资源' }}</span>
              <span class="resource-sub">#{{ record.targetId }}</span>
            </div>
          </div>
        </template>

        <!-- 违规标签 -->
        <template v-if="column.dataIndex === 'riskLabels'">
          <a-space v-if="record.riskLabels?.length" wrap size="4">
            <a-tag v-for="(label, i) in record.riskLabels" :key="i" color="red" size="small">{{ label }}</a-tag>
          </a-space>
          <span v-else>-</span>
        </template>

        <!-- 子标签 -->
        <template v-if="column.dataIndex === 'subLabel'">
          <span v-if="record.subLabel" :title="`IMS 子标签：${record.subLabel}`">{{ record.subLabel }}</span>
          <span v-else>-</span>
        </template>

        <!-- 置信度 -->
        <template v-if="column.dataIndex === 'score'">
          <span v-if="record.score != null">{{ (record.score * 100).toFixed(1) }}%</span>
          <span v-else>-</span>
        </template>

        <!-- 处置动作 -->
        <template v-if="column.dataIndex === 'handledAction'">
          <a-tag size="small" color="orange">
            {{ HANDLED_ACTION_MAP[record.handledAction || ''] || record.handledAction }}
          </a-tag>
        </template>

        <!-- 处置时间 -->
        <template v-if="column.dataIndex === 'handledAt'">
          {{ formatTime(record.handledAt) }}
        </template>

        <!-- 复核状态：取最新申请（null = 从未申请）；驳回原因 tooltip 展示 -->
        <template v-if="column.dataIndex === 'appealStatus'">
          <template v-if="record.appealStatus">
            <a-tooltip v-if="record.appealStatus === APPEAL_STATUS_ENUM.REJECTED && record.appealRemark">
              <template #title>驳回原因：{{ record.appealRemark }}</template>
              <a-tag size="small" :color="APPEAL_STATUS_COLOR[record.appealStatus]">
                {{ APPEAL_STATUS_MAP[record.appealStatus] || record.appealStatus }}
              </a-tag>
            </a-tooltip>
            <a-tag v-else size="small" :color="APPEAL_STATUS_COLOR[record.appealStatus]">
              {{ APPEAL_STATUS_MAP[record.appealStatus] || record.appealStatus }}
            </a-tag>
          </template>
          <span v-else>-</span>
        </template>

        <!-- 操作：申请复核（从未申请 / 被驳回后可再次申请；复核中 / 已恢复不可再申请） -->
        <template v-if="column.dataIndex === 'action'">
          <template v-if="record.appealStatus === APPEAL_STATUS_ENUM.PENDING">
            <a-tag size="small" color="processing">复核中</a-tag>
          </template>
          <template v-else-if="record.restored || record.appealStatus === APPEAL_STATUS_ENUM.APPROVED">
            <a-tag size="small" color="success">已恢复</a-tag>
          </template>
          <a-button
            v-else
            type="link"
            size="small"
            @click="openAppealModal(record)"
          >
            申请复核
          </a-button>
        </template>
      </template>
    </a-table>

    <!-- 申请复核弹窗 -->
    <a-modal
      v-model:open="appealModalVisible"
      title="申请人工复核"
      :width="440"
      ok-text="提交申请"
      :confirm-loading="appealSubmitting"
      @ok="submitAppeal"
      @cancel="closeAppealModal"
    >
      <p class="appeal-modal-tip">
        复核资源 <strong>{{ appealTarget?.resourceTitle || '未知资源' }}</strong>
      </p>
      <a-form layout="vertical" class="appeal-form">
        <a-form-item label="申请理由" required :validate-status="reasonError ? 'error' : undefined" :help="reasonError">
          <a-textarea
            v-model:value="appealReason"
            :rows="3"
            :maxlength="500"
            placeholder="请描述你认为误判的原因（必填，≤500 字）"
            show-count
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import type { TablePaginationConfig } from 'ant-design-vue'
import { isBrowserLoadableUrl } from '@/utils/documentCover'
import { myPage, appeal } from '@/api/contentViolationLogController'
import { RESOURCE_TYPE_LABEL, RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
import { APPEAL_STATUS_ENUM, APPEAL_STATUS_MAP, APPEAL_STATUS_OPTIONS, APPEAL_STATUS_COLOR } from '@/constants/contentViolation'
import dayjs from 'dayjs'

// ── 常量（对齐后端：ContentViolationActionEnum）──
const HANDLED_ACTION_MAP: Record<string, string> = {
  reject_mark: '审核不通过',
  soft_delete: '软删下架',
  quarantine: '隔离',
  notify_only: '仅通知',
}

// ── 筛选 ──
const filters = reactive<{ targetType?: string; appealStatus?: string }>({
  targetType: undefined,
  appealStatus: undefined,
})

const dataList = ref<API.ContentViolationLogVO[]>([])
const loading = ref(false)
const total = ref(0)
const current = ref(1)
const pageSize = ref(10)

const pagination = computed(() => ({
  current: current.value,
  pageSize: pageSize.value,
  total: total.value,
  showSizeChanger: true,
  size: 'small' as const,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const tableColumns = [
  { title: '资源', dataIndex: 'resource', key: 'resource', width: 220 },
  { title: '违规标签', dataIndex: 'riskLabels', key: 'riskLabels', width: 90 },
  { title: '子标签', dataIndex: 'subLabel', key: 'subLabel', width: 90 },
  { title: '置信度', dataIndex: 'score', key: 'score', width: 75 },
  { title: '处置', dataIndex: 'handledAction', key: 'handledAction', width: 90 },
  { title: '处置时间', dataIndex: 'handledAt', key: 'handledAt', width: 90 },
  { title: '复核状态', dataIndex: 'appealStatus', key: 'appealStatus', width: 95 },
  { title: '操作', dataIndex: 'action', key: 'action', width: 95 },
]

const formatTime = (time?: string) => {
  if (!time) return '-'
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ── 数据加载（后端强制 userId = 当前登录用户，只能看自己的）──
let latestRequest = 0
const fetchData = async () => {
  const request = ++latestRequest
  loading.value = true
  try {
    const res = await myPage({
      current: current.value,
      pageSize: pageSize.value,
      sortField: 'createTime',
      sortOrder: 'descend',
      targetType: filters.targetType,
      appealStatus: filters.appealStatus,
    })
    if (request !== latestRequest) return
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取违规记录失败：' + res.data.message)
    }
  } catch (e: any) {
    if (request !== latestRequest) return
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

const doSearch = () => {
  current.value = 1
  fetchData()
}

const handleTableChange = (pag: TablePaginationConfig) => {
  current.value = pag.current ?? 1
  pageSize.value = pag.pageSize ?? 10
  fetchData()
}

// ── 申请复核 ──
const appealModalVisible = ref(false)
const appealSubmitting = ref(false)
const appealTarget = ref<API.ContentViolationLogVO>()
const appealReason = ref('')
const reasonError = ref('')

const openAppealModal = (record: API.ContentViolationLogVO) => {
  appealTarget.value = record
  appealReason.value = ''
  reasonError.value = ''
  appealModalVisible.value = true
}

const closeAppealModal = () => {
  appealModalVisible.value = false
  appealTarget.value = undefined
}

const submitAppeal = async () => {
  const target = appealTarget.value
  // ⚠️ violationLogId 必传：申请精确关联到具体违规日志（同资源多次违规时不匹配错）
  if (!target?.targetType || !target.targetId || !target.id) return
  const reason = appealReason.value.trim()
  if (!reason) {
    reasonError.value = '请填写申请理由'
    return
  }
  appealSubmitting.value = true
  try {
    const res = await appeal({
      targetType: target.targetType,
      targetId: target.targetId,
      violationLogId: target.id,
      reason,
    })
    if (res.data.code === 0) {
      message.success('复核申请已提交，请等待管理员处理')
      appealModalVisible.value = false
      appealTarget.value = undefined
      fetchData()
    } else {
      message.error('提交失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    appealSubmitting.value = false
  }
}

onMounted(fetchData)
</script>

<style scoped src="@/styles/account-records.css">.appeal-form :deep(.ant-form-item) {
  margin-bottom: 8px;
}
</style>

<style scoped>
.resource-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.resource-thumb {
  width: 34px;
  height: 34px;
  border-radius: 6px;
  object-fit: cover;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.05);
}

.resource-thumb.placeholder {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  font-weight: 700;
  color: var(--az-text-tertiary);
}

.resource-meta {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.resource-title {
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.resource-sub {
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.appeal-modal-tip {
  margin: 0 0 12px;
  color: var(--az-text-secondary);
  line-height: 1.7;
  font-size: 13px;
}
.appeal-form :deep(.ant-form-item) {
  margin-bottom: 8px;
}
</style>
