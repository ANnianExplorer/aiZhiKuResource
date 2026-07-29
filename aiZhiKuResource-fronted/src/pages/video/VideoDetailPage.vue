<template>
  <div id="videoDetailPage" class="az-page">
    <div
      class="detail-bg"
      :style="{ backgroundImage: `url(${detailCoverUrl})` }"
    />

    <section class="detail-shell">
      <div class="player-panel az-glass">
        <div class="top-actions">
          <a-button shape="round" @click="goBack">
            <template #icon><BackwardFilled /></template>
            返回
          </a-button>
          <div class="action-group">
            <a-button shape="round" @click="doShare">
              <template #icon><ShareAltOutlined /></template>
              分享
            </a-button>
          </div>
        </div>

        <VideoPlayer
          :play-url="video.playUrl"
          :transcode-status="video.transcodeStatus"
          :transcode-mode="video.transcodeMode"
        />
      </div>

      <aside class="info-panel az-glass">
        <span class="video-badge">
          视频{{ video.fileFormat ? ' · ' + video.fileFormat.toUpperCase() : '' }}
        </span>
        <h1>{{ video.title ?? '未命名视频' }}</h1>
        <p class="intro">{{ video.description ?? '暂无简介' }}</p>

        <div class="author-card">
          <a-avatar :size="36" :src="video.user?.userAvatar" />
          <div>
            <span>资源作者</span>
            <strong>{{ video.user?.userName || '匿名用户' }}</strong>
          </div>
        </div>

        <div class="tag-list">
          <a-breadcrumb v-if="categoryPath.length" class="category-breadcrumb">
            <a-breadcrumb-item v-for="(item, idx) in categoryPath" :key="item.id">
              <span :class="idx === categoryPath.length - 1 ? 'crumb-current' : 'crumb-parent'">
                <span v-if="item.icon" class="crumb-icon">{{ item.icon }}</span>
                {{ item.name }}
              </span>
            </a-breadcrumb-item>
          </a-breadcrumb>
          <template v-if="resourceTags.length">
            <span
              v-for="tag in resourceTags"
              :key="tag.id"
              class="tag-item tag-clickable"
              :style="tag.color ? { borderColor: tag.color + '40', background: tag.color + '12' } : {}"
              @click="goTagSearch(tag.name)"
            >
              <span v-if="tag.icon" class="tag-icon">{{ tag.icon }}</span>
              <span v-if="tag.color" class="tag-dot" :style="{ backgroundColor: tag.color }" />
              {{ tag.name }}
            </span>
          </template>
          <span v-else class="tag-empty">暂无标签</span>
        </div>

        <div class="video-meta-grid">
          <div class="info-item">
            <span>格式</span>
            <strong>{{ video.fileFormat?.toUpperCase() ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>时长</span>
            <strong>{{ formatDuration(video.duration) }}</strong>
          </div>
          <div class="info-item">
            <span>分辨率</span>
            <strong>{{ video.width && video.height ? `${video.width}×${video.height}` : '-' }}</strong>
          </div>
          <div class="info-item">
            <span>大小</span>
            <strong>{{ formatSize(video.fileSize) }}</strong>
          </div>
        </div>

        <div v-if="video.visibility" class="visibility-badge" :class="`visibility-${video.visibility}`">
          <span class="vis-icon">🔒</span>
          <span>{{ RESOURCE_VISIBILITY_MAP[video.visibility] || video.visibility }}</span>
        </div>

        <div class="owner-actions">
          <a-button v-if="canEdit" @click="doEdit">
            <template #icon><EditOutlined /></template>
            编辑信息
          </a-button>
          <a-button
            v-if="canShareToTeamSpace"
            type="primary"
            ghost
            @click="shareSpaceVisible = true"
          >
            <template #icon><SendOutlined /></template>
            共享到团队空间
          </a-button>
          <a-button
            v-if="isAlreadySharedToTeamSpace"
            @click="onCancelTeamShare"
          >
            <template #icon><StopOutlined /></template>
            取消共享到团队空间
          </a-button>
          <a-popconfirm
            v-if="canDelete"
            title="确定要删除该视频吗？"
            ok-text="确定删除"
            cancel-text="取消"
            @confirm="doDelete"
          >
            <a-button danger>
              <template #icon><DeleteOutlined /></template>
              删除视频
            </a-button>
          </a-popconfirm>
        </div>

        <div class="interaction-section" v-if="video.id">
          <div class="interaction-label">
            <span class="label-dot" />
            互动
          </div>
          <InteractionBar
            :target-type="RESOURCE_TYPE.VIDEO"
            :target-id="video.id"
            :author-id="video.user?.id"
          />
        </div>
      </aside>
    </section>

    <section class="detail-extension">
      <CommentPanel v-if="video.id" :target-type="RESOURCE_TYPE.VIDEO" :target-id="video.id" />
    </section>

    <ShareModal ref="shareModalRef" title="分享视频" :link="shareLink || ''" />
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      biz-type="video"
      :biz-id="video.id"
      :source-space-id="video.spaceId"
      :resource-title="video.title || ''"
      :visibility="video.visibility"
      :review-status="video.reviewStatus"
      @close="shareSpaceVisible = false"
      @submitted="shareSpaceVisible = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { useRoute } from 'vue-router'
import router from '@/router'
import {
  BackwardFilled,
  ShareAltOutlined,
  EditOutlined,
  DeleteOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import { checkCrossSpaceShare } from '@/api/workflowController'
import VideoPlayer from '@/components/video/player/VideoPlayer.vue'
import InteractionBar from '@/components/resource/InteractionBar.vue'
import CommentPanel from '@/components/resource/CommentPanel.vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { RESOURCE_TYPE, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import { getVideoVoById, deleteVideo } from '@/api/videoController'
import { listCategoryForUser } from '@/api/categoryController'
const route = useRoute()

const video = ref<API.VideoVO>({})
const resourceTags = ref<API.TagVO[]>([])
const categoryTree = ref<API.CategoryUserVO[]>([])
const shareModalRef = ref()
const shareLink = ref<string>()
const shareSpaceVisible = ref(false)
const crossSpaceShareInfo = ref<API.CrossSpaceShareCheckVO>({})
const canShareToTeamSpace = computed(() => {
  return !!video.value.spaceId && video.value.id != null && !crossSpaceShareInfo.value.shared
})
const isAlreadySharedToTeamSpace = computed(() => {
  return !!video.value.spaceId && video.value.id != null && crossSpaceShareInfo.value.shared
})
const findCategoryPath = (
  nodes: API.CategoryUserVO[],
  targetId: number,
  path: API.CategoryUserVO[] = [],
): API.CategoryUserVO[] => {
  for (const node of nodes) {
    const cur = [...path, node]
    if (node.id === targetId) return cur
    if (node.children?.length) {
      const found = findCategoryPath(node.children, targetId, cur)
      if (found.length) return found
    }
  }
  return []
}

const categoryPath = computed(() => {
  const cid = video.value.categoryId
  if (!cid || !categoryTree.value.length) return []
  return findCategoryPath(categoryTree.value, cid)
})

const detailCoverUrl = computed(() => video.value.thumbnailUrl || '')

// Sa-Token 空间权限（对齐 PictureDetailPage）
const permissionList = computed(() => video.value.permissionList ?? [])
const canEdit = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_EDIT)
const canDelete = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_DELETE)

const formatDuration = (seconds?: number) => {
  if (!seconds) return '-'
  const m = Math.floor(seconds / 60)
  const s = seconds % 60
  return `${m}:${s.toString().padStart(2, '0')}`
}

const formatSize = (bytes?: number) => {
  if (!bytes) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

const loadVideo = async () => {
  const id = route.params.id as unknown as number
  if (!id) return
  const res = await getVideoVoById({ id })
  if (res.data.code === 0 && res.data.data) {
    video.value = res.data.data
    if (res.data.data.tags) {
      resourceTags.value = res.data.data.tags.map((t) => (typeof t === 'string' ? { name: t } : t)) as API.TagVO[]
    }
    fetchCrossSpaceShareCheck()
  } else {
    message.error('视频不存在或无权访问')
  }
}

const fetchCrossSpaceShareCheck = async () => {
  if (!video.value.id) return
  try {
    const res = await checkCrossSpaceShare({ bizType: 'video', bizId: video.value.id })
    if (res.data.code === 0 && res.data.data) {
      crossSpaceShareInfo.value = res.data.data
    }
  } catch {
    // 降级
  }
}

const onCancelTeamShare = () => {
  message.info('取消共享到团队空间功能开发中')
}

const loadCategoryTree = async () => {
  try {
    const res = await listCategoryForUser()
    if (res.data.code === 0 && res.data.data) {
      categoryTree.value = res.data.data
    }
  } catch { /* 容错 */ }
}

const goBack = () => router.back()
const doShare = () => {
  shareLink.value = window.location.href
  shareModalRef.value?.openModal()
}
const doEdit = () => router.push({ path: '/add_video', query: { id: video.value.id } })
const doDelete = async () => {
  const res = await deleteVideo({ id: video.value.id! })
  if (res.data.code === 0) {
    message.success('已删除')
    router.push('/')
  } else {
    message.error('删除失败，' + res.data.message)
  }
}
const goTagSearch = (name?: string) => {
  if (name) router.push({ path: '/video', query: { tag: name } })
}

onMounted(() => {
  loadVideo()
  loadCategoryTree()
})
</script>

<style scoped>
#videoDetailPage {
  position: relative;
  padding-bottom: 40px;
}

.detail-bg {
  position: fixed;
  inset: 0;
  z-index: 0;
  background-position: center;
  background-size: cover;
  opacity: 0.13;
  filter: blur(38px) saturate(1.2);
  transform: scale(1.08);
  pointer-events: none;
}

.detail-shell {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  align-items: start;
}

.player-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
  padding: 18px;
  border-radius: 28px;
}

.top-actions {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.action-group {
  display: flex;
  gap: 8px;
}

.info-panel {
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 22px;
  border-radius: 28px;
  height: fit-content;
}

.video-badge {
  display: inline-block;
  padding: 4px 14px;
  border-radius: var(--az-radius-pill);
  font-size: 12px;
  font-weight: 700;
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.15);
  width: fit-content;
}

.info-panel h1 {
  margin: 0;
  font-size: 24px;
  color: var(--az-text-primary);
}

.intro {
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.7;
}

.author-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
}

.author-card div {
  display: flex;
  flex-direction: column;
}

.author-card span {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.author-card strong {
  color: var(--az-text-primary);
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.tag-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 10px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  font-size: 12px;
  color: var(--az-text-secondary);
  cursor: default;
}

.tag-clickable {
  cursor: pointer;
}

.tag-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.tag-empty {
  color: var(--az-text-tertiary);
  font-size: 13px;
}

.video-meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 12px;
  padding: 14px 0;
}

.info-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.info-item span {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.info-item strong {
  font-size: 15px;
  color: var(--az-text-primary);
}

.visibility-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  margin-top: 12px;
  border-radius: var(--az-radius-pill);
  font-size: 12px;
  font-weight: 600;
  width: fit-content;
  cursor: default;
  transition: transform 0.2s ease, box-shadow 0.2s ease;
}
.visibility-badge:hover {
  transform: translateY(-1px);
  box-shadow: 0 3px 12px rgba(0, 0, 0, 0.1);
}
.vis-icon { font-size: 14px; }
.visibility-shared { background: rgba(72, 199, 142, 0.15); color: #1f7a4e; border: 1px solid rgba(72, 199, 142, 0.3); }
.visibility-team { background: rgba(72, 124, 199, 0.15); color: #1f5a7a; border: 1px solid rgba(72, 124, 199, 0.3); }
.visibility-private { background: rgba(150, 150, 150, 0.12); color: #666; border: 1px solid rgba(150, 150, 150, 0.25); }

.owner-actions {
  display: grid;
  grid-template-columns: 1fr;
  gap: 8px;
}

.category-breadcrumb {
  width: 100%;
}

.crumb-current {
  font-weight: 600;
  color: var(--az-text-primary);
}

.crumb-parent {
  color: var(--az-text-secondary);
}

.crumb-icon {
  margin-right: 4px;
}

.interaction-section {
  margin-top: 4px;
}

.interaction-label {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
  font-size: 13px;
  color: var(--az-text-secondary);
}

.label-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--az-accent-strong);
}

.detail-extension {
  position: relative;
  z-index: 1;
  margin-top: 16px;
}

@media (max-width: 960px) {
  .detail-shell {
    grid-template-columns: 1fr;
  }
}
</style>
