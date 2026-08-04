<template>
  <div id="sensitiveWordManagePage">
    <a-flex justify="space-between">
      <h2>敏感词管理</h2>
      <a-space>
        <span class="total-text">共 {{ total }} 条</span>
        <a-button type="primary" @click="openModal()">
          <template #icon><PlusOutlined /></template>
          新增敏感词
        </a-button>
      </a-space>
    </a-flex>

    <!-- 筛选栏 -->
    <a-form layout="inline" :model="queryParams" @finish="doSearch" style="margin-bottom: 16px">
      <a-form-item label="敏感词">
        <a-input v-model:value="queryParams.searchText" placeholder="关键词" allow-clear style="width: 180px" />
      </a-form-item>
      <a-form-item label="策略">
        <a-select v-model:value="queryParams.strategy" placeholder="全部策略" allow-clear style="min-width: 120px">
          <a-select-option :value="1">直接拒绝</a-select-option>
          <a-select-option :value="2">替换放行</a-select-option>
        </a-select>
      </a-form-item>
      <a-form-item label="状态">
        <a-select v-model:value="queryParams.status" placeholder="全部状态" allow-clear style="min-width: 120px">
          <a-select-option :value="1">启用</a-select-option>
          <a-select-option :value="0">停用</a-select-option>
        </a-select>
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
        <a-button style="margin-left: 8px" @click="resetQuery">重置</a-button>
      </a-form-item>
    </a-form>

    <!-- 词表表格 -->
    <a-table
      :columns="columns"
      :data-source="dataList"
      :loading="loading"
      :pagination="pagination"
      row-key="id"
      size="middle"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <!-- ID：截断 + 悬浮显示 + 点击复制 -->
        <template v-if="column.key === 'id'">
          <a-tooltip :title="String(record.id)">
            <span class="id-cell" @click="copyId(record.id)">{{ truncateId(record.id) }}</span>
          </a-tooltip>
        </template>

        <!-- 敏感词 -->
        <template v-if="column.key === 'word'">
          <span class="word-cell">{{ record.word }}</span>
        </template>

        <!-- 策略 -->
        <template v-if="column.key === 'strategy'">
          <a-tag :color="record.strategy === 1 ? 'red' : 'orange'" :bordered="false">
            {{ SENSITIVE_STRATEGY_MAP[record.strategy] || '未知' }}
          </a-tag>
        </template>

        <!-- 启用状态 -->
        <template v-if="column.key === 'status'">
          <a-switch
            :checked="record.status === 1"
            checked-children="启用"
            un-checked-children="停用"
            @change="(v: boolean) => toggleStatus(record, v)"
          />
        </template>

        <!-- 更新时间 -->
        <template v-if="column.key === 'updateTime'">
          {{ formatDateTime(record.updateTime) }}
        </template>

        <!-- 操作 -->
        <template v-if="column.key === 'action'">
          <a-space :size="4">
            <a-button type="link" size="small" @click="openModal(record)">编辑</a-button>
            <a-button type="link" size="small" danger @click="removeWord(record)">删除</a-button>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 新增 / 编辑弹窗 -->
    <a-modal
      v-model:open="modalVisible"
      :title="form.id ? '编辑敏感词' : '新增敏感词'"
      :ok-text="form.id ? '保存' : '添加'"
      cancel-text="取消"
      :confirm-loading="saving"
      @ok="confirmSave"
      @cancel="modalVisible = false"
    >
      <a-form :label-col="{ span: 4 }" :wrapper-col="{ span: 19 }" style="margin-top: 8px">
        <a-form-item label="敏感词" required>
          <a-input v-model:value="form.word" placeholder="请输入敏感词，如：赌博" :maxlength="64" show-count />
        </a-form-item>
        <a-form-item label="策略" required>
          <a-radio-group v-model:value="form.strategy">
            <a-radio :value="1">直接拒绝（命中即拦截）</a-radio>
            <a-radio :value="2">替换放行（替换为 **）</a-radio>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { message, Modal } from 'ant-design-vue'
import { PlusOutlined } from '@ant-design/icons-vue'
import {
  add,
  deleteUsingPost,
  listPage,
  update,
  updateStatus,
} from '@/api/adminSensitiveWordController'
import { SENSITIVE_STRATEGY_MAP } from '@/constants/sensitiveWord'
import dayjs from 'dayjs'

const loading = ref(false)
const saving = ref(false)
const dataList = ref<API.SensitiveWord[]>([])
const total = ref(0)
const modalVisible = ref(false)

const queryParams = reactive({
  current: 1,
  pageSize: 10,
  searchText: undefined as string | undefined,
  strategy: undefined as number | undefined,
  status: undefined as number | undefined,
})

const form = reactive<API.SensitiveWord>({ id: undefined, word: '', strategy: 1 })

const pagination = computed(() => ({
  current: queryParams.current,
  pageSize: queryParams.pageSize,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const columns = [
  { title: 'ID', key: 'id', width: 110 },
  { title: '敏感词', key: 'word', width: 180 },
  { title: '策略', key: 'strategy', width: 110 },
  { title: '启用', key: 'status', width: 100 },
  { title: '更新时间', key: 'updateTime', width: 170, sorter: true },
  { title: '操作', key: 'action', width: 130, fixed: 'right' as const },
]

// ===== 工具函数 =====
const truncateId = (id?: number) => {
  if (!id) return ''
  const s = String(id)
  return s.length > 8 ? s.slice(0, 4) + '...' + s.slice(-4) : s
}

const copyId = async (id?: number) => {
  if (!id) return
  try {
    await navigator.clipboard.writeText(String(id))
    message.success('已复制 ID')
  } catch {
    message.error('复制失败')
  }
}

const formatDateTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ===== 数据加载 =====
const fetchData = async () => {
  loading.value = true
  try {
    const res = await listPage({ ...queryParams })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取敏感词列表失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  queryParams.current = 1
  fetchData()
}

const resetQuery = () => {
  queryParams.searchText = undefined
  queryParams.strategy = undefined
  queryParams.status = undefined
  queryParams.current = 1
  fetchData()
}

const handleTableChange = (pag: any) => {
  queryParams.current = pag.current
  queryParams.pageSize = pag.pageSize
  fetchData()
}

// ===== 新增 / 编辑 =====
const openModal = (row?: API.SensitiveWord) => {
  form.id = row?.id
  form.word = row?.word ?? ''
  form.strategy = row?.strategy ?? 1
  modalVisible.value = true
}

const confirmSave = async () => {
  if (!form.word || !form.word.trim()) {
    message.warning('请输入敏感词')
    return
  }
  saving.value = true
  try {
    const payload = { word: form.word.trim(), strategy: form.strategy }
    const res = form.id ? await update({ id: form.id, ...payload }) : await add(payload)
    if (res.data.code === 0) {
      message.success('已保存，热更新生效')
      modalVisible.value = false
      fetchData()
    } else {
      message.error('保存失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('保存失败：' + e.message)
  } finally {
    saving.value = false
  }
}

// ===== 启停 =====
const toggleStatus = async (row: API.SensitiveWord, v: boolean) => {
  try {
    const res = await updateStatus({ id: row.id, status: v ? 1 : 0 })
    if (res.data.code === 0) {
      message.success(v ? '已启用' : '已停用')
      row.status = v ? 1 : 0
    } else {
      message.error('操作失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + e.message)
  }
}

// ===== 删除 =====
const removeWord = (row: API.SensitiveWord) => {
  Modal.confirm({
    title: '确认删除敏感词？',
    content: `删除后「${row.word}」将不再被拦截，确定删除吗？`,
    okText: '确认删除',
    okButtonProps: { danger: true },
    cancelText: '取消',
    onOk: async () => {
      try {
        const res = await deleteUsingPost({ id: row.id })
        if (res.data.code === 0) {
          message.success('已删除')
          fetchData()
        } else {
          message.error('删除失败，' + res.data.message)
        }
      } catch (e: any) {
        message.error('删除失败：' + e.message)
      }
    },
  })
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
#sensitiveWordManagePage {
  padding: 24px;
}

.total-text {
  font-size: 14px;
  color: var(--az-text-secondary);
}

/* ID */
.id-cell {
  font-family: monospace;
  font-size: 12px;
  color: var(--az-accent-strong);
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 4px;
  transition: background 0.2s;
}

.id-cell:hover {
  background: rgba(0, 0, 0, 0.04);
}

/* 敏感词 */
.word-cell {
  font-size: 13px;
  font-weight: 500;
  color: var(--az-text-primary);
}
</style>
