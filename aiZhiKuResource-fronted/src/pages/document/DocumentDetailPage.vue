<template>
  <div id="documentDetailPage" class="az-page">
    <div
      class="detail-bg"
      :style="{ backgroundImage: `url(${detailCoverUrl})` }"
    />

    <section class="detail-shell">
      <div class="preview-panel az-glass">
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
            <a-button type="primary" shape="round" @click="doDownload">
              <template #icon><DownloadOutlined /></template>
              下载
            </a-button>
          </div>
        </div>

        <DocumentPreview
          v-if="doc.id"
          :preview-url="previewUrl"
          :format="doc.fileFormat"
          :title="doc.title"
          @download="doDownload"
        />
      </div>

      <aside class="info-panel az-glass">
        <span class="doc-badge" :class="badgeClass">文档 · {{ formatLabel }}</span>
        <h1>{{ doc.title ?? '未命名文档' }}</h1>
        <p class="intro">{{ doc.description ?? '暂无简介' }}</p>

        <div class="author-card">
          <a-avatar :size="36" :src="doc.user?.userAvatar" />
          <div>
            <span>资源作者</span>
            <strong>{{ doc.user?.userName || '匿名用户' }}</strong>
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

        <div class="doc-meta-grid">
          <div class="info-item">
            <span>格式</span>
            <strong>{{ doc.fileFormat?.toUpperCase() ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>页数</span>
            <strong>{{ doc.pageCount ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>字数</span>
            <strong>{{ doc.wordCount ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>大小</span>
            <strong>{{ formatSize(doc.fileSize) }}</strong>
          </div>
        </div>

        <div v-if="doc.visibility" class="visibility-badge" :class="`visibility-${doc.visibility}`">
          <span class="vis-icon">🔒</span>
          <span>{{ RESOURCE_VISIBILITY_MAP[doc.visibility] || doc.visibility }}</span>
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
            title="确定要删除该文档吗？"
            ok-text="确定"
            cancel-text="取消"
            @confirm="doDelete"
          >
            <a-button danger>
              <template #icon><DeleteOutlined /></template>
              删除
            </a-button>
          </a-popconfirm>
        </div>

        <div class="interaction-section" v-if="doc.id">
          <div class="interaction-label">
            <span class="label-dot" />
            互动
          </div>
          <InteractionBar
            :target-type="RESOURCE_TYPE.DOCUMENT"
            :target-id="doc.id"
            :author-id="doc.user?.id"
          />
        </div>
      </aside>
    </section>

    <section class="detail-extension">
      <div class="extension-left">
        <CommentPanel v-if="doc.id" :target-type="RESOURCE_TYPE.DOCUMENT" :target-id="doc.id" />
      </div>
    </section>

    <ShareModal ref="shareModalRef" title="分享文档" :link="shareLink || ''" />
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      biz-type="document"
      :biz-id="doc.id"
      :source-space-id="doc.spaceId"
      :resource-title="doc.title || ''"
      :visibility="doc.visibility"
      :review-status="doc.reviewStatus"
      @close="shareSpaceVisible = false"
      @submitted="shareSpaceVisible = false"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  BackwardFilled,
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  ShareAltOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import { checkCrossSpaceShare } from '@/api/workflowController'
import { deleteDocument, getDocumentDownloadUrl, getDocumentPreviewUrl, getDocumentVoById } from '@/api/documentController'
import { listCategoryForUser } from '@/api/categoryController'
import DocumentPreview from '@/components/document/preview/DocumentPreview.vue'
import InteractionBar from '@/components/resource/InteractionBar.vue'
import CommentPanel from '@/components/resource/CommentPanel.vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { RESOURCE_TYPE, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'
import { formatSize } from '@/utils'
import { getDocumentCoverUrl } from '@/utils/documentCover'
import router from '@/router'
import '@/components/document/document.css'

const props = defineProps<{ id: string | number }>()
const route = useRoute()

const loginUserStore = useLoginUserStore()
const doc = ref<API.DocumentVO>({})
const previewUrl = ref<string>()
const categoryTree = ref<API.CategoryUserVO[]>([])
const resourceTags = ref<API.TagVO[]>([])
const shareModalRef = ref()
const shareLink = ref<string>()
const shareSpaceVisible = ref(false)
const crossSpaceShareInfo = ref<API.CrossSpaceShareCheckVO>({})
const canShareToTeamSpace = computed(() => {
  return !!doc.value.spaceId && doc.value.id != null && !crossSpaceShareInfo.value.shared
})
const isAlreadySharedToTeamSpace = computed(() => {
  return !!doc.value.spaceId && doc.value.id != null && crossSpaceShareInfo.value.shared
})
const formatLabel = computed(() => (doc.value.fileFormat || 'DOC').toUpperCase())
const badgeClass = computed(() => `doc-badge-${(doc.value.fileFormat || 'default').toLowerCase()}`)
const detailCoverUrl = computed(() => getDocumentCoverUrl(doc.value))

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
  const cid = doc.value.categoryId
  if (!cid || !categoryTree.value.length) return []
  return findCategoryPath(categoryTree.value, cid)
})

const permissionList = computed(() => doc.value.permissionList ?? [])
const canEditBySpace = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_EDIT)
const canDeleteBySpace = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_DELETE)
const canViewBySpace = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_VIEW)

const isOwner = computed(
  () =>
    loginUserStore.loginUser?.id != null && loginUserStore.loginUser.id === doc.value.userId,
)
const isAdmin = computed(() => loginUserStore.loginUser?.userRole === ACCESS_ENUM.ADMIN)

const canEdit = computed(() =>
  doc.value.spaceId != null ? canEditBySpace.value : isOwner.value || isAdmin.value,
)
const canDelete = computed(() =>
  doc.value.spaceId != null ? canDeleteBySpace.value : isOwner.value || isAdmin.value,
)

const needsPreviewUrl = (format?: string) => {
  const value = (format || '').toLowerCase()
  return ['pdf', 'doc', 'docx', 'md', 'markdown', 'txt'].includes(value)
}

const fetchPreviewUrl = async () => {
  if (!doc.value.id || !needsPreviewUrl(doc.value.fileFormat)) {
    previewUrl.value = undefined
    return
  }
  try {
    const res = await getDocumentPreviewUrl({ id: doc.value.id })
    if (res.data.code === 0 && res.data.data) {
      previewUrl.value = res.data.data
    }
  } catch {
    previewUrl.value = undefined
  }
}

const fetchDetail = async () => {
  try {
    const res = await getDocumentVoById({ id: props.id as unknown as number })
    if (res.data.code === 0 && res.data.data) {
      doc.value = res.data.data
      resourceTags.value = res.data.data.tags ?? []
      await fetchPreviewUrl()
      fetchCrossSpaceShareCheck()
    } else {
      message.error('获取文档详情失败')
      router.push('/no404')
    }
  } catch (e: any) {
    message.error('获取文档详情失败：' + e.message)
    router.push('/no404')
  }
}

const goTagSearch = (tagName?: string) => {
  if (!tagName) return
  router.push({ path: '/document', query: { tag: tagName } })
}

const doEdit = () => {
  router.push({
    path: '/add_document',
    query: { id: doc.value.id, spaceId: doc.value.spaceId },
  })
}

const doDelete = async () => {
  if (!doc.value.id) return
  const res = await deleteDocument({ id: doc.value.id })
  if (res.data.code === 0) {
    message.success('删除成功')
    router.push(resolveBackTarget())
  } else {
    message.error('删除失败')
  }
}

const doShare = () => {
  shareLink.value = `${window.location.protocol}//${window.location.host}/document/${doc.value.id}`
  shareModalRef.value?.openModal()
}

const fetchCrossSpaceShareCheck = async () => {
  if (!doc.value.id) return
  try {
    const res = await checkCrossSpaceShare({ bizType: 'document', bizId: doc.value.id })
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

const doDownload = async () => {
  if (!doc.value.id) return
  try {
    const res = await getDocumentDownloadUrl({ id: doc.value.id })
    if (res.data.code === 0 && res.data.data) {
      window.open(res.data.data, '_blank')
      return
    }
    message.warning('获取下载链接失败')
  } catch (e: any) {
    message.warning('获取下载链接失败：' + (e.message || '未知错误'))
  }
}

const resolveBackTarget = () => {
  const from = typeof route.query.from === 'string' ? route.query.from : undefined
  if (from === 'space' && doc.value.spaceId) {
    return `/space/${doc.value.spaceId}`
  }
  if (from === 'home') {
    return '/'
  }
  if (from === 'list') {
    return '/document'
  }
  // 无来源（分享链接等）：有空间权限回空间，否则回文档广场
  if (doc.value.spaceId && canViewBySpace.value) {
    return `/space/${doc.value.spaceId}`
  }
  return '/document'
}

const goBack = () => {
  router.push(resolveBackTarget())
}

onMounted(() => {
  fetchDetail()
  listCategoryForUser().then((res) => {
    if (res.data.code === 0 && res.data.data) {
      categoryTree.value = res.data.data
    }
  })
})
</script>

<style scoped>
#documentDetailPage {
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
  align-items: stretch;
}

.preview-panel,
.info-panel {
  border-radius: 34px;
}

.preview-panel {
  min-height: calc(100vh - 190px);
  padding: 18px;
  display: flex;
  flex-direction: column;
}

.top-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 18px;
}

.action-group {
  display: flex;
  gap: 10px;
}

.info-panel {
  padding: 20px;
  display: flex;
  flex-direction: column;
}

.info-panel h1 {
  margin: 10px 0 8px;
  color: var(--az-text-primary);
  font-size: 24px;
  line-height: 1.2;
  letter-spacing: -0.03em;
}

.intro {
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 13px;
  line-height: 1.6;
}

.author-card {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.48);
  border: 1px solid var(--az-border-subtle);
}

.author-card span {
  display: block;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.author-card strong {
  display: block;
  margin-top: 2px;
  color: var(--az-text-primary);
}

.tag-list {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: 14px;
}

.tag-item {
  padding: 4px 10px;
  border-radius: var(--az-radius-pill);
  font-size: 12px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid var(--az-border-subtle);
}

.tag-clickable {
  cursor: pointer;
}

.tag-empty {
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.doc-meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
  margin-top: 16px;
}

.info-item {
  padding: 10px 12px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.45);
  border: 1px solid var(--az-border-subtle);
}

.info-item span {
  display: block;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.info-item strong {
  color: var(--az-text-primary);
}

.visibility-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 6px 14px;
  margin-top: 14px;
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
  margin-top: 16px;
}

.interaction-section {
  margin-top: auto;
  padding-top: 14px;
  border-top: 1px solid var(--az-border-subtle);
}

.interaction-label {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: var(--az-text-primary);
}

.label-dot {
  width: 6px;
  height: 6px;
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
