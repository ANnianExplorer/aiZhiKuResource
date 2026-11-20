<template>
  <div id="homePage" class="az-page">
    <FeaturedResourceCarousel :resources="featuredResources" @browse="scrollToResources" />

    <section ref="resourceSectionRef" class="discovery-tools" aria-label="资源筛选">
      <div class="search-panel">
        <div class="resource-types" role="group" aria-label="资源类型">
          <button
            v-for="item in resourceTypes"
            :key="item.value"
            type="button"
            class="type-item"
            :aria-pressed="activeResourceType === item.value"
            @click="switchResourceType(item.value)"
          >{{ item.label }}</button>
        </div>
        <a-input-search
          v-model:value="searchParams.searchText"
          aria-label="搜索公共资源"
          placeholder="搜索图片、文档或视频"
          enter-button="搜索"
          allow-clear
          @search="doSearch"
        />
      </div>
      <!-- 一级分类 -->
      <div class="category-row" role="group" aria-label="分类">
        <span class="filter-label">分类</span>
        <button
          class="category-pill"
          :aria-pressed="selectedParentId === null"
          @click="handleParentSelect(null)"
        >
          全部
        </button>
        <button
          v-for="cat in parentCategories"
          :key="cat.id"
          class="category-pill"
          :aria-pressed="selectedParentId === cat.id"
          @click="handleParentSelect(cat)"
        >
          <ResourceFilterIcon kind="category" :icon="cat.icon" :name="cat.name" />
          {{ cat.name }}
          <span v-if="cat.children?.length" class="pill-count">{{ cat.children.length }}</span>
        </button>
      </div>
      <!-- 二级分类（选中父级且有子级时展示） -->
      <transition name="sub-row-fade">
        <div v-if="childCategories.length" class="category-row sub-category-row">
          <button
            class="category-pill sub-pill"
            :aria-pressed="selectedCategoryId === null"
            @click="handleChildSelect(null)"
          >
            全部 {{ selectedParentNode?.name }}
          </button>
          <button
            v-for="child in childCategories"
            :key="child.id"
            class="category-pill sub-pill"
            :aria-pressed="selectedCategoryId === child.id"
            @click="handleChildSelect(child)"
          >
            <ResourceFilterIcon kind="category" :icon="child.icon" :name="child.name" />
            {{ child.name }}
          </button>
        </div>
      </transition>
      <div class="tag-bar">
        <span class="filter-label">标签</span>
        <div class="tag-pills" role="group" aria-label="标签">
          <button
            class="tag-pill"
            :aria-pressed="selectedTagIds.size === 0"
            @click="clearTagSelection"
          >
            全部
          </button>
          <button
            v-for="tag in visibleTags"
            :key="tag.id ?? tag.name"
            class="tag-pill"
            :aria-pressed="!!tag.id && selectedTagIds.has(tag.id)"
            @click="toggleTag(tag)"
          >
            <ResourceFilterIcon :icon="tag.icon" :name="tag.name" />
            {{ tag.name }}
          </button>
        </div>
        <TagExplorer @select="handleExplorerSelect" />
      </div>
    </section>

    <div v-if="loadError" class="resource-error" role="status">
      <span>{{ loadError }}</span>
      <a-button @click="fetchData">重试</a-button>
    </div>
    <PictureList
      v-else-if="activeResourceType === 'picture'"
      :data-list="dataList"
      :loading="loading"
      show-op
      waterfall
    />
    <DocumentList
      v-else-if="activeResourceType === 'document'"
      :data-list="documentDataList"
      :loading="loading"
      show-op
      waterfall
      nav-from="home"
    />
    <VideoList
      v-else-if="activeResourceType === 'video'"
      :data-list="videoDataList"
      :loading="loading"
      show-op
      waterfall
      nav-from="home"
    />
    <MixedResourceList v-else :data-list="mixedResourceList" :loading="loading" waterfall nav-from="home" />

    <a-pagination
      v-if="!loadError && totalPages > 1"
      :current="searchParams.current"
      :page-size="searchParams.pageSize"
      :total="total"
      :disabled="loading"
      :show-size-changer="false"
      class="pagination-wrap"
      @change="onPageChange"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { getPictureVoList } from '@/api/pictureController'
import { getDocumentVoList } from '@/api/documentController'
import { getVideoVoList } from '@/api/videoController'
import { listCategoryForUser } from '@/api/categoryController'
import { listTags } from '@/api/tagController'
import PictureList from '@/components/picture/PictureList.vue'
import DocumentList from '@/components/document/DocumentList.vue'
import VideoList from '@/components/video/VideoList.vue'
import MixedResourceList from '@/components/resource/MixedResourceList.vue'
import FeaturedResourceCarousel from '@/components/resource/FeaturedResourceCarousel.vue'
import TagExplorer from '@/components/tag/TagExplorer.vue'
import ResourceFilterIcon from '@/components/tag/ResourceFilterIcon.vue'
import { mergeResourceCards } from '@/utils/resourceAdapter'
import { RESOURCE_TYPE } from '@/constants/resource'
import type { ResourceCardModel } from '@/types/resource'
import { useRoute } from 'vue-router'

const route = useRoute()

const normalizeTotal = (value: unknown): number => {
  const num = Number(value)
  return Number.isFinite(num) && num >= 0 ? num : 0
}

const resourceTypes = [
  { value: 'all', label: '全部' },
  { value: 'picture', label: '图片' },
  { value: 'document', label: '文档' },
  { value: 'video', label: '视频' },
] as const
type HomeResourceType = (typeof resourceTypes)[number]['value']

const activeResourceType = ref<HomeResourceType>('all')
const dataList = ref<API.PictureVO[]>([])
const documentDataList = ref<API.DocumentVO[]>([])
const videoDataList = ref<API.VideoVO[]>([])
const mixedResourceList = ref<ResourceCardModel[]>([])
const total = ref(0)
const loading = ref(true)
const loadError = ref('')
const resourceSectionRef = ref<HTMLElement | null>(null)

const featuredResources = ref<ResourceCardModel[]>([])
const FEATURED_COUNT = 6

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / (searchParams.pageSize || 12))))

// 搜索条件
const searchParams = reactive<API.PictureQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend',
})

// 获取数据
const buildPictureQueryParams = (): API.PictureQueryRequest => {
  const params: API.PictureQueryRequest = {
    ...searchParams,
    tags: [] as string[],
  }
  if (selectedCategoryId.value !== null) {
    const name = findCategoryName(categoryTree.value, selectedCategoryId.value)
    if (name) params.category = name
  } else if (selectedParentId.value !== null) {
    const name = findCategoryName(categoryTree.value, selectedParentId.value)
    if (name) params.category = name
  }
  if (selectedTagIds.value.size > 0) {
    params.tags = tagList.value
      .filter((t) => t.id && selectedTagIds.value.has(t.id))
      .map((t) => t.name!)
  }
  return params
}

const buildDocumentQueryParams = (): API.DocumentQueryRequest => {
  const params: API.DocumentQueryRequest = {
    current: searchParams.current,
    pageSize: searchParams.pageSize,
    sortField: searchParams.sortField,
    sortOrder: searchParams.sortOrder,
    searchText: searchParams.searchText,
    tags: [],
  }
  if (selectedCategoryId.value !== null) {
    params.categoryId = selectedCategoryId.value
  }
  if (selectedTagIds.value.size > 0) {
    params.tags = tagList.value
      .filter((t) => t.id && selectedTagIds.value.has(t.id))
      .map((t) => t.name!)
  }
  return params
}

const readPage = <T,>(response: {
  data: { code?: number; message?: string; data?: { records?: T[]; total?: number | string } }
}) => {
  const { data } = response
  if (data.code !== 0 || !data.data) throw new Error(data.message)
  return { records: data.data.records ?? [], total: normalizeTotal(data.data.total) }
}

let latestRequest = 0
const fetchData = async () => {
  const request = ++latestRequest
  const type = activeResourceType.value
  loading.value = true
  loadError.value = ''
  try {
    const query = buildDocumentQueryParams()
    const [pictures, documents, videos] = await Promise.all([
      type === 'all' || type === RESOURCE_TYPE.PICTURE
        ? getPictureVoList(buildPictureQueryParams()).then(readPage)
        : undefined,
      type === 'all' || type === RESOURCE_TYPE.DOCUMENT
        ? getDocumentVoList(query).then(readPage)
        : undefined,
      type === 'all' || type === RESOURCE_TYPE.VIDEO
        ? getVideoVoList(query).then(readPage)
        : undefined,
    ])
    if (request !== latestRequest) return

    dataList.value = pictures?.records ?? []
    documentDataList.value = documents?.records ?? []
    videoDataList.value = videos?.records ?? []
    total.value = Math.max(pictures?.total ?? 0, documents?.total ?? 0, videos?.total ?? 0)
    if (type === 'all') {
      mixedResourceList.value = mergeResourceCards(dataList.value, documentDataList.value, videoDataList.value)
    }
    if (!featuredResources.value.length) {
      const candidates = type === 'all'
        ? mixedResourceList.value
        : mergeResourceCards(dataList.value, documentDataList.value, videoDataList.value)
      const cards = candidates.filter((card) => card.id != null)
      featuredResources.value = [
        ...cards.filter((card) => card.type === RESOURCE_TYPE.PICTURE),
        ...cards.filter((card) => card.type !== RESOURCE_TYPE.PICTURE),
      ].slice(0, FEATURED_COUNT)
    }
  } catch {
    if (request === latestRequest) loadError.value = '资源加载失败，请重试。'
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

const switchResourceType = (type: HomeResourceType) => {
  if (activeResourceType.value === type) return
  activeResourceType.value = type
  doSearch()
}

// 页面加载：先恢复标签选中态，再搜索（保证 URL query.tag 生效）
// ⚠️ 标签/分类接口失败不能阻断资源列表加载：曾因未登录时 tag 接口 40100
//    直接抛错导致 fetchData() 永远不执行，游客主页空白且无任何提示
onMounted(async () => {
  try {
    await getTagCategoryOptions()
  } catch (e) {
    console.error('加载标签/分类失败', e)
  }
  if (latestRequest === 0) fetchData()
})

// 分页参数
const onPageChange = (page: number, pageSize: number) => {
  searchParams.current = page
  searchParams.pageSize = pageSize
  scrollToResources()
  fetchData()
}

// 搜索
const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const scrollToResources = () => {
  resourceSectionRef.value?.scrollIntoView({
    behavior: 'auto',
    block: 'start',
  })
}

// ========== 分类树（两级联动） ==========
const categoryTree = ref<API.CategoryUserVO[]>([])
const selectedParentId = ref<number | null>(null)
const selectedCategoryId = ref<number | null>(null)

/** 所有一级分类 */
const parentCategories = computed(() => categoryTree.value)

/** 当前选中的一级分类节点 */
const selectedParentNode = computed(() =>
  selectedParentId.value === null
    ? null
    : categoryTree.value.find((c) => c.id === selectedParentId.value) ?? null,
)

/** 当前一级分类下的二级分类 */
const childCategories = computed(() => selectedParentNode.value?.children ?? [])

/** 在树中按 id 查找分类名称（最多支持两级） */
const findCategoryName = (tree: API.CategoryUserVO[], id: number): string | undefined => {
  for (const node of tree) {
    if (node.id === id) return node.name
    for (const child of node.children ?? []) {
      if (child.id === id) return child.name
    }
  }
  return undefined
}

const handleParentSelect = (cat: API.CategoryUserVO | null) => {
  if (cat === null) {
    // 点击"全部"
    selectedParentId.value = null
    selectedCategoryId.value = null
  } else if (selectedParentId.value === cat.id) {
    // 再次点击同一个父级 → 收起子分类，重置为全部
    selectedParentId.value = null
    selectedCategoryId.value = null
  } else {
    selectedParentId.value = cat.id ?? null
    // 有子分类时先展示子行，不直接过滤；无子分类时直接过滤
    selectedCategoryId.value = (cat.children?.length ?? 0) > 0 ? null : (cat.id ?? null)
  }
  doSearch()
}

const handleChildSelect = (child: API.CategoryUserVO | null) => {
  selectedCategoryId.value = child === null ? null : (child.id ?? null)
  doSearch()
}

// ========== 标签列表 ==========
interface TagItem {
  id?: number
  name?: string
  color?: string
  icon?: string
  resourceCount?: number
}

const VISIBLE_TAG_COUNT = 11

const tagList = ref<TagItem[]>([])
const selectedTagIds = ref<Set<number>>(new Set())

const visibleTags = computed(() => {
  const shortlist = tagList.value.slice(0, VISIBLE_TAG_COUNT)
  const selected = tagList.value.slice(VISIBLE_TAG_COUNT)
    .filter((tag) => tag.id != null && selectedTagIds.value.has(tag.id))
  return [...shortlist, ...selected]
})

/** 切换标签选中/取消 */
const toggleTag = (tag: TagItem) => {
  if (!tag.id) return
  const next = new Set(selectedTagIds.value)
  if (next.has(tag.id)) {
    next.delete(tag.id)
  } else {
    next.add(tag.id)
  }
  selectedTagIds.value = next
  doSearch()
}

/** 清空所有标签选中 */
const clearTagSelection = () => {
  selectedTagIds.value = new Set()
  doSearch()
}

/** 从 TagExplorer 弹窗选择标签（追加选中） */
const handleExplorerSelect = (tag: TagItem) => {
  if (!tag.id) return
  // 如果标签不在列表中，追加进去
  if (!tagList.value.find((t) => t.id === tag.id)) {
    tagList.value.push(tag)
  }
  const next = new Set(selectedTagIds.value)
  next.add(tag.id)
  selectedTagIds.value = next
  doSearch()
}

/** 加载分类树（用户端）& 标签列表 */
const getTagCategoryOptions = async () => {
  const [catRes, tagRes] = await Promise.allSettled([
    listCategoryForUser(),
    listTags({}),
  ])
  if (catRes.status === 'fulfilled' && catRes.value.data.code === 0) {
    categoryTree.value = catRes.value.data.data ?? []
  }
  if (tagRes.status === 'fulfilled' && tagRes.value.data.code === 0) {
    tagList.value = tagRes.value.data.data ?? []
    // 从 URL query 恢复标签选中态（支持单个或逗号分隔多个）
    const queryTag = route.query.tag as string | undefined
    if (queryTag) {
      const names = queryTag.split(',').map((s) => s.trim())
      const ids = tagList.value
        .filter((t) => t.name && names.includes(t.name))
        .map((t) => t.id!)
      selectedTagIds.value = new Set(ids)
    }
  }
}

</script>

<style scoped>
#homePage {
  padding: 2px 0 26px;
}

.discovery-tools {
  display: grid;
  gap: 10px;
  margin: 17px 0 15px;
  padding-bottom: 13px;
  border-bottom: 1px solid var(--az-border-subtle);
}

.search-panel {
  display: flex;
  justify-content: space-between;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 20px;
}

.search-panel :deep(.ant-input-search) {
  flex: 0 1 320px;
}

.resource-types {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.type-item,
.category-pill,
.tag-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  min-height: 28px;
  padding: 0 10px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 6px;
  background: var(--az-surface-strong);
  color: var(--az-text-primary);
  font-size: 12px;
  cursor: pointer;
}

.type-item {
  min-height: 32px;
  padding: 0 13px;
  border-color: transparent;
  background: transparent;
  font-size: 14px;
  font-weight: 650;
}

.type-item[aria-pressed='true'] {
  background: #355645;
  color: #fff;
}

.category-pill[aria-pressed='true'],
.tag-pill[aria-pressed='true'] {
  border-color: #a8beaf;
  background: #e1ece4;
  color: #294537;
}

.category-pill:hover,
.tag-pill:hover,
.type-item[aria-pressed='false']:hover {
  background: #e9f0eb;
}

.discovery-tools button:focus-visible,
.tag-bar button:focus-visible {
  outline: 2px solid currentColor;
  outline-offset: 2px;
}

.category-row,
.tag-pills {
  display: flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
  overflow: auto;
  padding: 3px;
  scrollbar-width: thin;
}

.sub-category-row {
  margin-inline-start: 32px;
}

.filter-label,
.pill-count {
  flex-shrink: 0;
  color: var(--az-text-secondary);
  font-size: 12px;
}

.tag-bar {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.tag-pills {
  flex: 1;
  min-width: 0;
  flex-wrap: nowrap;
}

.tag-pill {
  flex: 1 0 auto;
  justify-content: center;
  white-space: nowrap;
}

.tag-pill:only-child {
  flex-grow: 0;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 26px;
}

.resource-error {
  display: flex;
  justify-content: center;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  padding: 30px 0;
}

@media (max-width: 620px) {
  .search-panel :deep(.ant-input-search) {
    flex-basis: 100%;
  }
}
</style>
