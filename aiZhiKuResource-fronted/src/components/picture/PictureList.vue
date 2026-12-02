<template>
  <div class="picture-list">
    <!-- 图片列表 -->
    <ResourceListLayout
      :items="resourceList"
      :waterfall="waterfall"
      :loading="loading"
    >
      <template #default="{ item: resource }">
        <article
          class="resource-card az-glass az-card-hover"
          :class="{ 'gallery-card': waterfall }"
          :style="waterfall ? { '--gallery-cover-ratio': resource.coverRatio } : undefined"
          :tabindex="waterfall ? 0 : undefined"
          @keydown.enter.self="doClickPicture(resource.raw)"
          @click="doClickPicture(resource.raw)"
        >
          <div class="cover-wrap">
            <img
              :alt="resource.title"
              :src="resource.coverUrl"
              loading="lazy"
            />
            <div class="cover-gradient"></div>
            <div class="type-pill">{{ resourceTypeMap[resource.type] }}</div>
            <div class="meta-pill">{{ resource.metaText }}</div>
            <div class="cover-info">
              <h3>{{ resource.title }}</h3>
              <p>{{ resource.description }}</p>
            </div>
          </div>

          <div class="card-body">
            <h3 v-if="waterfall" class="gallery-title">{{ resource.title }}</h3>
            <div class="author-line">
              <a-avatar :size="28" :src="resource.authorAvatar" />
              <span class="author-name">{{ resource.authorName }}</span>
              <div v-if="showOp" class="card-actions" @click.stop>
                <a-tooltip title="搜索" v-if="canSearch">
                  <button class="action-btn" @click="doSearch(resource.raw, $event)">
                    <SearchOutlined />
                  </button>
                </a-tooltip>
                <a-tooltip title="分享">
                  <button class="action-btn" @click="doShare(resource.raw, $event)">
                    <ShareAltOutlined />
                  </button>
                </a-tooltip>
                <a-tooltip v-if="canEdit" :title="getEditTooltip(resource.raw)">
                  <button class="action-btn" @click="doEdit(resource.raw, $event)">
                    <EditOutlined />
                  </button>
                </a-tooltip>
                <a-popconfirm
                  v-if="canDelete"
                  title="确定要删除该图片吗？"
                  ok-text="确定"
                  cancel-text="取消"
                  @confirm="doDelete(resource.raw)"
                >
                  <a-tooltip title="删除">
                    <button class="action-btn danger" @click="$event.stopPropagation()">
                      <DeleteOutlined />
                    </button>
                  </a-tooltip>
                </a-popconfirm>
              </div>
            </div>
            <div class="tag-line">
              <span v-if="isCategoryEnabled(resource.raw.categoryId) && resource.category" class="category-tag">
                <svg class="tag-icon" viewBox="0 0 1024 1024" width="12" height="12">
                  <path d="M512 64L960 512l-448 448L64 512 512 64z m0 134.4L198.4 512 512 825.6 825.6 512 512 198.4z" fill="currentColor"/>
                  <path d="M512 384a128 128 0 1 0 0 256 128 128 0 0 0 0-256z" fill="currentColor"/>
                </svg>
                {{ resource.category }}
              </span>
              <span v-for="tag in resource.tags.slice(0, 3)" :key="tag" class="tag-item">
                <svg class="tag-icon" viewBox="0 0 1024 1024" width="10" height="10">
                  <path d="M878.4 107.2H618c-22.4 0-44 9.6-59.2 24.8L145.6 545.6c-32 32-32 83.2 0 115.2l276 276c32 32 83.2 32 115.2 0l413.6-413.6c15.2-15.2 24.8-36.8 24.8-59.2V169.6c0-34.4-28-62.4-62.4-62.4zM704 352a96 96 0 1 1 0-192 96 96 0 0 1 0 192z" fill="currentColor"/>
                </svg>
                {{ tag }}
              </span>
            </div>
          </div>
        </article>
      </template>
    </ResourceListLayout>
    <ShareModal ref="shareModalRef" title="分享资源" :link="shareLink || ''" />
  </div>
</template>

<script setup lang="ts">
import ResourceListLayout from '@/components/resource/ResourceListLayout.vue'
import { useRouter } from 'vue-router'
import {
  DeleteOutlined,
  EditOutlined,
  SearchOutlined,
  ShareAltOutlined,
} from '@ant-design/icons-vue'
import { deletePicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import { computed, onMounted, ref } from 'vue'
import ShareModal from '@/components/ShareModal.vue'
import { pictureListToResourceCards } from '@/utils/resourceAdapter'
import type { ResourceType } from '@/types/resource'
import { listCategoryForUser } from '@/api/categoryController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

// ========== 启用分类集合（用于判断分类是否可用） ==========
const enabledCategoryIds = ref<Set<number>>(new Set())

const loadEnabledCategories = async () => {
  const res = await listCategoryForUser()
  if (res.data.code === 0 && res.data.data) {
    const ids = new Set<number>()
    const walk = (nodes: any[]) => {
      for (const n of nodes) {
        ids.add(n.id)
        if (n.children?.length) walk(n.children)
      }
    }
    walk(res.data.data)
    enabledCategoryIds.value = ids
  }
}

/** 分类是否启用 */
const isCategoryEnabled = (categoryId?: number | null) => {
  if (!categoryId) return false
  return enabledCategoryIds.value.has(categoryId)
}

onMounted(() => {
  loadEnabledCategories()
})

interface Props {
  dataList?: API.PictureVO[]
  loading?: boolean
  waterfall?: boolean
  showOp?: boolean
  canSearch?: boolean
  canEdit?: boolean
  canDelete?: boolean
  /** 当前所在空间 ID（用于在团队空间中识别跨空间共享进来的私人图片） */
  currentSpaceId?: number | string
  /** 当前是否处于团队空间 */
  isTeamSpace?: boolean
  onReload?: () => void
}
/*
使用 withDefaults：宽松（有默认值可不传）当组件有合理的默认行为时（如你的 PictureList，默认不显示操作按钮）
使用 defineProps：严格（可选需加 ?）当所有配置都应由父组件明确指定时
 */

const props = withDefaults(defineProps<Props>(), {
  dataList: () => [],
  loading: false,
  showOp: false,
  canSearch: false,
  canEdit: false,
  canDelete: false,
  isTeamSpace: false,
})

const router = useRouter()
const loginUserStore = useLoginUserStore()
const resourceList = computed(() => pictureListToResourceCards(props.dataList))
const resourceTypeMap: Record<ResourceType, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
  template: '模板',
  material: '素材',
  ai: 'AI',
}

// 跳转至图片详情页
const doClickPicture = (picture: API.PictureVO) => {
  router.push({
    path: `/picture/${picture.id}`,
  })
}

// 搜索
const doSearch = (picture: API.PictureVO, e: MouseEvent) => {
  // // 阻止冒泡
  e.stopPropagation()
  // // 打开新的页面
  // window.open(`/search_picture?pictureId=${picture.id}`)
  // 使用路由跳转到搜索页面（当前窗口）
  router.push({
    path: '/search_picture',
    query: { pictureId: picture.id }
  })
}
/** 判断图片是否是从私人空间跨空间共享到当前团队空间的资源 */
const isSharedFromPrivate = (picture: API.PictureVO) => {
  return (
    props.isTeamSpace &&
    props.currentSpaceId != null &&
    picture.spaceId != null &&
    String(picture.spaceId) !== String(props.currentSpaceId)
  )
}

/** 判断当前登录用户是否为图片原属主 */
const isPictureOwner = (picture: API.PictureVO) => {
  const loginUserId = loginUserStore.loginUser.id
  return loginUserId != null && picture.userId != null && String(loginUserId) === String(picture.userId)
}

/** 获取编辑按钮悬停提示（区分原生团队图与私人空间共享图） */
const getEditTooltip = (picture: API.PictureVO) => {
  if (!isSharedFromPrivate(picture)) {
    return '编辑'
  }
  return isPictureOwner(picture)
    ? '来自私人空间的共享图片，不支持团队协同编辑（仅原图所有人可按私人空间单人编辑）'
    : '来自私人空间的共享图片，不支持团队协同编辑'
}

// 编辑
const doEdit = (picture: API.PictureVO, e: MouseEvent) => {
  e.stopPropagation()
  if (isSharedFromPrivate(picture)) {
    if (!isPictureOwner(picture)) {
      message.warning('共享到团队空间的私人图片不支持协同编辑，仅原图所有人可编辑')
      return
    }
    message.info('该图片来自私人空间共享，不支持团队协同编辑，已按私人空间单人模式打开')
  }
  router.push({
    path: '/add_picture',
    query: {
      id: picture.id,
      spaceId: picture.spaceId,
    },
  })
}

// 删除
const doDelete = async (picture: API.PictureVO) => {
  const id = picture.id
  if (!id) {
    return
  }
  const res = await deletePicture({ id: Number(id) })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 让外层刷新
    props.onReload?.()
  } else {
    message.error('删除失败')
  }
}

// ----- 分享操作 ----
const shareModalRef = ref()
// 分享链接
const shareLink = ref<string>()
// 分享
const doShare = (picture: API.PictureVO, e: MouseEvent) => {
  // 阻止冒泡，避免触发点击图片事件
  e.stopPropagation()
  // 生成分享链接，这样写的好处是，当项目上线后，可以自动适配域名和协议（http或https）
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}

</script>

<style scoped>
.picture-list :deep(.ant-list-item) {
  height: 100%;
}

.resource-card {
  position: relative;
  height: 100%;
  overflow: hidden;
  border-radius: 28px;
  cursor: pointer;
}

.cover-wrap {
  position: relative;
  height: 238px;
  overflow: hidden;
  border-radius: 26px 26px 18px 18px;
  background: var(--az-surface-muted);
}

.cover-wrap img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 520ms var(--az-ease-soft), filter 520ms ease;
}

.resource-card:hover .cover-wrap img {
  transform: scale(1.05);
  filter: saturate(1.08);
}

.cover-gradient {
  position: absolute;
  inset: 0;
  background:
    linear-gradient(to top, rgba(18, 28, 22, 0.62), transparent 58%),
    linear-gradient(to bottom, rgba(18, 28, 22, 0.18), transparent 38%);
}

.type-pill,
.meta-pill {
  position: absolute;
  top: 14px;
  display: inline-flex;
  align-items: center;
  min-height: 28px;
  padding: 0 10px;
  border-radius: var(--az-radius-pill);
  color: #fff;
  font-size: 12px;
  background: rgba(18, 28, 22, 0.34);
  backdrop-filter: blur(14px);
}

.type-pill {
  left: 14px;
}

.meta-pill {
  right: 14px;
}

.cover-info {
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: 16px;
  color: #fff;
}

.cover-info h3 {
  margin: 0;
  overflow: hidden;
  color: #fff;
  font-size: 18px;
  font-weight: 800;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cover-info p {
  display: -webkit-box;
  margin: 6px 0 0;
  overflow: hidden;
  color: rgba(255, 255, 255, 0.78);
  font-size: 12px;
  line-height: 1.5;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.card-body {
  padding: 16px;
}

.author-line {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.author-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.tag-icon {
  flex-shrink: 0;
  opacity: 0.7;
}

.category-tag {
  max-width: 130px;
  min-height: 24px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0 10px;
  overflow: hidden;
  border-radius: var(--az-radius-pill);
  color: var(--az-accent-strong);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: rgba(127, 155, 138, 0.14);
  border: 1px solid rgba(127, 155, 138, 0.25);
}

.tag-item {
  max-width: 100px;
  min-height: 20px;
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 0 8px;
  overflow: hidden;
  border-radius: var(--az-radius-pill);
  color: var(--az-text-tertiary);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: rgba(255, 255, 255, 0.4);
  border: 1px solid var(--az-border-subtle);
}

.card-actions {
  display: flex;
  gap: 6px;
  margin-left: auto;
}

.action-btn {
  width: 34px;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--az-border-subtle);
  border-radius: 13px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.action-btn:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.84);
  transform: translateY(-2px);
}

.action-btn.danger:hover {
  color: var(--az-danger);
}
</style>
