<template>
  <div class="tag-table-wrapper">
    <!-- 搜索栏 -->
    <div class="search-bar">
      <a-form layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="关键词">
          <a-input
            v-model:value="searchParams.searchText"
            placeholder="名称/描述"
            allow-clear
            style="width: 180px"
          />
        </a-form-item>
        <a-form-item label="状态">
          <a-select
            v-model:value="searchParams.status"
            placeholder="全部"
            allow-clear
            style="width: 100px"
          >
            <a-select-option :value="1">启用</a-select-option>
            <a-select-option :value="0">禁用</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item>
          <a-space>
            <a-button type="primary" html-type="submit">搜索</a-button>
            <a-button @click="resetSearch">重置</a-button>
          </a-space>
        </a-form-item>
      </a-form>
    </div>

    <!-- 表格 -->
    <a-table
      :columns="activeColumns"
      :data-source="tableData"
      :pagination="pagination"
      :loading="tableLoading"
      row-key="id"
      :scroll="{ x: 'max-content' }"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <!-- 标签名称 -->
        <template v-if="column.dataIndex === 'name'">
          <a-space>
            <span class="color-dot" :style="{ backgroundColor: record.color || '#d9d9d9' }" />
            <span style="font-weight: 500">{{ record.name }}</span>
            <a-tag v-if="record.isOfficial" color="green" :bordered="false">官方</a-tag>
          </a-space>
        </template>

        <!-- 来源 -->
        <template v-else-if="column.dataIndex === 'source'">
          <a-tag :color="TAG_SOURCE_COLOR[record.source] ?? 'default'">
            {{ TAG_SOURCE_LABEL[record.source] ?? record.source }}
          </a-tag>
        </template>

        <!-- 资源数量：点击展示资源类型明细 -->
        <template v-else-if="column.dataIndex === 'resourceCount'">
          <a-popover trigger="click" placement="right">
            <template #title>
              <span>「{{ record.name }}」资源明细</span>
            </template>
            <template #content>
              <div class="resource-detail">
                <div class="resource-detail-row">
                  <span>图片</span>
                  <span class="count">{{ record.resourceCount ?? 0 }}</span>
                </div>
                <div class="resource-detail-row pending-row">
                  <span>文档</span>
                  <span class="pending">待接入</span>
                </div>
                <div class="resource-detail-row pending-row">
                  <span>视频</span>
                  <span class="pending">待接入</span>
                </div>
                <div class="resource-detail-divider" />
                <div class="resource-detail-row total-row">
                  <span>合计</span>
                  <span class="count">{{ record.resourceCount ?? 0 }}</span>
                </div>
              </div>
            </template>
            <a-badge
              :count="record.resourceCount ?? 0"
              show-zero
              :number-style="{ backgroundColor: record.resourceCount ? '#52c41a' : '#d9d9d9', cursor: 'pointer' }"
              :overflow-count="9999"
            />
          </a-popover>
        </template>

        <!-- 状态 -->
        <template v-else-if="column.dataIndex === 'status'">
          <a-switch
            :checked="record.status === 1"
            checked-children="启用"
            un-checked-children="停用"
            @change="(checked: boolean) => handleStatusChange(record, checked)"
          />
        </template>

        <!-- 创建者 -->
        <template v-else-if="column.dataIndex === 'creator'">
          <a-space v-if="record.creator">
            <a-avatar :src="record.creator.userAvatar" :size="20" />
            <span>{{ record.creator.userName }}</span>
          </a-space>
          <span v-else style="color: #999">-</span>
        </template>

        <!-- 创建时间 -->
        <template v-else-if="column.dataIndex === 'createTime'">
          {{ record.createTime ? dayjs(record.createTime).format('YYYY-MM-DD HH:mm') : '-' }}
        </template>

        <!-- 编辑时间 -->
        <template v-else-if="column.dataIndex === 'editTime'">
          {{ record.editTime ? dayjs(record.editTime).format('YYYY-MM-DD HH:mm') : '-' }}
        </template>

        <!-- 审核状态（非官方） -->
        <template v-else-if="column.dataIndex === 'reviewStatus'">
          <a-tag :color="TAG_REVIEW_STATUS_COLOR(record.status)">
            {{ TAG_REVIEW_STATUS_LABEL(record.status) }}
          </a-tag>
        </template>

        <!-- 操作列 -->
        <template v-else-if="column.key === 'action'">
          <a-space>
            <!-- 非官方：审核按钮 -->
            <template v-if="showReview">
              <a-button
                v-if="record.status === 0"
                type="link"
                size="small"
                style="color: #52c41a"
                @click="handleReview(record, 1)"
              >
                通过
              </a-button>
              <a-button
                v-if="record.status === 1"
                type="link"
                size="small"
                style="color: #faad14"
                @click="handleReview(record, 0)"
              >
                停用
              </a-button>
            </template>
            <a-button type="link" size="small" @click="emit('edit', record)">编辑</a-button>
            <a-popconfirm
              :title="`确认删除标签「${record.name}」？`"
              ok-text="删除"
              ok-type="danger"
              cancel-text="取消"
              @confirm="handleDelete(record)"
            >
              <a-button type="link" danger size="small">删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import dayjs from 'dayjs'
import { listTags1 as listTagAdminPage, updateTag, deleteTag, updateTagStatus } from '@/api/tagAdminController'
import type { TablePaginationConfig } from 'ant-design-vue/es/table/interface'
import {
  TAG_SOURCE_LABEL,
  TAG_SOURCE_COLOR,
  TAG_REVIEW_STATUS_LABEL,
  TAG_REVIEW_STATUS_COLOR,
} from '@/constants/tag'

const props = withDefaults(
  defineProps<{
    /** 1=官方, 0=非官方 */
    isOfficial: number
    /** 是否显示审核操作 */
    showReview?: boolean
  }>(),
  {
    showReview: false,
  },
)

const emit = defineEmits<{
  (e: 'edit', record: any): void
  (e: 'refresh'): void
}>()

// ========== 表格列 ==========
const baseColumns = [
  { title: '标签名称', dataIndex: 'name', width: 200 },
  { title: '来源', dataIndex: 'source', width: 100, align: 'center' as const },
  { title: '资源数', dataIndex: 'resourceCount', width: 100, align: 'center' as const },
  { title: '状态', dataIndex: 'status', width: 100, align: 'center' as const },
  { title: '创建者', dataIndex: 'creator', width: 140 },
  { title: '创建时间', dataIndex: 'createTime', width: 160 },
]

const reviewColumn = { title: '审核状态', dataIndex: 'reviewStatus', width: 110, align: 'center' as const }
const editTimeColumn = { title: '编辑时间', dataIndex: 'editTime', width: 160 }
const actionColumn = { title: '操作', key: 'action', width: 200, fixed: 'right' as const }

const activeColumns = computed(() => {
  const cols = [...baseColumns]
  if (props.showReview) cols.push(reviewColumn)
  cols.push(editTimeColumn, actionColumn)
  return cols
})

// ========== 搜索 ==========
const searchParams = reactive({
  searchText: '',
  status: undefined as number | undefined,
})
const activeSearchParams = reactive({
  searchText: '',
  status: undefined as number | undefined,
})

// ========== 数据 ==========
const tableLoading = ref(false)
const tableData = ref<any[]>([])
const pagination = reactive<TablePaginationConfig>({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showQuickJumper: true,
  pageSizeOptions: ['10', '20', '50'],
  showTotal: (total: number) => `共 ${total} 条`,
})

const fetchData = async () => {
  tableLoading.value = true
  try {
    const res = await listTagAdminPage({
      current: pagination.current as number,
      pageSize: pagination.pageSize as number,
      searchText: activeSearchParams.searchText || undefined,
      status: activeSearchParams.status,
      isOfficial: props.isOfficial,
    })
    if (res.data.code === 0 && res.data.data) {
      tableData.value = (res.data.data as any).records ?? []
      pagination.total = (res.data.data as any).total ?? 0
    }
  } finally {
    tableLoading.value = false
  }
}

const doSearch = () => {
  activeSearchParams.searchText = searchParams.searchText
  activeSearchParams.status = searchParams.status
  pagination.current = 1
  fetchData()
}

const resetSearch = () => {
  searchParams.searchText = ''
  searchParams.status = undefined
  activeSearchParams.searchText = ''
  activeSearchParams.status = undefined
  pagination.current = 1
  fetchData()
}

const handleTableChange = (pag: TablePaginationConfig) => {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchData()
}

// ========== 审核操作（乐观更新，T-F5） ==========
const handleReview = async (record: any, newStatus: number) => {
  const prevStatus = record.status
  record.status = newStatus
  try {
    const res = await updateTag({ id: record.id, status: newStatus })
    if (res.data.code === 0) {
      message.success(newStatus === 1 ? '已通过' : '已停用')
      emit('refresh')
    } else {
      record.status = prevStatus
      message.error('操作失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    record.status = prevStatus
    message.error('操作失败，请稍后重试')
  }
}

// ========== 状态切换（乐观更新，停用走专用接口清理 Redis Set，T-F5） ==========
const handleStatusChange = async (record: any, checked: boolean) => {
  const newStatus = checked ? 1 : 0
  const prevStatus = record.status
  record.status = newStatus
  try {
    const res = await updateTagStatus({ id: record.id, status: newStatus })
    if (res.data.code === 0) {
      message.success(newStatus === 1 ? '已启用' : '已停用')
      emit('refresh')
    } else {
      record.status = prevStatus
      message.error('操作失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    record.status = prevStatus
    message.error('操作失败，请稍后重试')
  }
}

// ========== 删除（乐观更新，T-F5） ==========
const handleDelete = async (record: any) => {
  const prevData = [...tableData.value]
  tableData.value = tableData.value.filter((r) => r.id !== record.id)
  try {
    const res = await deleteTag({ id: record.id })
    if (res.data.code === 0) {
      message.success('删除成功')
      pagination.total = (pagination.total as number) - 1
      emit('refresh')
    } else {
      tableData.value = prevData
      message.error('删除失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    tableData.value = prevData
    message.error('删除失败，请稍后重试')
  }
}

// ========== 对外暴露刷新 ==========
const refresh = () => fetchData()

defineExpose({ refresh })

// 监听 isOfficial 变化重新加载
watch(() => props.isOfficial, () => {
  pagination.current = 1
  fetchData()
})

onMounted(() => fetchData())
</script>

<style scoped>
.search-bar {
  margin-bottom: 18px;
  padding: 14px 20px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}
.color-dot {
  display: inline-block;
  width: 12px;
  height: 12px;
  border-radius: 50%;
  border: 1px solid rgba(0, 0, 0, 0.1);
  flex-shrink: 0;
}
:deep(.ant-table-row) {
  transition: all 0.2s ease;
}
:deep(.ant-table-row:hover) {
  transform: translateY(-1px);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  z-index: 10;
  position: relative;
}
:deep(.ant-table-row:hover td) {
  background: #f7f8fa !important;
}

/* 资源数明细 Popover */
.resource-detail {
  min-width: 160px;
}
.resource-detail-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 4px 0;
  gap: 24px;
  font-size: 13px;
}
.resource-detail-row .count {
  font-weight: 600;
  color: #52c41a;
}
.resource-detail-row.pending-row {
  color: #bbb;
}
.resource-detail-row .pending {
  font-size: 11px;
  color: #bbb;
}
.resource-detail-divider {
  margin: 6px 0;
  border-top: 1px solid #f0f0f0;
}
.resource-detail-row.total-row {
  font-weight: 600;
}
.resource-detail-row.total-row .count {
  color: #1677ff;
}
</style>
