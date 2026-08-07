<template>
  <div id="myViolationPage" class="az-page">
    <h2>我的违规内容</h2>
    <p class="page-desc">上传的资源被内容安全审核（IMS）判定违规的记录。资源已标记"审核不通过"，公共图库不对外展示；如属误判可申请人工复核，管理员处理后结果会在此展示。</p>

    <!-- 筛选栏：资源类型 + 复核申请状态 -->
    <section class="filter-bar az-glass">
      <a-form layout="inline" @finish="fetchData">
        <a-form-item label="资源类型">
          <a-select
            v-model:value="filters.targetType"
            placeholder="全部类型"
            allow-clear
            style="min-width: 130px"
            :options="RESOURCE_TYPE_OPTIONS"
          />
        </a-form-item>
        <a-form-item label="复核状态">
          <a-select
            v-model:value="filters.appealStatus"
            placeholder="全部"
            allow-clear
            style="min-width: 130px"
            :options="APPEAL_STATUS_OPTIONS"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">筛选</a-button>
        </a-form-item>
      </a-form>
    </section>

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
        <!-- 资源：缩略图 + 标题（违规内容识别） -->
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
      :confirm-loading="appealSubmitting"
      @ok="submitAppeal"
      @cancel="closeAppealModal"
    >
      <p class="appeal-modal-tip">
        如认为 IMS/AI 判定有误，可申请人工复核。提交后管理员会重新审核该资源，结果将通过微信通知。
      </p>
      <a-form layout="vertical">
        <a-form-item label="违规资源" required>
          <span>{{ appealTarget?.resourceTitle || '未知资源' }}</span>
        </a-form-item>
        <a-form-item label="申请理由" required :validate-status="reasonError ? 'error' : undefined" :help="reasonError">
          <a-textarea
            v-model:value="appealReason"
            :rows="4"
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
  showTotal: (t: number) => `共 ${t} 条`,
}))

const tableColumns = [
  { title: '资源', dataIndex: 'resource', key: 'resource', width: 260 },
  { title: '违规标签', dataIndex: 'riskLabels', key: 'riskLabels', width: 160 },
  { title: '子标签', dataIndex: 'subLabel', key: 'subLabel', width: 130 },
  { title: '置信度', dataIndex: 'score', key: 'score', width: 90 },
  { title: '处置', dataIndex: 'handledAction', key: 'handledAction', width: 110 },
  { title: '处置时间', dataIndex: 'handledAt', key: 'handledAt', width: 160 },
  { title: '复核状态', dataIndex: 'appealStatus', key: 'appealStatus', width: 120 },
  { title: '操作', dataIndex: 'action', key: 'action', width: 120 },
]

const formatTime = (time?: string) => {
  if (!time) return '-'
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ── 数据加载（后端强制 userId = 当前登录用户，只能看自己的）──
const fetchData = async () => {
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
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取违规记录失败：' + res.data.message)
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

<style scoped>
#myViolationPage {
  padding-bottom: 24px;
}

.page-desc {
  margin: 8px 0 20px;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.filter-bar {
  padding: 14px 16px;
  border-radius: 16px;
  margin-bottom: 16px;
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

.appeal-modal-tip {
  margin: 0 0 12px;
  color: var(--az-text-secondary);
  line-height: 1.7;
  font-size: 13px;
}
</style>
