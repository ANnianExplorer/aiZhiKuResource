<template>
  <div id="pictureManagePage">
    <a-flex justify="space-between">
      <h2>图片管理</h2>
      <a-space>
        <!--移除 target="_blank" 属性，让它在当前页面跳转而不是打开新标签页-->
        <a-button type="primary" href="/add_picture" >+ 创建图片</a-button>
        <a-button type="primary" href="/admin/pictureBatch" ghost>+ 批量创建图片</a-button>
      </a-space>
    </a-flex>

<!--    <a-tabs v-model:activeKey="spaceId">-->
<!--      <a-tab-pane key="public" tab="公共图库">-->

<!--      </a-tab-pane>-->
<!--      <a-tab-pane key="space" tab="私有空间" force-render>-->

<!--      </a-tab-pane>-->
<!--    </a-tabs>-->

<!--    <div style="margin-bottom: 16px" />-->
<!--    &lt;!&ndash; 搜索表单 &ndash;&gt;-->
<!--    <a-form layout="inline" :model="searchParams" @finish="doSearch">-->
<!--      <a-form-item label="关键词">-->
<!--        <a-input-->
<!--          v-model:value="searchParams.searchText"-->
<!--          placeholder="从名称和简介搜索"-->
<!--          allow-clear-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="类型">-->
<!--        <a-auto-complete-->
<!--          v-model:value="searchParams.category"-->
<!--          placeholder="请输入分类"-->
<!--          allowClear-->
<!--          :options="categoryOptions"-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="标签">-->
<!--        <a-select-->
<!--          v-model:value="searchParams.tags"-->
<!--          mode="tags"-->
<!--          placeholder="请输入标签"-->
<!--          style="min-width: 180px"-->
<!--          allow-clear-->
<!--          :options="tagSuggestions"-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item name="reviewStatus" label="审核状态">-->
<!--        <a-select-->
<!--          v-model:value="searchParams.reviewStatus"-->
<!--          style="min-width: 180px"-->
<!--          placeholder="请选择审核状态"-->
<!--          :options="PIC_REVIEW_STATUS_OPTIONS"-->
<!--          allow-clear-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="审核人">-->
<!--        <a-input v-model:value="searchParams.reviewerName" placeholder="请输入审核人姓名" allow-clear />-->
<!--      </a-form-item>-->
<!--      <a-form-item>-->
<!--        <a-button type="primary" html-type="submit">搜索</a-button>-->
<!--      </a-form-item>-->
<!--    </a-form>-->
    <div style="margin-bottom: 16px" />
    <a-tabs v-model:activeKey="activeTab" @change="doTabChange">
      <!-- 公共图库 Tab -->
      <a-tab-pane key="public" tab="公共图库">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="从名称和简介搜索" allow-clear />
          </a-form-item>
          <!-- 资源 ID 精确筛选：雪花 ID 超 JS 安全整数（2^53），保持字符串传输（Number() 精度丢失） -->
          <a-form-item label="资源 ID">
            <a-input v-model:value="searchParams.id" placeholder="资源 ID（精确匹配）" allow-clear />
          </a-form-item>
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" placeholder="请输入标签" style="min-width: 180px" allow-clear :options="tagSuggestions" />
          </a-form-item>
          <!-- 公共图库保留审核信息搜索 -->
          <a-form-item name="reviewStatus" label="审核状态">
            <a-select v-model:value="searchParams.reviewStatus" style="min-width: 180px" placeholder="请选择审核状态" :options="PIC_REVIEW_STATUS_OPTIONS" allow-clear />
          </a-form-item>
          <a-form-item label="审核人">
            <a-input v-model:value="searchParams.reviewerName" placeholder="请输入审核人姓名" allow-clear />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- 私有空间 Tab -->
      <a-tab-pane key="space" tab="私有空间" force-render>
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="从名称和简介搜索" allow-clear />
          </a-form-item>
          <!-- 资源 ID 精确筛选：雪花 ID 超 JS 安全整数（2^53），保持字符串传输 -->
          <a-form-item label="资源 ID">
            <a-input v-model:value="searchParams.id" placeholder="资源 ID（精确匹配）" allow-clear />
          </a-form-item>
          <!-- 新增空间维度的搜索 -->
          <a-form-item label="空间 ID">
            <a-input v-model:value="searchParams.spaceId" placeholder="请输入空间 ID" allow-clear />
          </a-form-item>
          <!-- 暂时提供空间名称字段体验，需要后端 PictureQueryRequest 配合增加 spaceName 字段支持 -->
          <!-- <a-form-item label="空间名称">
            <a-input v-model:value="searchParams.spaceName" placeholder="请输入空间名称" allow-clear />
          </a-form-item> -->
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" placeholder="请输入标签" style="min-width: 180px" allow-clear :options="tagSuggestions" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
    </a-tabs>
    <div style="margin-bottom: 16px" />
    <!-- 表格 -->
    <a-table
      :columns="columns"
      :data-source="dataList"
      :pagination="pagination"
      :scroll="{ x: 'max-content' }"
      @change="doTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.dataIndex === 'url'">
          <a-image :src="record.thumbnailUrl || record.url" :width="120" />
        </template>
        <template v-if="column.dataIndex === 'category'">
          <a-popover v-if="record.categoryId && getCategoryInfo(record.categoryId)" trigger="click" placement="right">
            <template #title>
              <span>{{ getCategoryInfo(record.categoryId)?.icon }} {{ getCategoryInfo(record.categoryId)?.name }}</span>
            </template>
            <template #content>
              <div class="category-detail">
                <div class="category-detail-row">
                  <span>层级</span>
                  <a-tag :color="getCategoryInfo(record.categoryId)?.level === 1 ? 'blue' : getCategoryInfo(record.categoryId)?.level === 2 ? 'green' : 'orange'">
                    L{{ getCategoryInfo(record.categoryId)?.level }}
                  </a-tag>
                </div>
                <div v-if="getCategoryInfo(record.categoryId)?.parentName" class="category-detail-row">
                  <span>父级</span>
                  <span class="count">{{ getCategoryInfo(record.categoryId)?.parentName }}</span>
                </div>
                <div class="category-detail-row">
                  <span>描述</span>
                  <span class="desc">{{ getCategoryInfo(record.categoryId)?.description || '暂无' }}</span>
                </div>
                <div class="category-detail-divider" />
                <a
                  class="category-jump-link"
                  @click.prevent="jumpToCategory(record.categoryId)"
                >
                  前往分类管理 →
                </a>
              </div>
            </template>
            <a-tag color="blue" style="cursor: pointer">{{ record.category }}</a-tag>
          </a-popover>
          <span v-else>{{ record.category ?? '-' }}</span>
        </template>
        <template v-if="column.dataIndex === 'tags'">
          <a-space wrap>
            <a-tag v-for="tag in JSON.parse(record.tags || '[]')" :key="tag">
              {{ tag }}
            </a-tag>
          </a-space>
        </template>
        <template v-if="column.dataIndex === 'visibility'">
          <a-tag v-if="record.visibility" :color="record.visibility === 'shared' ? 'green' : record.visibility === 'team' ? 'blue' : 'default'">
            {{ RESOURCE_VISIBILITY_MAP[record.visibility] || record.visibility }}
          </a-tag>
          <span v-else>-</span>
        </template>
        <template v-if="column.dataIndex === 'picInfo'">
          <div>格式：{{ record.picFormat }}</div>
          <div>宽度：{{ record.picWidth }}</div>
          <div>高度：{{ record.picHeight }}</div>
          <div>宽高比：{{ record.picScale }}</div>
          <div>大小：{{ (record.picSize / 1024).toFixed(2) }}KB</div>
        </template>
        <template v-if="column.dataIndex === 'reviewMessage'">
          <div>
            审核状态：
            <a-tag v-if="record.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS" color="green">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
            <a-tag v-else-if="record.reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT" color="red">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
            <a-tag v-else color="blue">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
          </div>
          <div>审核信息：{{ record.reviewMessage }}</div>
          <div>审核人：{{ record.reviewerName }}</div>
          <div v-if="record.reviewTime">
            审核时间：{{ dayjs(record.reviewTime).format('YYYY-MM-DD HH:mm:ss') }}
          </div>
        </template>
        <template v-if="column.dataIndex === 'createTime'">
          {{ dayjs(record.createTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-if="column.dataIndex === 'editTime'">
          {{ dayjs(record.editTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space wrap>
            <a-button
              v-if="record.reviewStatus === PIC_REVIEW_STATUS_ENUM.REVIEWING"
              type="link"
              size="small"
              @click="goToWorkflowApproval(RESOURCE_TYPE.PICTURE, record.id)"
            >
              去审批
            </a-button>
            <a-button type="link" size="small" :href="`/add_picture?id=${record.id}`" target="_blank">
              编辑
            </a-button>
            <a-popconfirm
              title="确定要删除该图片吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="doDelete(record.id)"
            >
              <a-button danger size="small">删除</a-button>
            </a-popconfirm>
            <a-button type="link" size="small" @click="goViolationLog(record)">违规记录</a-button>
          </a-space>
        </template>
      </template>
    </a-table>
  </div>
</template>
<script lang="ts" setup>
import { useRoute, useRouter } from 'vue-router'
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  deletePicture,
  getPictureList,
} from '@/api/pictureController'
import { listCategoryTree } from '@/api/categoryController'
import { listTags } from '@/api/tagController'
import { message } from 'ant-design-vue'
import {
  PIC_REVIEW_STATUS_ENUM,
  PIC_REVIEW_STATUS_MAP,
  PIC_REVIEW_STATUS_OPTIONS,
} from '@/constants/picture'
import { RESOURCE_TYPE, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import dayjs from 'dayjs'

const route = useRoute()
const router = useRouter()

// ========== 分类树（用于 Popover 详情） ==========
interface CategoryNode {
  id: number
  name: string
  icon?: string
  level?: number
  description?: string
  parentId?: number
  children?: CategoryNode[]
}

const categoryTree = ref<CategoryNode[]>([])
// 扁平化 map：id → 节点
const categoryMap = computed(() => {
  const map = new Map<number, CategoryNode>()
  const walk = (nodes: CategoryNode[]) => {
    for (const n of nodes) {
      map.set(n.id, n)
      if (n.children?.length) walk(n.children)
    }
  }
  walk(categoryTree.value)
  return map
})

/** 根据 categoryId 获取分类信息（含父级名称） */
const getCategoryInfo = (categoryId: number) => {
  const node = categoryMap.value.get(categoryId)
  if (!node) return null
  let parentName: string | undefined
  if (node.parentId && node.parentId !== 0) {
    parentName = categoryMap.value.get(node.parentId)?.name
  }
  return { ...node, parentName }
}

/** 跳转到分类管理页并携带筛选参数 */
const jumpToCategory = (categoryId: number) => {
  const node = categoryMap.value.get(categoryId)
  if (!node) return
  // 传 searchText 用分类名称搜索，level 用分类层级
  router.push({
    path: '/admin/categoryManage',
    query: { searchText: node.name, level: String(node.level) },
  })
}

/** 加载分类树 */
const loadCategoryTree = async () => {
  const res = await listCategoryTree()
  if (res.data.code === 0 && res.data.data) {
    categoryTree.value = res.data.data
  }
}

const columns = [
  {
    title: 'id',
    dataIndex: 'id',
    width: 80,
  },
  {
    title: '图片',
    dataIndex: 'url',
  },
  {
    title: '名称',
    dataIndex: 'name',
  },
  {
    title: '简介',
    dataIndex: 'introduction',
    ellipsis: true,
  },
  {
    title: '类型',
    dataIndex: 'category',
  },
  {
    title: '标签',
    dataIndex: 'tags',
  },
  {
    title: '图片信息',
    dataIndex: 'picInfo',
  },
  {
    title: '可见性',
    dataIndex: 'visibility',
    width: 90,
  },
  {
    title: '用户 id',
    dataIndex: 'userId',
    width: 80,
  },
  {
    title: '空间 id',
    dataIndex: 'spaceId',
    width: 80,
  },
  {
    title: '审核信息',
    dataIndex: 'reviewMessage',
  },
  {
    title: '创建时间',
    dataIndex: 'createTime',
  },
  {
    title: '编辑时间',
    dataIndex: 'editTime',
  },
  {
    title: '操作',
    key: 'action',
  },
]

// 定义数据
const dataList = ref<API.Picture[]>([])
const total = ref(0)
const tagSuggestions = ref<{ value: string; label: string }[]>([])
const categoryOptions = ref<{ value: string; label: string }[]>([])
// 通过接口得到分类选项（标签改为自由输入，从 resource_tag 表管理）
const loadTagSuggestions = async () => {
  try {
    const res = await listTags({})
    if (res.data.code === 0 && res.data.data) {
      const items = (res.data.data as any) ?? []
      tagSuggestions.value = items.map((t: any) => ({ value: t.name, label: `${t.icon || ''} ${t.name}`.trim() }))
    }
  } catch { /* 降级 */ }
}

const getTagAndCategoryList = async () => {
  try {
    const catRes = await listCategoryTree()
    if (catRes.data.code === 0 && catRes.data.data) {
      const names: string[] = []
      const walk = (nodes: any[]) => {
        for (const n of nodes) {
          if (n.name) names.push(n.name)
          if (n.children?.length) walk(n.children)
        }
      }
      walk(catRes.data.data)
      categoryOptions.value = names.map((name) => ({ value: name, label: name }))
    }
  } catch { /* 降级 */ }
}
// 搜索条件
const searchParams = reactive<API.PictureQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  bePublic: true,
  beSpace: false,
})

// 定义当前激活的 Tab
const activeTab = ref<'public' | 'space'>('public')

// Tab 切换时的回调
const doTabChange = (key: string) => {
  // 切换选项卡时重置页码
  searchParams.current = 1
  // 退出 id 精确跳转，恢复正常列表浏览
  searchParams.id = undefined
  // 触发刷新
  fetchData()
}


// 获取数据
const fetchData = async () => {
  // 核心：不要直接把响应式对象原封不动丢到包含扩展逻辑的请求里
  // 这里必须要显式地给 nullSpaceId 赋值（或删除），避免缓存残留
  const params: API.PictureQueryRequest = { ...searchParams }

  if (searchParams.id) {
    // id 精确跳转（从 AI 审核记录页等入口）：spaceId 有值 → 限定该空间（tab 已切私有空间）；无值 → 豁免空间范围
    // 不禁 reviewStatus（跳转目标可能是审核中/被拒资源）
    params.bePublic = false
    params.beSpace = !!searchParams.spaceId
  } else if (activeTab.value === 'space') {
    // 公共图库：必须确保 spaceId 被置空，且带上 nullSpaceId 标识
    params.bePublic = false
    params.beSpace = true
    params.reviewStatus = PIC_REVIEW_STATUS_ENUM.PASS
  }

  const res = await getPictureList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
}
// // 获取数据
// const fetchData = async () => {
//   const res = await getPictureList({
//     ...searchParams,
//     nullSpaceId: true,
//   })
//   if (res.data.code === 0 && res.data.data) {
//     dataList.value = res.data.data.records ?? []
//     total.value = res.data.data.total ?? 0
//   } else {
//     message.error('获取数据失败，' + res.data.message)
//   }
// }

// 页面加载时获取数据，请求一次
// 支持从违规日志/AI 审核记录跳转预筛：?id=xxx&spaceId=xxx（雪花 ID 字符串直传防精度丢失）
// ⚠️ 必须 watch 而非 onMounted：组件复用（已挂载后再次跳转，同路由不同 query）时 onMounted 不触发，
// 预筛失效（tab 不切、ID 不填）。watch immediate 覆盖首次挂载与后续跳转。
watch(
  () => route.query,
  () => {
    const queryId = route.query.id
    searchParams.id = typeof queryId === 'string' && /^\d+$/.test(queryId) ? queryId : undefined
    // 空间资源跳转：切到"私有空间" tab + 预填空间 ID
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
  getTagAndCategoryList()
  loadCategoryTree()
  loadTagSuggestions()
})

// 分页参数
const pagination = computed(() => {
  return {
    current: searchParams.current,
    pageSize: searchParams.pageSize,
    total: total.value,
    showSizeChanger: true,
    showTotal: (total) => `共 ${total} 条`,
  }
})

// 表格变化之后，重新获取数据
const doTableChange = (page: any) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  fetchData()
}

// 搜索数据
const doSearch = () => {
  // 资源 ID 仅接受纯数字（避免非数字字符串隐式转换查空）
  if (searchParams.id && !/^\d+$/.test(searchParams.id)) {
    message.warning('资源 ID 必须为数字')
    return
  }
  // 重置页码
  searchParams.current = 1
  fetchData()
}

// 删除数据
const doDelete = async (id: string) => {
  if (!id) {
    return
  }
  const res = await deletePicture({ id })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 刷新数据
    fetchData()
  } else {
    message.error('删除失败')
  }
}

// 跳转到工作流审批页面，自动搜索对应资源
const goToWorkflowApproval = (bizType: string, bizId?: number) => {
  router.push({
    path: '/admin/workflowManage',
    query: { targetType: bizType, targetId: String(bizId ?? '') },
  })
}

// 跳转违规日志页（双向闭环：资源页 → 记录页，按类型+ID 预筛）
const goViolationLog = (record: API.Picture) => {
  router.push({
    path: '/admin/contentViolation',
    query: { targetType: RESOURCE_TYPE.PICTURE, targetId: String(record.id) },
  })
}
// const reviewerNameMap = reactive<Record<number, string>>({})
// // 得到审核人用户名
// const getReviewName = async (reviewerId: number) => {
//   if (!reviewerId) {
//     return ''
//   }
//   const res = await getUserById({
//     id: reviewerId
//   })
//   if (res.data.code === 0 && res.data.data) {
//     // console.log(res.data.data)
//     // console.log(res.data.data.userName)
//     reviewerNameMap[reviewerId] = res.data.data.userName as string
//   } else {
//     return ''
//   }
// }

</script>
<style scoped>
#pictureManagePage {
  /* 允许容器滚动，防止受外层布局高度缩减影响 */
  height: calc(100vh - 120px);
  overflow-y: auto;
  /* 隐藏滚动条但保留滚动功能 */
  scrollbar-width: none; /* Firefox */
  -ms-overflow-style: none; /* IE and Edge */
}
/* Chrome, Safari, Opera 隐藏滚动条 */
#pictureManagePage::-webkit-scrollbar {
  display: none;
}

/* 分类详情 Popover */
.category-detail {
  min-width: 180px;
}
.category-detail-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 4px 0;
  gap: 20px;
  font-size: 13px;
}
.category-detail-row .count {
  font-weight: 600;
  color: #1677ff;
}
.category-detail-row .desc {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #999;
  font-size: 12px;
}
.category-detail-divider {
  margin: 8px 0;
  border-top: 1px solid #f0f0f0;
}
.category-jump-link {
  display: block;
  text-align: center;
  color: #1677ff;
  font-size: 12px;
  cursor: pointer;
  padding: 4px 0;
}
.category-jump-link:hover {
  text-decoration: underline;
}
</style>
