<template>
  <div id="homePage" class="az-page">
    <section class="hero az-glass">
      <div class="hero-content">
        <h1>
          <span class="az-pill">AI 智库资源空间</span>
        </h1>
        <p>
          汇聚图片、文档与视频资源，让个人空间和团队空间成为可探索的资料馆。
        </p>
        <div class="hero-actions">
          <a-button type="primary" size="large" shape="round" @click="scrollToResources">开始探索</a-button>
          <a-button size="large" shape="round" @click="$router.push('/add_picture')">上传资源</a-button>
        </div>
      </div>

      <div class="hero-preview">
        <div class="preview-card main">
          <img :src="heroImage" alt="精选资源" />
          <div class="preview-overlay">
            <span>今日精选</span>
            <strong>{{ heroTitle }}</strong>
          </div>
        </div>
        <div class="floating-stat">
          <template v-if="activeResourceType === 'all'">
            <strong class="stat-split">
              <span>{{ pictureTotal }}</span>
              <span class="stat-divider">·</span>
              <span>{{ documentTotal }}</span>
              <span class="stat-divider">·</span>
              <span>{{ videoTotal }}</span>
            </strong>
            <span>图片库 · 文档库 · 视频库</span>
          </template>
          <template v-else>
            <strong>{{ total }}</strong>
            <span>已收录资源</span>
          </template>
        </div>
      </div>
    </section>

    <section class="search-panel az-glass">
      <a-input-search
        v-model:value="searchParams.searchText"
        placeholder="搜索图片、文档或视频"
        enter-button="搜索"
        size="large"
        @search="doSearch"
      />
      <div class="resource-types">
        <button class="type-item" :class="{ active: activeResourceType === 'all' }" @click="switchResourceType('all')">全部</button>
        <button class="type-item" :class="{ active: activeResourceType === RESOURCE_TYPE.PICTURE }" @click="switchResourceType(RESOURCE_TYPE.PICTURE)">图片</button>
        <button class="type-item" :class="{ active: activeResourceType === RESOURCE_TYPE.DOCUMENT }" @click="switchResourceType(RESOURCE_TYPE.DOCUMENT)">文档</button>
        <button class="type-item" :class="{ active: activeResourceType === RESOURCE_TYPE.VIDEO }" @click="switchResourceType(RESOURCE_TYPE.VIDEO)">视频</button>
      </div>
    </section>

    <section class="filter-panel az-glass">
      <!-- 一级分类 -->
      <div class="category-row">
        <button
          class="category-pill"
          :class="{ active: selectedParentId === null }"
          @click="handleParentSelect(null)"
        >
          全部
        </button>
        <button
          v-for="cat in parentCategories"
          :key="cat.id"
          class="category-pill"
          :class="{ active: selectedParentId === cat.id }"
          @click="handleParentSelect(cat)"
        >
          <span v-if="cat.icon" class="pill-icon">{{ cat.icon }}</span>
          {{ cat.name }}
          <span v-if="cat.children?.length" class="pill-count">{{ cat.children.length }}</span>
        </button>
      </div>
      <!-- 二级分类（选中父级且有子级时展示） -->
      <transition name="sub-row-fade">
        <div v-if="childCategories.length" class="category-row sub-category-row">
          <button
            class="category-pill sub-pill"
            :class="{ active: selectedCategoryId === selectedParentId }"
            @click="handleChildSelect(null)"
          >
            全部 {{ selectedParentNode?.name }}
          </button>
          <button
            v-for="child in childCategories"
            :key="child.id"
            class="category-pill sub-pill"
            :class="{ active: selectedCategoryId === child.id }"
            @click="handleChildSelect(child)"
          >
            {{ child.name }}
          </button>
        </div>
      </transition>
      <div class="tag-bar">
        <span class="tag-label">标签</span>
        <div class="tag-pills-wrap">
          <div class="tag-pills">
            <button
              class="tag-pill"
              :class="{ active: selectedTagIds.size === 0 }"
              @click="clearTagSelection"
            >
              全部
            </button>
            <button
              v-for="tag in visibleTags"
              :key="tag.id ?? tag.name"
              class="tag-pill"
              :class="{ active: tag.id && selectedTagIds.has(tag.id) }"
              :style="tag.color && tag.id && selectedTagIds.has(tag.id) ? { background: tag.color + '20', borderColor: tag.color + '60', color: tag.color } : {}"
              @click="toggleTag(tag)"
            >
              <span v-if="tag.icon" class="pill-icon">{{ tag.icon }}</span>
              <span v-else-if="tag.color" class="tag-color-dot" :style="{ backgroundColor: tag.color }" />
              {{ tag.name }}
            </button>
          </div>
          <div class="tag-actions" v-if="selectedTagIds.size > 0">
            <span class="tag-selected-count">已选 {{ selectedTagIds.size }} 项</span>
          </div>
          <TagExplorer @select="handleExplorerSelect" />
        </div>
      </div>
    </section>

    <section ref="resourceSectionRef" class="content-toolbar">
      <div>
        <h2 class="az-section-title">推荐资源</h2>
        <p class="az-muted">
          {{
            activeResourceType === RESOURCE_TYPE.DOCUMENT
              ? '文档资源列表'
              : activeResourceType === RESOURCE_TYPE.VIDEO
                ? '视频资源列表'
                : activeResourceType === RESOURCE_TYPE.PICTURE
                  ? '图片资源列表'
                  : '图片、文档与视频混合展示（分页为近似）'
          }}
        </p>
      </div>
      <div class="toolbar-stats">
        <span>{{ searchParams.current || 1 }} / {{ totalPages || 1 }}</span>
      </div>
    </section>

    <PictureList v-if="activeResourceType === RESOURCE_TYPE.PICTURE" :dataList="dataList" :loading="loading" :show-op="true" />
    <DocumentList
      v-else-if="activeResourceType === RESOURCE_TYPE.DOCUMENT"
      :data-list="documentDataList"
      :loading="loading"
      :show-op="true"
      nav-from="home"
    />
    <VideoList
      v-else-if="activeResourceType === RESOURCE_TYPE.VIDEO"
      :data-list="videoDataList"
      :loading="loading"
      :show-op="true"
      nav-from="home"
    />
    <MixedResourceList v-else :data-list="mixedResourceList" :loading="loading" nav-from="home" />

    <div class="pagination-wrap az-glass">
      <button class="page-jump-btn" :disabled="(searchParams.current || 1) <= 1" @click="onPageChange((searchParams.current || 1) - 1, searchParams.pageSize || 12)">
        上一页
      </button>
      <a-pagination
        v-model:current="searchParams.current"
        v-model:pageSize="searchParams.pageSize"
        :total="paginationBindTotal"
        :show-size-changer="false"
        :show-total="showPaginationTotal"
        @change="onPageChange"
      />
      <button class="page-jump-btn" :disabled="(searchParams.current || 1) >= (totalPages || 1)" @click="onPageChange((searchParams.current || 1) + 1, searchParams.pageSize || 12)">
        下一页
      </button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { getPictureVoList } from '@/api/pictureController'
import { getDocumentVoList } from '@/api/documentController'
import { getVideoVoList } from '@/api/videoController'
import { listCategoryForUser } from '@/api/categoryController'
import { listTags } from '@/api/tagController'
import { message } from 'ant-design-vue'
import PictureList from '@/components/picture/PictureList.vue'
import DocumentList from '@/components/document/DocumentList.vue'
import VideoList from '@/components/video/VideoList.vue'
import MixedResourceList from '@/components/resource/MixedResourceList.vue'
import TagExplorer from '@/components/tag/TagExplorer.vue'
import { mergeResourceCards } from '@/utils/resourceAdapter'
import { getDocumentCoverUrl } from '@/utils/documentCover'
import { showComingSoon } from '@/utils/featureFlag'
import { RESOURCE_TYPE } from '@/constants/resource'
import type { ResourceCardModel } from '@/types/resource'
import { useRoute } from 'vue-router'
import defaultLogo from '@/assets/logo.png'

const route = useRoute()

const normalizeTotal = (value: unknown): number => {
  const num = Number(value)
  return Number.isFinite(num) && num >= 0 ? num : 0
}

// 定义数据
const activeResourceType = ref<'all' | 'picture' | 'document' | 'video'>('all')
const dataList = ref<API.PictureVO[]>([])
const documentDataList = ref<API.DocumentVO[]>([])
const videoDataList = ref<API.VideoVO[]>([])
const mixedResourceList = ref<ResourceCardModel[]>([])
const pictureTotal = ref(0)
const documentTotal = ref(0)
const videoTotal = ref(0)
const total = ref(0)
const loading = ref(true)
const resourceSectionRef = ref<HTMLElement | null>(null)

const heroTitle = computed(() => {
  if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
    return documentDataList.value[0]?.name || '高质量资源封面'
  }
  if (activeResourceType.value === RESOURCE_TYPE.PICTURE) {
    return dataList.value[0]?.name || '高质量资源封面'
  }
  return mixedResourceList.value[0]?.title || '高质量资源封面'
})

const heroImage = computed(() => {
  if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
    const doc = documentDataList.value[0]
    return getDocumentCoverUrl(doc)
  }
  if (activeResourceType.value === RESOURCE_TYPE.PICTURE) {
    return dataList.value[0]?.thumbnailUrl || dataList.value[0]?.url || defaultLogo
  }
  return mixedResourceList.value[0]?.coverUrl || defaultLogo
})
const totalPages = computed(() => {
  const pageSize = searchParams.pageSize || 12
  if (activeResourceType.value === 'all') {
    const picPages = pictureTotal.value > 0 ? Math.ceil(pictureTotal.value / pageSize) : 0
    const docPages = documentTotal.value > 0 ? Math.ceil(documentTotal.value / pageSize) : 0
    return Math.max(picPages, docPages, 1)
  }
  return Math.ceil(total.value / pageSize) || 1
})

/** 混合列表分页绑定值（不用两库 total 相加） */
const paginationBindTotal = computed(() => {
  if (activeResourceType.value === 'all') {
    return totalPages.value * (searchParams.pageSize || 12)
  }
  return total.value
})

const showPaginationTotal = () => {
  if (activeResourceType.value === 'all') {
    return `第 ${searchParams.current || 1} / ${totalPages.value} 页 · 本页 ${mixedResourceList.value.length} 条 · 图片库 ${pictureTotal.value} · 文档库 ${documentTotal.value}`
  }
  return `第 ${searchParams.current || 1} / ${totalPages.value} 页 · 共 ${total.value} 条`
}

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

const fetchData = async () => {
  if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
    await fetchDocumentData()
    return
  }
  if (activeResourceType.value === RESOURCE_TYPE.VIDEO) {
    await fetchVideoData()
    return
  }
  if (activeResourceType.value === 'all') {
    await fetchAllData()
    return
  }
  loading.value = true
  try {
    const res = await getPictureVoList(buildPictureQueryParams())
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = normalizeTotal(res.data.data.total)
    } else {
      message.error('获取数据失败，' + res.data.message)
    }
  } catch (e) {
    // 网络错误/接口抛错：不能静默失败（否则 loading 永远为 true，页面空白无提示）
    message.error('获取数据失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const fetchAllData = async () => {
  loading.value = true
  try {
    const [pictureRes, documentRes, videoRes] = await Promise.all([
      getPictureVoList(buildPictureQueryParams()),
      getDocumentVoList(buildDocumentQueryParams()),
      getVideoVoList({ ...buildDocumentQueryParams(), fileFormat: undefined }), // 搜索参数不含文档特有字段
    ])

    let hasError = false
    if (pictureRes.data.code === 0 && pictureRes.data.data) {
      dataList.value = pictureRes.data.data.records ?? []
      pictureTotal.value = normalizeTotal(pictureRes.data.data.total)
    } else {
      hasError = true
      message.error('获取图片失败，' + pictureRes.data.message)
    }

    if (documentRes.data.code === 0 && documentRes.data.data) {
      documentDataList.value = documentRes.data.data.records ?? []
      documentTotal.value = normalizeTotal(documentRes.data.data.total)
    } else {
      hasError = true
      message.error('获取文档失败，' + documentRes.data.message)
    }

    if (videoRes.data.code === 0 && videoRes.data.data) {
      videoDataList.value = videoRes.data.data.records ?? []
      videoTotal.value = normalizeTotal(videoRes.data.data.total)
    } else {
      hasError = true
      message.error('获取视频失败，' + videoRes.data.message)
    }

    if (!hasError) {
      const merged = mergeResourceCards(dataList.value, documentDataList.value, videoDataList.value)
      mixedResourceList.value = merged.slice(0, searchParams.pageSize || 12)
    }
  } catch (e) {
    // 任一请求 reject（网络错误/40100 等）会中断 Promise.all：提示用户而非静默空白
    message.error('获取资源失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const fetchDocumentData = async () => {
  loading.value = true
  try {
    const res = await getDocumentVoList(buildDocumentQueryParams())
    if (res.data.code === 0 && res.data.data) {
      documentDataList.value = res.data.data.records ?? []
      total.value = normalizeTotal(res.data.data.total)
    } else {
      message.error('获取文档失败，' + res.data.message)
    }
  } catch (e) {
    message.error('获取文档失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const fetchVideoData = async () => {
  loading.value = true
  try {
    const res = await getVideoVoList({ ...buildDocumentQueryParams(), fileFormat: undefined })
    if (res.data.code === 0 && res.data.data) {
      videoDataList.value = res.data.data.records ?? []
      total.value = normalizeTotal(res.data.data.total)
    } else {
      message.error('获取视频失败，' + res.data.message)
    }
  } catch (e) {
    message.error('获取视频失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

const switchResourceType = (type: 'all' | 'picture' | 'document' | 'video') => {
  activeResourceType.value = type
  searchParams.current = 1
  fetchData()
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
  fetchData()
})

// 分页参数
const onPageChange = (page: number, pageSize: number) => {
  searchParams.current = page
  searchParams.pageSize = pageSize
  fetchData()
}

// 搜索
const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const scrollToResources = () => {
  resourceSectionRef.value?.scrollIntoView({
    behavior: 'smooth',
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

/** 只展示前 N 个标签，超出部分由 TagExplorer 弹窗承载 */
const visibleTags = computed(() => tagList.value.slice(0, VISIBLE_TAG_COUNT))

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
  const [catRes, tagRes] = await Promise.all([
    listCategoryForUser(),
    listTags({}),
  ])
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
  }
  if (tagRes.data.code === 0 && tagRes.data.data) {
    tagList.value = (tagRes.data.data as any) ?? []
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
  padding: 4px 0 40px;
}

.hero {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 420px;
  gap: 32px;
  min-height: 360px;
  padding: 42px;
  margin-bottom: 24px;
  overflow: hidden;
  border-radius: 36px;
  border: 1px solid rgba(255, 255, 255, 0.78);
  box-shadow:
    0 30px 80px rgba(40, 60, 50, 0.16),
    inset 0 1px 0 rgba(255, 255, 255, 0.68);
  transition:
    transform 360ms var(--az-ease-soft),
    box-shadow 360ms ease,
    border-color 360ms ease;
}

.hero:hover {
  transform: translateY(-6px);
  border-color: rgba(255, 255, 255, 0.96);
  box-shadow:
    0 42px 96px rgba(40, 60, 50, 0.22),
    inset 0 1px 0 rgba(255, 255, 255, 0.78);
}

.hero::before {
  content: '';
  position: absolute;
  inset: 0;
  background:
    radial-gradient(circle at 18% 18%, rgba(255, 255, 255, 0.66), transparent 30%),
    linear-gradient(135deg, rgba(127, 155, 138, 0.16), rgba(181, 166, 203, 0.12));
  pointer-events: none;
}

.hero::after {
  content: '';
  position: absolute;
  left: 8%;
  right: 8%;
  bottom: -24px;
  height: 52px;
  border-radius: 50%;
  background: rgba(40, 60, 50, 0.14);
  filter: blur(28px);
  pointer-events: none;
}

.hero-content,
.hero-preview {
  position: relative;
  z-index: 1;
}

.hero-content {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  justify-content: center;
}

.hero h1 {
  max-width: 680px;
  margin: 20px 0 16px;
  color: var(--az-text-primary);
  font-size: clamp(38px, 5vw, 68px);
  line-height: 1.02;
  letter-spacing: -0.06em;
}

.hero p {
  max-width: 620px;
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 17px;
  line-height: 1.8;
}

.hero-actions {
  display: flex;
  gap: 12px;
  margin-top: 30px;
}

.hero-preview {
  min-height: 280px;
}

.preview-card {
  position: absolute;
  inset: 10px 20px 10px 0;
  overflow: hidden;
  border-radius: 32px;
  box-shadow:
    0 34px 70px rgba(20, 30, 25, 0.26),
    0 0 0 1px rgba(255, 255, 255, 0.42);
  background: rgba(255, 255, 255, 0.5);
  transform: translateY(-2px);
  transition:
    transform 420ms var(--az-ease-soft),
    box-shadow 420ms ease;
}

.hero:hover .preview-card {
  transform: translateY(-8px) scale(1.015);
  box-shadow:
    0 42px 88px rgba(20, 30, 25, 0.32),
    0 0 0 1px rgba(255, 255, 255, 0.54);
}

.preview-card img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transform: scale(1.02);
}

.preview-overlay {
  position: absolute;
  left: 18px;
  right: 18px;
  bottom: 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px;
  border-radius: 22px;
  color: #fff;
  background: rgba(18, 28, 22, 0.38);
  backdrop-filter: blur(18px);
}

.preview-overlay span {
  font-size: 12px;
  opacity: 0.78;
}

.preview-overlay strong {
  font-size: 18px;
}

.floating-stat {
  position: absolute;
  top: 28px;
  right: 0;
  min-width: 138px;
  padding: 18px;
  border-radius: 24px;
  background: rgba(255, 255, 255, 0.82);
  border: 1px solid rgba(255, 255, 255, 0.76);
  box-shadow: 0 22px 44px rgba(40, 60, 50, 0.18);
  transform: translate(12px, -10px);
  transition:
    transform 360ms var(--az-ease-soft),
    box-shadow 360ms ease;
}

.hero:hover .floating-stat {
  transform: translate(18px, -18px);
  box-shadow: 0 28px 58px rgba(40, 60, 50, 0.24);
}

.floating-stat strong {
  display: block;
  color: var(--az-text-primary);
  font-size: 28px;
}

.floating-stat span {
  color: var(--az-text-secondary);
  font-size: 12px;
}

.stat-split {
  display: flex;
  align-items: baseline;
  justify-content: center;
  gap: 6px;
  font-size: 24px;
}

.stat-divider {
  color: var(--az-text-tertiary);
  font-size: 18px;
  font-weight: 400;
}

.search-panel {
  display: grid;
  grid-template-columns: minmax(280px, 1fr) auto;
  gap: 18px;
  align-items: center;
  margin: 18px auto 28px;
  padding: 18px;
  border-radius: 28px;
  position: relative;
  z-index: 2;
  width: min(1120px, calc(100% - 48px));
  border: 1px solid rgba(255, 255, 255, 0.82);
  box-shadow:
    0 24px 58px rgba(40, 60, 50, 0.14),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
  transform: translateY(-6px);
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

.search-panel:hover {
  transform: translateY(-12px);
  border-color: rgba(255, 255, 255, 0.96);
  box-shadow:
    0 34px 72px rgba(40, 60, 50, 0.2),
    inset 0 1px 0 rgba(255, 255, 255, 0.82);
}

.search-panel::before {
  content: '';
  position: absolute;
  inset: 10px 20px -18px;
  z-index: -1;
  border-radius: inherit;
  background: rgba(40, 60, 50, 0.1);
  filter: blur(22px);
}

.search-panel :deep(.ant-input-search) {
  width: 100%;
  border-radius: var(--az-radius-pill);
  overflow: hidden;
}

.search-panel :deep(.ant-input-search .ant-input-group),
.search-panel :deep(.ant-input-search .ant-input-wrapper) {
  border-radius: inherit;
  overflow: hidden;
}

.search-panel :deep(.ant-input-search .ant-input),
.search-panel :deep(.ant-input-search .ant-input-affix-wrapper) {
  border-start-start-radius: var(--az-radius-pill) !important;
  border-end-start-radius: var(--az-radius-pill) !important;
  border-start-end-radius: 0 !important;
  border-end-end-radius: 0 !important;
}

.search-panel :deep(.ant-input-search .ant-input-group-addon:last-child) {
  border-start-end-radius: var(--az-radius-pill);
  border-end-end-radius: var(--az-radius-pill);
  overflow: hidden;
}

.search-panel :deep(.ant-input-search-button) {
  border-start-end-radius: var(--az-radius-pill) !important;
  border-end-end-radius: var(--az-radius-pill) !important;
  border-start-start-radius: 0 !important;
  border-end-start-radius: 0 !important;
}

.resource-types,
.category-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.sub-category-row {
  margin-top: 10px;
  padding-top: 10px;
  border-top: 1px solid rgba(255, 255, 255, 0.4);
}

.sub-row-fade-enter-active,
.sub-row-fade-leave-active {
  transition: all 0.25s var(--az-ease-soft);
  overflow: hidden;
}
.sub-row-fade-enter-from,
.sub-row-fade-leave-to {
  opacity: 0;
  max-height: 0;
  margin-top: 0;
  padding-top: 0;
}
.sub-row-fade-enter-to,
.sub-row-fade-leave-from {
  opacity: 1;
  max-height: 120px;
}

.type-item,
.category-pill {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.pill-icon {
  font-size: 14px;
}

.pill-count {
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: rgba(127, 155, 138, 0.22);
  color: var(--az-accent-strong);
  font-size: 11px;
  line-height: 18px;
  text-align: center;
}

.sub-pill {
  font-size: 13px;
  min-height: 28px;
  padding: 0 12px;
  background: rgba(127, 155, 138, 0.08);
}

.type-item:hover,
.category-pill:hover {
  transform: translateY(-2px);
}

.type-item.active,
.type-item.active-soft,
.category-pill.active,
.category-pill:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.78);
  box-shadow: 0 10px 24px rgba(40, 60, 50, 0.08);
}

.type-item.disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.filter-panel {
  margin: 0 0 34px;
  padding: 18px;
  border-radius: 28px;
  border: 1px solid rgba(255, 255, 255, 0.72);
  box-shadow:
    0 18px 44px rgba(40, 60, 50, 0.1),
    inset 0 1px 0 rgba(255, 255, 255, 0.58);
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
  position: relative;
  z-index: 10;
}

.filter-panel:hover {
  transform: translateY(-4px);
  border-color: rgba(255, 255, 255, 0.9);
  box-shadow:
    0 26px 58px rgba(40, 60, 50, 0.16),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
}

#homePage .tag-bar {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid rgba(255, 255, 255, 0.4);
}

.tag-label {
  flex: 0 0 auto;
  color: var(--az-text-tertiary);
  font-size: 13px;
  line-height: 34px;
}

.tag-pills-wrap {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.tag-pills {
  display: flex;
  flex-wrap: nowrap;
  gap: 8px;
  align-items: center;
  overflow: hidden;
}

.tag-pill {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
  display: inline-flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
}

.tag-pill:hover {
  transform: translateY(-2px);
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.78);
  box-shadow: 0 10px 24px rgba(40, 60, 50, 0.08);
}

.tag-pill.active {
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.16);
  border-color: rgba(127, 155, 138, 0.35);
  box-shadow: 0 10px 24px rgba(40, 60, 50, 0.08);
  font-weight: 500;
}

.tag-color-dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
}

.tag-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.tag-selected-count {
  font-size: 11px;
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.12);
  padding: 2px 8px;
  border-radius: var(--az-radius-pill);
  white-space: nowrap;
}

.content-toolbar {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-end;
  margin-bottom: 18px;
}

.content-toolbar p {
  margin: 8px 0 0;
}

.toolbar-stats {
  color: var(--az-text-tertiary);
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 14px;
  margin-top: 24px;
  padding: 14px 18px;
  border-radius: 22px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

.pagination-wrap:hover {
  transform: translateY(-4px);
  border-color: rgba(255, 255, 255, 0.9);
  box-shadow:
    0 24px 52px rgba(40, 60, 50, 0.14),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
}

.pagination-wrap :deep(.ant-pagination) {
  display: flex;
  align-items: center;
  justify-content: center;
}

.pagination-wrap :deep(.ant-pagination-item),
.pagination-wrap :deep(.ant-pagination-prev),
.pagination-wrap :deep(.ant-pagination-next) {
  transition:
    transform 220ms var(--az-ease-soft),
    box-shadow 220ms ease;
}

.pagination-wrap :deep(.ant-pagination-item:hover),
.pagination-wrap :deep(.ant-pagination-prev:hover),
.pagination-wrap :deep(.ant-pagination-next:hover) {
  transform: translateY(-2px);
}

.pagination-wrap :deep(.ant-pagination-item-active) {
  border-color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.16);
  box-shadow: 0 10px 22px rgba(95, 127, 109, 0.14);
}

.page-jump-btn {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.page-jump-btn:not(:disabled):hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-2px);
}

.page-jump-btn:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

@media (max-width: 1080px) {
  .hero {
    grid-template-columns: 1fr;
  }

  .hero-preview {
    display: none;
  }

  .search-panel {
    grid-template-columns: 1fr;
    margin-top: 16px;
    width: 100%;
  }
}

@media (max-width: 640px) {
  .hero {
    padding: 26px;
    border-radius: 28px;
  }

  .hero-actions,
  .content-toolbar {
    align-items: stretch;
    flex-direction: column;
  }
}
</style>
