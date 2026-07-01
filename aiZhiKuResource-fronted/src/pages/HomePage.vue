<template>
  <div id="homePage" class="az-page">
    <section class="hero az-glass">
      <div class="hero-content">
        <span class="az-pill">AI 智库资源空间</span>
        <h1>发现、沉淀和共享你的灵感资源</h1>
        <p>
          从图片素材开始，逐步扩展到文档、视频、模板和 AI 知识资源。
          让个人空间和团队空间成为可探索的资料馆。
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
            <strong>{{ dataList[0]?.name || '高质量资源封面' }}</strong>
          </div>
        </div>
        <div class="floating-stat">
          <strong>{{ total }}</strong>
          <span>已收录资源</span>
        </div>
      </div>
    </section>

    <section class="search-panel az-glass">
      <a-input-search
        v-model:value="searchParams.searchText"
        placeholder="搜索图片、文档、视频、模板或灵感合集"
        enter-button="搜索"
        size="large"
        @search="doSearch"
      />
      <div class="resource-types">
        <button class="type-item active">全部</button>
        <button class="type-item active-soft">图片</button>
        <button class="type-item disabled">视频</button>
        <button class="type-item disabled">文档</button>
        <button class="type-item disabled">模板</button>
        <button class="type-item disabled">AI 资源</button>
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
        <p class="az-muted">基于当前图片资源接口展示，后续将接入视频、文档和热点排序。</p>
      </div>
      <div class="toolbar-stats">
        <span>{{ searchParams.current || 1 }} / {{ totalPages || 1 }}</span>
      </div>
    </section>

    <PictureList :dataList="dataList" :loading="loading" :show-op="true" />

    <div class="pagination-wrap az-glass">
      <button class="page-jump-btn" :disabled="(searchParams.current || 1) <= 1" @click="onPageChange((searchParams.current || 1) - 1, searchParams.pageSize || 12)">
        上一页
      </button>
      <a-pagination
        v-model:current="searchParams.current"
        v-model:pageSize="searchParams.pageSize"
        :total="total"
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
import { listCategoryForUser } from '@/api/categoryController'
import { listTags } from '@/api/tagController'
import { message } from 'ant-design-vue'
import PictureList from '@/components/picture/PictureList.vue'
import TagExplorer from '@/components/tag/TagExplorer.vue'
import { useRoute } from 'vue-router'
import defaultLogo from '@/assets/logo.png'

const route = useRoute()

// 定义数据
const dataList = ref<API.PictureVO[]>([])
const total = ref(0)
const loading = ref(true)
const resourceSectionRef = ref<HTMLElement | null>(null)

const heroImage = computed(() => dataList.value[0]?.thumbnailUrl || dataList.value[0]?.url || defaultLogo)
const totalPages = computed(() => Math.ceil(total.value / (searchParams.pageSize || 12)))
const showPaginationTotal = (totalCount: number) => {
  return `第 ${searchParams.current || 1} / ${totalPages.value || 1} 页 · 共 ${totalCount} 条`
}

// 搜索条件
const searchParams = reactive<API.PictureQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend',
})

// 获取数据
const fetchData = async () => {
  loading.value = true
  const params: API.PictureQueryRequest = {
    ...searchParams,
    tags: [] as string[],
  }
  // 分类过滤：优先用 categoryId，回退到 category 名称字符串
  if (selectedCategoryId.value !== null) {
    const name = findCategoryName(categoryTree.value, selectedCategoryId.value)
    if (name) params.category = name
  } else if (selectedParentId.value !== null) {
    const name = findCategoryName(categoryTree.value, selectedParentId.value)
    if (name) params.category = name
  }
  // 标签过滤：多标签 AND
  if (selectedTagIds.value.size > 0) {
    params.tags = tagList.value
      .filter((t) => t.id && selectedTagIds.value.has(t.id))
      .map((t) => t.name!)
  }
  const res = await getPictureVoList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
  loading.value = false
}

// 页面加载：先恢复标签选中态，再搜索（保证 URL query.tag 生效）
onMounted(async () => {
  await getTagCategoryOptions()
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
    listTags({ current: 1, pageSize: 50, status: 1 }),
  ])
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
  }
  if (tagRes.data.code === 0 && tagRes.data.data) {
    tagList.value = (tagRes.data.data as any).records ?? []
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

.search-panel :deep(.ant-input-search-button) {
  border-radius: 0 var(--az-radius-md) var(--az-radius-md) 0 !important;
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
