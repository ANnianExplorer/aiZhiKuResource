<template>
  <div id="contentViolationAppealManagePage" class="az-page">
    <h2>复核申请</h2>
    <p class="page-desc">用户对 IMS/AI 内容安全判定提交的复核申请。同意恢复将把资源重新上架（审核不通过 → 通过）；驳回需填写原因，会回显给用户。</p>

    <!-- 搜索表单（默认只看待处理，可切换全部/已处理） -->
    <a-form
      layout="inline"
      :model="searchForm"
      @finish="fetchData"
      class="search-form az-glass"
    >
      <a-form-item label="申请状态">
        <a-select
          v-model:value="searchForm.status"
          placeholder="全部"
          style="min-width: 120px"
          :options="APPEAL_STATUS_OPTIONS"
        />
      </a-form-item>
      <a-form-item label="资源类型">
        <a-select
          v-model:value="searchForm.targetType"
          placeholder="全部"
          allow-clear
          style="min-width: 110px"
          :options="RESOURCE_TYPE_OPTIONS"
        />
      </a-form-item>
      <a-form-item label="申请人 ID">
        <a-input
          v-model:value="searchForm.userId"
          placeholder="用户 ID"
          allow-clear
          style="width: 130px"
          type="number"
        />
      </a-form-item>
      <a-form-item label="资源 ID">
        <a-input
          v-model:value="searchForm.targetId"
          placeholder="资源 ID（精确匹配）"
          allow-clear
          style="width: 170px"
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
      </a-form-item>
      <a-form-item>
        <a-button @click="resetSearch">重置</a-button>
      </a-form-item>
    </a-form>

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
        <!-- 申请人 -->
        <template v-if="column.dataIndex === 'applicant'">
          <div class="cell-main">{{ record.userName || '未知用户' }}</div>
          <div class="cell-sub">#{{ record.userId }}</div>
        </template>

        <!-- 资源 -->
        <template v-if="column.dataIndex === 'resource'">
          <div class="resource-cell">
            <img
              v-if="record.resourceThumbnail"
              :src="record.resourceThumbnail"
              class="resource-thumb"
              alt=""
            />
            <span v-else class="resource-thumb placeholder">{{ RESOURCE_TYPE_LABEL[record.targetType || ''] || '?' }}</span>
            <div class="resource-meta">
              <span class="resource-title">{{ record.resourceTitle || '未知资源' }}</span>
              <span class="resource-sub">#{{ record.targetId }}</span>
            </div>
          </div>
        </template>

        <!-- 申请理由（tooltip 展示全文） -->
        <template v-if="column.dataIndex === 'reason'">
          <a-tooltip v-if="record.reason">
            <template #title>{{ record.reason }}</template>
            <span class="reason-text">{{ record.reason }}</span>
          </a-tooltip>
          <span v-else>-</span>
        </template>

        <!-- 违规详情：按 violationLogId 关联的判定依据（标签/置信度/子标签，零请求） -->
        <!-- 状态 -->
        <template v-if="column.dataIndex === 'status'">
          <a-tag size="small" :color="APPEAL_STATUS_COLOR[record.status]">
            {{ APPEAL_STATUS_MAP[record.status] || record.status }}
          </a-tag>
        </template>

        <!-- 申请时间 -->
        <template v-if="column.dataIndex === 'createTime'">
          {{ formatTime(record.createTime) }}
        </template>

        <!-- 处理备注（驳回原因，tooltip 全文） -->
        <template v-if="column.dataIndex === 'remark'">
          <a-tooltip v-if="record.remark">
            <template #title>{{ record.remark }}</template>
            <span class="reason-text">{{ record.remark }}</span>
          </a-tooltip>
          <span v-else>-</span>
        </template>

        <!-- 操作：详情（所有状态）+ 处理（仅待处理） -->
        <template v-if="column.dataIndex === 'action'">
          <a-button type="link" size="small" @click="openDetail(record)">详情</a-button>
          <template v-if="record.status === APPEAL_STATUS_ENUM.PENDING">
            <a-popconfirm
              title="确认同意恢复该资源？（审核不通过 → 通过，资源重新上架）"
              ok-text="确认恢复"
              cancel-text="取消"
              @confirm="handleApprove(record)"
            >
              <a-button type="link" size="small">同意恢复</a-button>
            </a-popconfirm>
            <a-button type="link" size="small" danger @click="openRejectModal(record)">驳回</a-button>
          </template>
        </template>
      </template>
    </a-table>

    <!-- 驳回弹窗：填写驳回原因（回显用户端） -->
    <a-modal
      v-model:open="rejectModalVisible"
      title="驳回复核申请"
      :confirm-loading="rejectSubmitting"
      @ok="submitReject"
      @cancel="closeRejectModal"
    >
      <p class="modal-tip">驳回后资源维持"审核不通过"状态，原因将回显给申请人（用户可再次申请复核）。</p>
      <a-form layout="vertical">
        <a-form-item label="驳回原因" required :validate-status="rejectRemarkError ? 'error' : undefined" :help="rejectRemarkError">
          <a-textarea
            v-model:value="rejectRemark"
            :rows="3"
            :maxlength="500"
            placeholder="请说明驳回原因（必填，≤500 字）"
            show-count
          />
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 违规日志详情抽屉：打开时按 logId 按需加载（不随列表全量填充） -->
    <a-drawer
      v-model:open="detailVisible"
      title="违规日志详情"
      :width="480"
      @close="closeDetail"
    >
      <a-spin :spinning="detailLoading">
        <template v-if="detailData">
          <!-- 资源大图 -->
          <div class="detail-cover">
            <img v-if="detailData.resourceThumbnail" :src="detailData.resourceThumbnail" alt="" />
            <span v-else class="detail-cover-placeholder">{{ RESOURCE_TYPE_LABEL[detailData.targetType || ''] || '?' }}</span>
          </div>
          <a-descriptions :column="1" bordered size="small" class="detail-desc">
            <a-descriptions-item label="资源标题">{{ detailData.resourceTitle || '未知资源' }}</a-descriptions-item>
            <a-descriptions-item label="资源 ID">
              #{{ detailData.targetId }}（{{ RESOURCE_TYPE_LABEL[detailData.targetType || ''] || detailData.targetType }}）
            </a-descriptions-item>
            <a-descriptions-item label="违规标签">
              <a-space v-if="detailData.riskLabels?.length" wrap size="4">
                <a-tag v-for="(label, i) in detailData.riskLabels" :key="i" color="red" size="small">{{ label }}</a-tag>
              </a-space>
              <span v-else>-</span>
            </a-descriptions-item>
            <a-descriptions-item label="IMS 子标签">{{ detailData.subLabel || '-' }}</a-descriptions-item>
            <a-descriptions-item label="置信度">
              {{ detailData.score != null ? (detailData.score * 100).toFixed(1) + '%' : '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="扫描类型">{{ detailData.scanType || '-' }}</a-descriptions-item>
            <a-descriptions-item label="处置动作">
              {{ HANDLED_ACTION_MAP[detailData.handledAction || ''] || detailData.handledAction || '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="处置时间">{{ formatTime(detailData.handledAt) }}</a-descriptions-item>
            <a-descriptions-item label="IMS requestId">{{ detailData.imsRequestId || '-' }}</a-descriptions-item>
          </a-descriptions>
        </template>
      </a-spin>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { appealPage, appealHandle, getViolationDetail } from '@/api/adminContentViolationController'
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

// ⚠️ 2026-08-07 用户要求：无默认筛选，默认展示全部状态
const searchForm = reactive<{
  status?: string
  targetType?: string
  userId?: string
  targetId?: string
}>({
  status: undefined,
  targetType: undefined,
  userId: undefined,
  targetId: undefined,
})

const dataList = ref<API.ContentViolationAppealVO[]>([])
const loading = ref(false)
const total = ref(0)
const current = ref(1)
const pageSize = ref(10)

const pagination = computed(() => ({
  current: current.value,
  pageSize: pageSize.value,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const tableColumns = [
  { title: '申请人', dataIndex: 'applicant', key: 'applicant', width: 150 },
  { title: '资源', dataIndex: 'resource', key: 'resource', width: 260 },
  { title: '申请理由', dataIndex: 'reason', key: 'reason', width: 220 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 110 },
  { title: '申请时间', dataIndex: 'createTime', key: 'createTime', width: 160 },
  { title: '处理备注', dataIndex: 'remark', key: 'remark', width: 160 },
  { title: '操作', dataIndex: 'action', key: 'action', width: 170 },
]

const formatTime = (time?: string) => {
  if (!time) return '-'
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ── 数据加载 ──
const fetchData = async () => {
  loading.value = true
  try {
    const res = await appealPage({
      current: current.value,
      pageSize: pageSize.value,
      sortField: 'createTime',
      sortOrder: 'descend',
      status: searchForm.status,
      targetType: searchForm.targetType,
      userId: searchForm.userId ? Number(searchForm.userId) : undefined,
      targetId: searchForm.targetId ? Number(searchForm.targetId) : undefined,
    })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取申请失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const handleTableChange = (pag: { current: number; pageSize: number }) => {
  current.value = pag.current
  pageSize.value = pag.pageSize
  fetchData()
}

const resetSearch = () => {
  searchForm.status = undefined
  searchForm.targetType = undefined
  searchForm.userId = undefined
  searchForm.targetId = undefined
  current.value = 1
  fetchData()
}

// ── 同意恢复 ──
// ── 违规日志详情抽屉（按需加载：打开时调 detail 接口单查，不随列表全量填充）──
const detailVisible = ref(false)
const detailLoading = ref(false)
const detailData = ref<API.ContentViolationLogVO>()

const openDetail = async (record: API.ContentViolationAppealVO) => {
  if (!record.violationLogId) {
    message.warning('该申请缺少违规日志关联')
    return
  }
  detailVisible.value = true
  detailLoading.value = true
  detailData.value = undefined
  try {
    const res = await getViolationDetail({ logId: record.violationLogId })
    if (res.data.code === 0 && res.data.data) {
      detailData.value = res.data.data
    } else {
      message.error('获取违规详情失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    detailLoading.value = false
  }
}

const closeDetail = () => {
  detailVisible.value = false
  detailData.value = undefined
}

const handleApprove = async (record: API.ContentViolationAppealVO) => {
  try {
    const res = await appealHandle({ appealId: record.id!, action: 'approve' })
    if (res.data.code === 0) {
      message.success('已同意恢复，资源已重新上架')
      fetchData()
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  }
}

// ── 驳回 ──
const rejectModalVisible = ref(false)
const rejectSubmitting = ref(false)
const rejectTarget = ref<API.ContentViolationAppealVO>()
const rejectRemark = ref('')
const rejectRemarkError = ref('')

const openRejectModal = (record: API.ContentViolationAppealVO) => {
  rejectTarget.value = record
  rejectRemark.value = ''
  rejectRemarkError.value = ''
  rejectModalVisible.value = true
}

const closeRejectModal = () => {
  rejectModalVisible.value = false
  rejectTarget.value = undefined
}

const submitReject = async () => {
  const target = rejectTarget.value
  if (!target?.id) return
  const remark = rejectRemark.value.trim()
  if (!remark) {
    rejectRemarkError.value = '请填写驳回原因'
    return
  }
  rejectSubmitting.value = true
  try {
    const res = await appealHandle({ appealId: target.id, action: 'reject', remark })
    if (res.data.code === 0) {
      message.success('已驳回，原因已回显给用户')
      rejectModalVisible.value = false
      rejectTarget.value = undefined
      fetchData()
    } else {
      message.error('操作失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    rejectSubmitting.value = false
  }
}

onMounted(fetchData)
</script>

<style scoped>
#contentViolationAppealManagePage {
  padding-bottom: 24px;
}

.page-desc {
  margin: 8px 0 20px;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.search-form {
  padding: 14px 16px;
  border-radius: 16px;
  margin-bottom: 16px;
}

.cell-main {
  font-weight: 600;
}

.cell-sub {
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.resource-cell {
  display: flex;
  align-items: center;
  gap: 10px;
}

.resource-thumb {
  width: 44px;
  height: 44px;
  border-radius: 10px;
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

.reason-text {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.detail-cover {
  margin-bottom: 16px;
  border-radius: 12px;
  overflow: hidden;
  background: rgba(0, 0, 0, 0.05);
  display: flex;
  align-items: center;
  justify-content: center;
}

.detail-cover img {
  width: 100%;
  max-height: 280px;
  object-fit: contain;
}

.detail-cover-placeholder {
  padding: 40px 0;
  font-weight: 700;
  color: var(--az-text-tertiary);
}

.detail-desc {
  margin-top: 4px;
}

.modal-tip {
  margin: 0 0 12px;
  color: var(--az-text-secondary);
  line-height: 1.7;
  font-size: 13px;
}
</style>
