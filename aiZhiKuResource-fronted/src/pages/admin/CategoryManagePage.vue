<template>
  <div id="categoryManagePage">
    <!-- 标题 + 操作按钮同行 -->
    <div class="admin-page-heading az-glass heading-row">
      <h2>分类管理</h2>
      <div class="action-bar">
        <a-button type="primary" @click="showAddModal">
          <template #icon><PlusOutlined /></template>
          新增分类
        </a-button>
        <a-button :loading="syncLoading" @click="handleSyncResourceCount">
          <template #icon><SyncOutlined /></template>
          同步资源数量
        </a-button>
      </div>
    </div>

    <!-- 搜索栏 -->
    <div class="search-bar">
      <a-form layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="关键词">
          <a-input
            v-model:value="searchParams.searchText"
            placeholder="名称/描述关键词"
            allow-clear
            style="width: 200px"
          />
        </a-form-item>
        <a-form-item label="层级">
          <a-select
            v-model:value="searchParams.level"
            placeholder="全部层级"
            allow-clear
            style="width: 120px"
          >
            <a-select-option :value="1">L1 一级</a-select-option>
            <a-select-option :value="2">L2 二级</a-select-option>
            <a-select-option :value="3">L3 三级</a-select-option>
          </a-select>
        </a-form-item>
        <a-form-item label="状态">
          <a-select
            v-model:value="searchParams.status"
            placeholder="全部状态"
            allow-clear
            style="width: 120px"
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

    <!-- 数据表格 -->
    <a-table
      :columns="columns"
      :data-source="tableData"
      :pagination="isSearchMode ? pagination : false"
      :loading="tableLoading"
      :default-expand-all-rows="!isSearchMode"
      :row-key="(record: any) => record.id"
      children-column-name="children"
      :scroll="{ x: 'max-content' }"
      :row-class-name="rowClassName"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <!-- 分类名称：图标 + 名称 -->
        <template v-if="column.dataIndex === 'name'">
          <a-space>
            <span v-if="record.icon">{{ record.icon }}</span>
            <span style="font-weight: 500">{{ record.name }}</span>
          </a-space>
        </template>

        <!-- 层级标签 -->
        <template v-else-if="column.dataIndex === 'level'">
          <a-tag :color="record.level === 1 ? 'blue' : record.level === 2 ? 'green' : 'orange'">
            L{{ record.level }}
          </a-tag>
        </template>

        <!-- 排序权重 -->
        <template v-else-if="column.dataIndex === 'sortOrder'">
          <a-tag>{{ record.sortOrder ?? 0 }}</a-tag>
        </template>

        <!-- 资源数量：点击展示各资源类型明细 -->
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

        <!-- 状态开关 -->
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
          <a-space v-if="record.user">
            <a-avatar :src="record.user.userAvatar" :size="20" />
            <span>{{ record.user.userName }}</span>
          </a-space>
          <span v-else style="color: #999">-</span>
        </template>

        <!-- 创建时间 -->
        <template v-else-if="column.dataIndex === 'createTime'">
          {{ record.createTime ? dayjs(record.createTime).format('YYYY-MM-DD HH:mm') : '-' }}
        </template>

        <!-- 更新时间 -->
        <template v-else-if="column.dataIndex === 'updateTime'">
          {{ record.updateTime ? dayjs(record.updateTime).format('YYYY-MM-DD HH:mm') : '-' }}
        </template>

        <!-- 操作列 -->
        <template v-else-if="column.key === 'action'">
          <a-space>
            <a-button type="link" size="small" @click="showEditModal(record)">编辑</a-button>
            <a-button type="link" size="small" @click="showAddChildModal(record)">添加子分类</a-button>
            <a-popconfirm
              :title="`有子分类时无法直接删除，请先删除所有子分类再删除「${record.name}」，确认删除？`"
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

    <!-- 新增/编辑弹窗 -->
    <a-modal
      v-model:open="modalVisible"
      :title="isEdit ? '编辑分类' : '新增分类'"
      :confirm-loading="modalLoading"
      @ok="handleModalOk"
      @cancel="handleModalCancel"
      ok-text="确定"
      cancel-text="取消"
      :width="520"
    >
      <a-form
        ref="formRef"
        :model="formData"
        :rules="formRules"
        :label-col="{ span: 5 }"
        :wrapper-col="{ span: 19 }"
      >
        <a-form-item label="分类名称" name="name">
          <a-input v-model:value="formData.name" placeholder="请输入分类名称" :maxlength="30" />
        </a-form-item>
        <a-form-item label="父级分类" name="parentId">
          <a-tree-select
            v-model:value="formData.parentId"
            :tree-data="parentTreeData"
            :field-names="{ children: 'children', label: 'title', value: 'value' }"
            placeholder="无（顶级分类）"
            allow-clear
            tree-default-expand-all
          />
        </a-form-item>
        <a-form-item label="图标" name="icon">
          <a-input
            v-model:value="formData.icon"
            placeholder="emoji 或图标字符，如 🎨"
            :maxlength="20"
          />
        </a-form-item>
        <a-form-item label="封面图" name="coverImage">
          <a-input v-model:value="formData.coverImage" placeholder="封面图 URL" />
        </a-form-item>
        <a-form-item label="描述" name="description">
          <a-textarea
            v-model:value="formData.description"
            placeholder="分类描述"
            :rows="3"
            :maxlength="200"
            show-count
          />
        </a-form-item>
        <a-form-item label="排序权重" name="sortOrder">
          <a-input-number
            v-model:value="formData.sortOrder"
            :min="0"
            :max="9999"
            placeholder="数值越大越靠前"
            style="width: 100%"
          />
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { Modal, message } from 'ant-design-vue'
import { PlusOutlined, SyncOutlined } from '@ant-design/icons-vue'
import dayjs from 'dayjs'
import {
  addCategory,
  deleteCategory,
  listCategoryPage,
  listCategoryTree,
  syncResourceCount,
  updateCategory,
  updateCategoryStatus,
} from '@/api/categoryController'
import type { FormInstance, Rule, TablePaginationConfig } from 'ant-design-vue/es/form'

// ========== 表格列定义 ==========
const columns = [
  { title: '分类名称', dataIndex: 'name', width: 220 },
  { title: '层级', dataIndex: 'level', width: 80, align: 'center' as const },
  { title: '排序', dataIndex: 'sortOrder', width: 80, align: 'center' as const },
  { title: '资源数', dataIndex: 'resourceCount', width: 100, align: 'center' as const },
  { title: '状态', dataIndex: 'status', width: 100, align: 'center' as const },
  { title: '创建者', dataIndex: 'creator', width: 140 },
  { title: '创建时间', dataIndex: 'createTime', width: 160 },
  { title: '更新时间', dataIndex: 'updateTime', width: 160 },
  { title: '操作', key: 'action', width: 220, fixed: 'right' as const },
]

// ========== 搜索参数 ==========
const searchParams = reactive({
  searchText: '',
  level: undefined as number | undefined,
  status: undefined as number | undefined,
})

/** 已提交的搜索条件（点击"搜索"后才生效） */
const activeSearchParams = reactive({
  searchText: '',
  level: undefined as number | undefined,
  status: undefined as number | undefined,
})

/** 是否搜索模式（有任何搜索条件时切换为分页列表） */
const isSearchMode = computed(
  () =>
    !!activeSearchParams.searchText ||
    activeSearchParams.level !== undefined ||
    activeSearchParams.status !== undefined,
)

// ========== 数据 & 加载状态 ==========
const tableLoading = ref(false)
const treeData = ref<API.CategoryVO[]>([])
const pageData = ref<API.CategoryVO[]>([])

const tableData = computed(() => (isSearchMode.value ? pageData.value : treeData.value))

// ========== 分页 ==========
const pagination = reactive<TablePaginationConfig>({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showQuickJumper: true,
  pageSizeOptions: ['10', '20', '50'],
  showTotal: (total: number) => `共 ${total} 条`,
})

// ========== 获取数据 ==========
const fetchTreeData = async () => {
  tableLoading.value = true
  try {
    const res = await listCategoryTree()
    if (res.data.code === 0 && res.data.data) {
      treeData.value = res.data.data
    } else {
      message.error('获取分类树失败：' + (res.data.message ?? '未知错误'))
    }
  } finally {
    tableLoading.value = false
  }
}

const fetchPageData = async () => {
  tableLoading.value = true
  try {
    const res = await listCategoryPage({
      current: pagination.current as number,
      pageSize: pagination.pageSize as number,
      searchText: activeSearchParams.searchText || undefined,
      level: activeSearchParams.level,
      status: activeSearchParams.status,
    })
    if (res.data.code === 0 && res.data.data) {
      pageData.value = (res.data.data as any).records ?? []
      pagination.total = (res.data.data as any).total ?? 0
    } else {
      message.error('查询失败：' + (res.data.message ?? '未知错误'))
    }
  } finally {
    tableLoading.value = false
  }
}

const fetchData = () => {
  if (isSearchMode.value) {
    fetchPageData()
  } else {
    fetchTreeData()
  }
}

// ========== 搜索 & 重置 ==========
const doSearch = () => {
  activeSearchParams.searchText = searchParams.searchText
  activeSearchParams.level = searchParams.level
  activeSearchParams.status = searchParams.status
  pagination.current = 1
  fetchData()
}

const resetSearch = () => {
  searchParams.searchText = ''
  searchParams.level = undefined
  searchParams.status = undefined
  activeSearchParams.searchText = ''
  activeSearchParams.level = undefined
  activeSearchParams.status = undefined
  pagination.current = 1
  fetchData()
}

// ========== 分页变化 ==========
const handleTableChange = (pag: TablePaginationConfig) => {
  pagination.current = pag.current
  pagination.pageSize = pag.pageSize
  fetchPageData()
}

// ========== 行样式：按层级区分 ==========
const rowClassName = (record: API.CategoryVO) => {
  if (record.level === 1) return 'level-1-row'
  if (record.level === 2) return 'level-2-row'
  if (record.level === 3) return 'level-3-row'
  return ''
}

// ========== 父级选择器数据 ==========
interface TreeSelectNode {
  value: number | undefined
  title: string | undefined
  children: TreeSelectNode[]
}

const buildParentTreeData = (nodes: API.CategoryVO[], excludeId?: number): TreeSelectNode[] => {
  return nodes
    .filter((node) => node.id !== excludeId)
    .map((node) => ({
      value: node.id,
      title: node.name,
      children: node.children ? buildParentTreeData(node.children, excludeId) : [],
    }))
}

const parentTreeData = computed(() =>
  buildParentTreeData(treeData.value, isEdit.value ? currentEditId.value : undefined),
)

// ========== 新增/编辑弹窗 ==========
const modalVisible = ref(false)
const modalLoading = ref(false)
const isEdit = ref(false)
const currentEditId = ref<number | undefined>(undefined)
const formRef = ref<FormInstance>()

const formData = reactive<API.CategoryAddRequest>({
  name: '',
  parentId: undefined,
  icon: undefined,
  coverImage: undefined,
  description: undefined,
  sortOrder: undefined,
})

const formRules: Record<string, Rule[]> = {
  name: [{ required: true, message: '请输入分类名称', trigger: 'blur' }],
}

const resetForm = () => {
  formData.name = ''
  formData.parentId = undefined
  formData.icon = undefined
  formData.coverImage = undefined
  formData.description = undefined
  formData.sortOrder = undefined
  currentEditId.value = undefined
}

const showAddModal = () => {
  isEdit.value = false
  resetForm()
  modalVisible.value = true
}

const showAddChildModal = (parentRecord: API.CategoryVO) => {
  isEdit.value = false
  resetForm()
  formData.parentId = parentRecord.id
  modalVisible.value = true
}

const showEditModal = (record: API.CategoryVO) => {
  isEdit.value = true
  currentEditId.value = record.id
  formData.name = record.name ?? ''
  formData.parentId = record.parentId
  formData.icon = record.icon
  formData.coverImage = record.coverImage
  formData.description = record.description
  formData.sortOrder = record.sortOrder
  modalVisible.value = true
}

const handleModalOk = async () => {
  try {
    await formRef.value?.validateFields()
  } catch {
    return
  }

  modalLoading.value = true
  try {
    if (isEdit.value && currentEditId.value) {
      const updateData: API.CategoryUpdateRequest = {
        id: currentEditId.value,
        name: formData.name,
        icon: formData.icon,
        coverImage: formData.coverImage,
        description: formData.description,
        sortOrder: formData.sortOrder,
      }
      const res = await updateCategory(updateData)
      if (res.data.code === 0) {
        message.success('更新成功')
        modalVisible.value = false
        await fetchData()
      } else {
        message.error('更新失败：' + (res.data.message ?? '未知错误'))
      }
    } else {
      const res = await addCategory({ ...formData })
      if (res.data.code === 0) {
        message.success('新增成功')
        modalVisible.value = false
        await fetchData()
      } else {
        message.error('新增失败：' + (res.data.message ?? '未知错误'))
      }
    }
  } finally {
    modalLoading.value = false
  }
}

const handleModalCancel = () => {
  modalVisible.value = false
}

// ========== 删除 ==========
const handleDelete = async (record: API.CategoryVO) => {
  const res = await deleteCategory({ id: record.id })
  if (res.data.code === 0) {
    message.success('删除成功')
    await fetchData()
  } else {
    message.error('删除失败：' + (res.data.message ?? '未知错误'))
  }
}

// ========== 状态切换 ==========
/** 实际执行状态更新的函数 */
const doUpdateStatus = async (record: API.CategoryVO, newStatus: number) => {
  const res = await updateCategoryStatus({ id: record.id, status: newStatus })
  if (res.data.code === 0) {
    message.success(newStatus === 1 ? '已启用' : '已停用')
    await fetchData()
  } else {
    message.error('操作失败：' + (res.data.message ?? '未知错误'))
  }
}

const handleStatusChange = (record: API.CategoryVO, checked: boolean) => {
  const newStatus = checked ? 1 : 0
  const hasChildren = record.children && record.children.length > 0

  // 停用父分类时弹确认，级联影响所有子分类
  if (newStatus === 0 && hasChildren) {
    Modal.confirm({
      title: '确认停用',
      content: `停用后，「${record.name}」及其所有子分类将对用户不可见，确认停用？`,
      okText: '确认停用',
      okType: 'danger',
      cancelText: '取消',
      onOk: () => doUpdateStatus(record, newStatus),
    })
    return
  }

  doUpdateStatus(record, newStatus)
}

// ========== 同步资源数量 ==========
const syncLoading = ref(false)

const handleSyncResourceCount = async () => {
  syncLoading.value = true
  try {
    const res = await syncResourceCount()
    if (res.data.code === 0) {
      message.success('资源数量同步成功')
      await fetchData()
    } else {
      message.error('同步失败：' + (res.data.message ?? '未知错误'))
    }
  } catch {
    message.error('同步失败，请稍后重试')
  } finally {
    syncLoading.value = false
  }
}

// ========== 初始化 ==========
const route = useRoute()

onMounted(() => {
  // 从 URL query 读取筛选参数（从图片管理页跳转过来时携带）
  const querySearchText = route.query.searchText as string | undefined
  const queryLevel = route.query.level as string | undefined
  if (querySearchText) {
    searchParams.searchText = querySearchText
    activeSearchParams.searchText = querySearchText
  }
  if (queryLevel) {
    const lvl = Number(queryLevel)
    if (!isNaN(lvl)) {
      searchParams.level = lvl
      activeSearchParams.level = lvl
    }
  }
  // 有搜索条件时走分页列表，否则走树形
  fetchData()
})
</script>

<style scoped>
#categoryManagePage {
  height: calc(100vh - 120px);
  overflow-y: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
}
#categoryManagePage::-webkit-scrollbar {
  display: none;
}

/* 标题行：标题与按钮同行 */
#categoryManagePage .heading-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
#categoryManagePage .heading-row h2 {
  margin: 0;
}

.action-bar {
  display: flex;
  gap: 12px;
}

/* 搜索栏 */
.search-bar {
  margin-bottom: 18px;
  padding: 16px 20px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}

/* ========== 层级行样式区分 ========== */
/* 行过渡动画 */
:deep(.ant-table-row) {
  transition: all 0.2s ease;
}

/* 悬停：轻微浮起 + 阴影 */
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
