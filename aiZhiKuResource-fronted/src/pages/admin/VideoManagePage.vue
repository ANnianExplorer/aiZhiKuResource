<template>
  <div id="videoManagePage">
    <div class="admin-page-heading">
      <div>
        <h2>视频管理</h2>
        <p>审核、检索与管理平台视频资源</p>
      </div>
      <a-button type="primary" href="/add_video">+ 上传视频</a-button>
    </div>

    <a-tabs v-model:activeKey="activeTab" @change="doTabChange">
      <a-tab-pane key="public" tab="公共视频库">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="标题或描述" allow-clear />
          </a-form-item>
          <!-- 资源 ID 精确筛选：雪花 ID 超 JS 安全整数（2^53），保持字符串传输（Number() 精度丢失） -->
          <a-form-item label="资源 ID">
            <a-input v-model:value="searchParams.id" placeholder="资源 ID（精确匹配）" allow-clear />
          </a-form-item>
          <a-form-item label="格式">
            <a-select v-model:value="searchParams.fileFormat" :options="VIDEO_FORMAT_OPTIONS" placeholder="全部" allow-clear style="min-width: 120px" />
          </a-form-item>
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" :options="tagSuggestions" placeholder="请输入标签" style="min-width: 180px" allow-clear />
          </a-form-item>
          <a-form-item label="审核状态">
            <a-select v-model:value="searchParams.reviewStatus" :options="VIDEO_REVIEW_STATUS_OPTIONS" placeholder="全部" allow-clear style="min-width: 120px" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
      <a-tab-pane key="space" tab="空间视频">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="标题或描述" allow-clear />
          </a-form-item>
          <!-- 资源 ID 精确筛选：雪花 ID 超 JS 安全整数（2^53），保持字符串传输 -->
          <a-form-item label="资源 ID">
            <a-input v-model:value="searchParams.id" placeholder="资源 ID（精确匹配）" allow-clear />
          </a-form-item>
          <a-form-item label="空间 ID">
            <a-input v-model:value="searchParams.spaceId" placeholder="空间 ID" allow-clear />
          </a-form-item>
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" :options="tagSuggestions" placeholder="请输入标签" style="min-width: 180px" allow-clear />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
    </a-tabs>

    <div style="margin-bottom: 16px" />

    <a-table
      :columns="columns"
      :data-source="dataList"
      :pagination="pagination"
      :scroll="{ x: 'max-content' }"
      row-key="id"
      @change="doTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.dataIndex === 'title'">
          <a :href="`/video/${record.id}`" target="_blank">{{ record.title }}</a>
        </template>
        <template v-if="column.dataIndex === 'fileFormat'">
          <a-tag>{{ (record.fileFormat || '-').toUpperCase() }}</a-tag>
        </template>
        <template v-if="column.dataIndex === 'transcodeStatus'">
          <a-tag :color="transcodeColor(record.transcodeStatus)">
            {{ TRANSCODE_STATUS_MAP[record.transcodeStatus] ?? record.transcodeStatus ?? '-' }}
          </a-tag>
        </template>
        <template v-if="column.dataIndex === 'tags'">
          <a-space wrap>
            <a-tag v-for="tag in JSON.parse(record.tags || '[]')" :key="tag">{{ tag }}</a-tag>
          </a-space>
        </template>
        <template v-if="column.dataIndex === 'visibility'">
          <a-tag v-if="record.visibility" :color="record.visibility === 'shared' ? 'green' : record.visibility === 'team' ? 'blue' : 'default'">
            {{ RESOURCE_VISIBILITY_MAP[record.visibility] || record.visibility }}
          </a-tag>
          <span v-else>-</span>
        </template>
        <template v-if="column.dataIndex === 'reviewStatus'">
          <a-tag :color="reviewColor(record.reviewStatus)">
            {{ VIDEO_REVIEW_STATUS_MAP[record.reviewStatus] ?? '未知' }}
          </a-tag>
        </template>
        <template v-if="column.dataIndex === 'createTime'">
          {{ new Date(record.createTime).toLocaleString('zh-CN') }}
        </template>
        <template v-if="column.key === 'action'">
          <a-space>
            <a-button
              v-if="record.reviewStatus === VIDEO_REVIEW_STATUS_ENUM.REVIEWING"
              type="link"
              @click="goToWorkflowApproval(RESOURCE_TYPE.VIDEO, record.id)"
            >
              去审批
            </a-button>
            <a-button type="link" :href="`/add_video?id=${record.id}`" target="_blank">编辑</a-button>
            <a-popconfirm title="确认删除？" @confirm="handleDelete(record)">
              <a-button type="link" danger>删除</a-button>
            </a-popconfirm>
            <a-button type="link" @click="goViolationLog(record)">违规记录</a-button>
          </a-space>
        </template>
      </template>
    </a-table>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  VIDEO_REVIEW_STATUS_ENUM,
  VIDEO_REVIEW_STATUS_MAP,
  VIDEO_REVIEW_STATUS_OPTIONS,
  TRANSCODE_STATUS_MAP,
} from '@/constants/video'
import { RESOURCE_TYPE, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import { deleteVideo, getVideoList } from '@/api/videoController'
import { listCategoryTree } from '@/api/categoryController'
import { listTags } from '@/api/tagController'

const router = useRouter()
const route = useRoute()

const VIDEO_FORMAT_OPTIONS = [
  { value: 'mp4', label: 'MP4' },
  { value: 'avi', label: 'AVI' },
  { value: 'mov', label: 'MOV' },
  { value: 'mkv', label: 'MKV' },
  { value: 'wmv', label: 'WMV' },
  { value: 'flv', label: 'FLV' },
]

const activeTab = ref<'public' | 'space'>('public')
const dataList = ref<API.Video[]>([])
const total = ref(0)
const tagSuggestions = ref<{ value: string; label: string }[]>([])
const categoryOptions = ref<{ value: string; label: string }[]>([])

// 分类树（用于 Popover 详情，对齐 PictureManagePage）
interface CategoryNode { id: number; name: string; icon?: string; level?: number; description?: string; parentId?: number; children?: CategoryNode[] }
const categoryTree = ref<CategoryNode[]>([])
const categoryMap = computed(() => {
  const map = new Map<number, CategoryNode>()
  const walk = (nodes: CategoryNode[]) => { for (const n of nodes) { map.set(n.id, n); if (n.children?.length) walk(n.children) } }
  walk(categoryTree.value)
  return map
})
const getCategoryInfo = (categoryId: number) => {
  const node = categoryMap.value.get(categoryId)
  if (!node) return null
  let parentName: string | undefined
  if (node.parentId && node.parentId !== 0) parentName = categoryMap.value.get(node.parentId)?.name
  return { ...node, parentName }
}
const jumpToCategory = (categoryId: number) => {
  const node = categoryMap.value.get(categoryId)
  if (!node) return
  router.push({ path: '/admin/categoryManage', query: { searchText: node.name, level: String(node.level) } })
}
const loadCategoryTree = async () => {
  const res = await listCategoryTree()
  if (res.data.code === 0 && res.data.data) categoryTree.value = res.data.data
}
const loadCategoryOptions = async () => {
  try {
    const res = await listCategoryTree()
    if (res.data.code === 0 && res.data.data) {
      const names: string[] = []
      const walk = (nodes: any[]) => { for (const n of nodes) { if (n.name) names.push(n.name); if (n.children?.length) walk(n.children) } }
      walk(res.data.data)
      categoryOptions.value = names.map((name) => ({ value: name, label: name }))
    }
  } catch { /* 降级 */ }
}

const searchParams = reactive<API.VideoQueryRequest & { bePublic?: boolean; beSpace?: boolean; category?: string; tags?: string[] }>({
  current: 1,
  pageSize: 20,
  sortField: 'createTime',
  sortOrder: 'descend',
  bePublic: true,
  beSpace: false,
})

const columns = [
  { title: 'id', dataIndex: 'id', width: 80 },
  { title: '标题', dataIndex: 'title', ellipsis: true },
  { title: '格式', dataIndex: 'fileFormat', width: 80 },
  { title: '转码', dataIndex: 'transcodeStatus', width: 90 },
  { title: '标签', dataIndex: 'tags' },
  { title: '可见性', dataIndex: 'visibility', width: 90 },
  { title: '上传者', dataIndex: 'userId', width: 80 },
  { title: '空间', dataIndex: 'spaceId', width: 80 },
  { title: '审核', dataIndex: 'reviewStatus', width: 80 },
  { title: '创建时间', dataIndex: 'createTime', width: 160 },
  { title: '操作', key: 'action', width: 240, fixed: 'right' as const },
]

const pagination = computed(() => ({
  current: searchParams.current,
  pageSize: searchParams.pageSize,
  total: total.value,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const reviewColor = (status?: number) => {
  if (status === VIDEO_REVIEW_STATUS_ENUM.PASS) return 'green'
  if (status === VIDEO_REVIEW_STATUS_ENUM.REJECT) return 'red'
  return 'orange'
}

const transcodeColor = (status?: string) => {
  if (status === 'completed') return 'green'
  if (status === 'processing') return 'blue'
  if (status === 'failed') return 'red'
  return 'default'
}

const fetchData = async () => {
  const params: API.VideoQueryRequest = { ...searchParams }
  // id 精确查询（跳转预筛或手动输入）：spaceId 有值 → 限定该空间（tab 已切空间视频）；无值 → 豁免空间范围
  if (searchParams.id) {
    params.bePublic = false
    params.beSpace = !!searchParams.spaceId
  }
  const res = await getVideoList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取视频列表失败')
  }
}

const doTabChange = () => {
  if (activeTab.value === 'public') {
    searchParams.bePublic = true
    searchParams.beSpace = false
    searchParams.spaceId = undefined
  } else {
    searchParams.bePublic = false
    searchParams.beSpace = true
  }
  searchParams.current = 1
  // 退出 id 精确跳转，恢复正常列表浏览
  searchParams.id = undefined
  fetchData()
}

const doSearch = () => {
  // 资源 ID 仅接受纯数字（避免非数字字符串隐式转换查空）
  if (searchParams.id && !/^\d+$/.test(searchParams.id)) {
    message.warning('资源 ID 必须为数字')
    return
  }
  searchParams.current = 1
  fetchData()
}

const doTableChange = (pag: { current: number; pageSize: number }) => {
  searchParams.current = pag.current
  searchParams.pageSize = pag.pageSize
  fetchData()
}

const goToWorkflowApproval = (bizType: string, bizId?: number) => {
  router.push({
    path: '/admin/workflowManage',
    query: { targetType: bizType, targetId: String(bizId ?? '') },
  })
}

// 跳转违规日志页（双向闭环：资源页 → 记录页，按类型+ID 预筛）
const goViolationLog = (record: API.Video) => {
  router.push({
    path: '/admin/contentViolation',
    query: { targetType: RESOURCE_TYPE.VIDEO, targetId: String(record.id) },
  })
}

const handleDelete = async (record: API.Video) => {
  const res = await deleteVideo({ id: record.id! })
  if (res.data.code === 0) {
    message.success('删除成功')
    fetchData()
  } else {
    message.error('删除失败，' + res.data.message)
  }
}

const loadTagSuggestions = async () => {
  try {
    const res = await listTags({})
    if (res.data.code === 0 && res.data.data) {
      const items = (res.data.data as any) ?? []
      tagSuggestions.value = items.map((t: any) => ({ value: t.name, label: `${t.icon || ''} ${t.name}`.trim() }))
    }
  } catch { /* 降级 */ }
}

// 支持从违规日志/AI 审核记录跳转预筛：?id=xxx&spaceId=xxx（雪花 ID 字符串直传防精度丢失）
// ⚠️ 必须 watch 而非 onMounted：组件复用（已挂载后再次跳转，同路由不同 query）时 onMounted 不触发，
// 预筛失效（tab 不切、ID 不填）。watch immediate 覆盖首次挂载与后续跳转。
watch(
  () => route.query,
  () => {
    const queryId = route.query.id
    searchParams.id = typeof queryId === 'string' && /^\d+$/.test(queryId) ? queryId : undefined
    // 空间资源跳转：切到"空间视频" tab + 预填空间 ID
    const querySpaceId = route.query.spaceId
    if (typeof querySpaceId === 'string' && /^\d+$/.test(querySpaceId)) {
      activeTab.value = 'space'
      searchParams.spaceId = querySpaceId
    }
    fetchData()
  },
  { immediate: true },
)

onMounted(() => {
  loadCategoryTree()
  loadCategoryOptions()
  loadTagSuggestions()
})
</script>

<style scoped>
#videoManagePage { padding-bottom: 44px; }
.admin-page-heading { display: flex; justify-content: space-between; align-items: flex-start; margin-bottom: 18px; }
.category-detail { min-width: 180px; }
.category-detail-row { display: flex; justify-content: space-between; align-items: center; padding: 4px 0; gap: 20px; font-size: 13px; }
.category-detail-row .count { font-weight: 600; color: #1677ff; }
.category-detail-row .desc { max-width: 120px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; color: #999; font-size: 12px; }
.category-detail-divider { margin: 8px 0; border-top: 1px solid #f0f0f0; }
.category-jump-link { display: block; text-align: center; color: #1677ff; font-size: 12px; cursor: pointer; padding: 4px 0; }
.category-jump-link:hover { text-decoration: underline; }
</style>
