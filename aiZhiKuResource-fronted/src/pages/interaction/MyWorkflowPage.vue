<template>
  <div id="myWorkflowPage" class="az-page account-records">
    <header class="records-heading">
      <h1>我的审批申请</h1>
      <span class="records-count">{{ total }} 条</span>
    </header>
    <div class="records-filters">
      <a-select
        v-model:value="searchParams.queryType"
        :options="statusOptions"
        aria-label="审批状态"
        placeholder="全部审批状态"
        allow-clear
        @change="doSearch"
      />
      <a-select
        v-model:value="searchParams.bizType"
        :options="RESOURCE_TYPE_OPTIONS"
        aria-label="资源类型"
        placeholder="全部资源类型"
        allow-clear
        @change="doSearch"
      />
    </div>
    <a-table
      class="records-table workflow-table"
      size="small"
      row-key="id"
      :columns="columns"
      :data-source="dataList"
      :loading="loading"
      :pagination="pagination"
      :show-header="!!dataList.length"
      :scroll="dataList.length ? { x: 725 } : undefined"
      @change="onPageChange"
    >
      <template #emptyText><p class="records-empty">{{ loading ? '加载中…' : emptyDescription }}</p></template>
      <template #bodyCell="{ column, record }">
        <div v-if="column.key === 'resource'" class="workflow-resource">
          <img
            v-if="isBrowserLoadableUrl(record.resourceThumbnail)"
            :src="record.resourceThumbnail"
            alt=""
            loading="lazy"
            @error="onCoverError"
          />
          <div class="workflow-resource-text">
            <strong>{{ record.resourceTitle || '资源已删除' }}</strong>
            <span>{{ RESOURCE_TYPE_LABEL[record.bizType ?? ''] ?? record.bizType }}</span>
          </div>
        </div>
        <template v-else-if="column.key === 'status'">
          <WorkflowStatusTag :status="record.status || ''" />
          <span v-if="record.status === 'pending' && record.currentStepName" class="workflow-step">
            {{ record.currentStepName }}
          </span>
        </template>
        <span v-else-if="column.key === 'createdAt'" :title="record.createTime">{{ formatTime(record.createTime) }}</span>
        <div v-else-if="column.key === 'actions'" class="records-row-actions">
          <a-button type="link" size="small" @click="openDetail(record)">查看</a-button>
          <a-popconfirm
            v-if="record.status === 'pending'"
            title="撤回后，资源将恢复到提交申请前的可见性。确定撤回？"
            ok-text="确定撤回"
            cancel-text="取消"
            @confirm="handleRevoke(record)"
          >
            <a-button type="link" size="small" danger>撤回</a-button>
          </a-popconfirm>
        </div>
      </template>
    </a-table>

    <WorkflowDetailDrawer
      :visible="detailVisible"
      :instance-id="detailInstanceId"
      viewer-role="applicant"
      @close="detailVisible = false"
      @refreshed="fetchData"
    />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, computed } from 'vue'
import { message } from 'ant-design-vue'
import type { TablePaginationConfig } from 'ant-design-vue'
import { listForApplicant, cancelPendingWorkflow } from '@/api/workflowController'
import { WF_MY_TABS } from '@/constants/workflow'
import { RESOURCE_TYPE_LABEL, RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
import { isBrowserLoadableUrl } from '@/utils/documentCover'
import WorkflowStatusTag from '@/components/workflow/WorkflowStatusTag.vue'
import WorkflowDetailDrawer from '@/components/workflow/WorkflowDetailDrawer.vue'
import defaultLogo from '@/assets/logo.png'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const statusOptions = WF_MY_TABS.filter((tab) => !!tab.key)
  .map((tab) => ({ label: tab.label, value: tab.key }))
const columns = [
  { title: '资源', key: 'resource', width: 260 },
  { title: '审批状态', key: 'status', width: 180 },
  { title: '申请时间', key: 'createdAt', width: 145 },
  { title: '操作', key: 'actions', width: 140 },
]

// 状态
const loading = ref(false)
const dataList = ref<API.WorkflowInstanceVO[]>([])
const total = ref(0)

const searchParams = reactive<API.WorkflowMyListRequest>({
  current: 1,
  pageSize: 12,
  queryType: undefined,
  bizType: undefined,
})

const pagination = computed(() => ({
  current: searchParams.current,
  pageSize: searchParams.pageSize,
  total: total.value,
  size: 'small' as const,
  showSizeChanger: true,
}))

// 详情 Drawer
const detailVisible = ref(false)
const detailInstanceId = ref<number>()

// 空状态文案
const emptyDescription = computed(() => {
  const map: Record<string, string> = {
    '': '你还没有提交过审核申请',
    pending: '暂无待审核的申请',
    approved: '暂无已通过的申请',
    rejected: '暂无已拒绝的申请',
    canceled: '暂无已取消的申请',
  }
  return map[searchParams.queryType ?? ''] || '暂无记录'
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

const onCoverError = (e: Event) => {
  const img = e.target as HTMLImageElement
  if (!img) return
  img.onerror = null
  img.src = defaultLogo
}

// 数据加载
let latestRequest = 0
const fetchData = async () => {
  const request = ++latestRequest
  loading.value = true
  try {
    const res = await listForApplicant({ ...searchParams })
    if (request !== latestRequest) return
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取申请列表失败：' + res.data.message)
    }
  } catch (e: any) {
    if (request !== latestRequest) return
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const onPageChange = ({ current, pageSize }: TablePaginationConfig) => {
  searchParams.current = current ?? 1
  searchParams.pageSize = pageSize ?? 12
  fetchData()
}

// 详情
const openDetail = (item: API.WorkflowInstanceVO) => {
  detailInstanceId.value = item.id
  detailVisible.value = true
}

// 撤回
const handleRevoke = async (item: API.WorkflowInstanceVO) => {
  if (!item.bizType || !item.bizId) return
  try {
    const res = await cancelPendingWorkflow({
      bizType: item.bizType,
      bizId: item.bizId,
    })
    if (res.data.code === 0) {
      message.success('已撤回申请')
      fetchData()
    } else {
      message.error('撤回失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('撤回失败：' + (e.message || '网络错误'))
  }
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped src="@/styles/account-records.css"></style>

<style scoped>
.workflow-resource {
  display: flex;
  align-items: center;
  gap: 8px;
}

.workflow-resource img {
  width: 36px;
  height: 36px;
  border-radius: 6px;
  object-fit: cover;
}

.workflow-resource-text {
  display: grid;
  min-width: 0;
  overflow-wrap: anywhere;
}

.workflow-resource-text span,
.workflow-step {
  color: var(--az-text-secondary);
  font-size: 12px;
}
</style>
