<template>
  <div id="pictureDetailPage" class="az-page">
    <div
      class="detail-bg"
      :style="{ backgroundImage: `url(${picture.thumbnailUrl || picture.url || ''})` }"
    ></div>

    <section class="detail-shell">
      <div class="preview-panel az-glass">
        <div class="top-actions">
          <a-button shape="round" @click="goHome">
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

        <div class="image-stage">
          <a-image :src="picture.accessUrl || picture.url" class="detail-image" />
        </div>
      </div>

      <aside class="info-panel az-glass">
        <span class="az-pill">图片资源</span>
        <h1>{{ picture.name ?? '未命名资源' }}</h1>
        <p class="intro">
          {{ picture.introduction ?? '暂无简介，后续可在这里展示资源摘要、AI 解析和授权说明。' }}
        </p>

        <div class="author-card">
          <a-avatar :size="36" :src="picture.user?.userAvatar" />
          <div>
            <span>资源作者</span>
            <strong>{{ picture.user?.userName || '匿名用户' }}</strong>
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
          <!-- 优先展示新标签体系（resource_tag），降级到旧 picture.tags -->
          <template v-if="resourceTags.length">
            <span
              v-for="tag in resourceTags"
              :key="tag.id"
              class="tag-item tag-clickable"
              :style="tag.color ? { borderColor: tag.color + '40', background: tag.color + '12' } : {}"
              @click="goTagSearch(tag.name)"
            >
              <span v-if="tag.icon" class="tag-icon">{{ tag.icon }}</span>
              <span class="tag-dot" v-if="tag.color" :style="{ backgroundColor: tag.color }" />
              {{ tag.name }}
            </span>
          </template>
          <template v-else-if="picture.tags?.length">
            <span
              v-for="tag in picture.tags"
              :key="tag"
              class="tag-item tag-clickable"
              @click="goTagSearch(tag)"
            >
              {{ tag }}
            </span>
          </template>
          <span v-else class="tag-empty">暂无标签</span>
        </div>

        <div class="info-grid">
          <div class="info-item">
            <span>格式</span>
            <strong>{{ picture.picFormat ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>尺寸</span>
            <strong>{{ picture.picWidth ?? '-' }} x {{ picture.picHeight ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>比例</span>
            <strong>{{ picture.picScale ?? '-' }}</strong>
          </div>
          <div class="info-item">
            <span>大小</span>
            <strong>{{ formatSize(picture.picSize) }}</strong>
          </div>
        </div>

        <div class="color-line" v-if="picture.picColor">
          <span>主色调</span>
          <i :style="{ backgroundColor: toHexColor(picture.picColor) }"></i>
          <strong>{{ picture.picColor }}</strong>
        </div>

        <div v-if="picture.visibility" class="visibility-badge" :class="`visibility-${picture.visibility}`">
          <span class="vis-icon">🔒</span>
          <span>{{ RESOURCE_VISIBILITY_MAP[picture.visibility] || picture.visibility }}</span>
        </div>

        <div class="owner-actions">
          <a-button v-if="canEditPicture" @click="doEdit">
            <template #icon><EditOutlined /></template>
            编辑资源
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
            v-if="canDeletePicture"
            title="确定要删除该图片吗？"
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

        <!-- 互动操作：置底醒目标识 -->
        <div class="interaction-section" v-if="picture.id">
          <div class="interaction-label">
            <span class="label-dot"></span>
            互动
          </div>
          <InteractionBar
            class="interaction-highlight"
            :target-type="RESOURCE_TYPE.PICTURE"
            :target-id="picture.id"
            :author-id="picture.user?.id"
          />
        </div>
      </aside>
    </section>

    <section class="detail-extension">
      <div class="extension-left">
        <CommentPanel v-if="picture.id" :target-type="RESOURCE_TYPE.PICTURE" :target-id="picture.id" />
        <RelatedResourceSection />
      </div>
      <div class="extension-right">
        <AiInsightPanel />
      </div>
    </section>

    <ShareModal ref="shareModalRef" title="分享资源" :link="shareLink || ''" />

    <!-- 跨空间共享弹窗 -->
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      biz-type="picture"
      :biz-id="picture.id"
      :source-space-id="picture.spaceId"
      :resource-title="picture.name || ''"
      :visibility="picture.visibility"
      :review-status="picture.reviewStatus"
      @close="shareSpaceVisible = false"
      @submitted="shareSpaceVisible = false"
    />
  </div>
</template>

<script setup lang="ts">
import { deletePicture, getPictureVoById } from '@/api/pictureController'
import { listCategoryForUser } from '@/api/categoryController'
import { getResourceTags } from '@/api/tagController'
import { checkCrossSpaceShare } from '@/api/workflowController'
import { computed, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { downloadImage, formatSize, toHexColor } from '@/utils'
import router from '@/router'
import {
  EditOutlined,
  DeleteOutlined,
  ShareAltOutlined,
  DownloadOutlined,
  BackwardFilled,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { RESOURCE_TYPE, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import InteractionBar from '@/components/resource/InteractionBar.vue'
import CommentPanel from '@/components/resource/CommentPanel.vue'
import RelatedResourceSection from '@/components/resource/RelatedResourceSection.vue'
import AiInsightPanel from '@/components/resource/AiInsightPanel.vue'

const props = defineProps<{
  id: string | number
}>()

const picture = ref<API.PictureVO>({})

// 分类树（用于构建面包屑路径）
const categoryTree = ref<API.CategoryUserVO[]>([])

/** 递归在树中查找 id 对应的完整路径 */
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

/** 根据 picture.categoryId 计算面包屑路径，无 categoryId 时返回空数组 */
const categoryPath = computed<API.CategoryUserVO[]>(() => {
  const id = picture.value.categoryId
  if (!id || !categoryTree.value.length) return []
  return findCategoryPath(categoryTree.value, id)
})

// 获取图片详情
const fetchPictureDetail = async () => {
  try {
    const res = await getPictureVoById({
      id: props.id,
    })
    if (res.data.code === 0 && res.data.data) {
      picture.value = res.data.data
      fetchResourceTags()
      fetchCrossSpaceShareCheck()
    } else {
      message.error('获取图片详情失败，' + res.data.message)
      router.push({
        path: '/no404',
      })
    }
  } catch (e: any) {
    message.error('获取图片详情失败：' + e.message)
    router.push({
      path: '/no404',
    })
  }
}

onMounted(() => {
  fetchPictureDetail()
  listCategoryForUser().then((res) => {
    if (res.data.code === 0 && res.data.data) {
      categoryTree.value = res.data.data
    } else {
      message.error('获取分类列表失败，' + res.data.message)
    }
  })
})

// ========== 标签管理 ==========
interface ResourceTagItem {
  id?: number
  name?: string
  color?: string
  icon?: string
  resourceCount?: number
}

const resourceTags = ref<ResourceTagItem[]>([])

/** 加载资源标签（从 resource_tag 表获取完整信息） */
const fetchResourceTags = async () => {
  if (!picture.value.id) return
  try {
    const res = await getResourceTags({
      targetType: RESOURCE_TYPE.PICTURE,
      targetId: picture.value.id,
    })
    if (res.data.code === 0 && res.data.data) {
      resourceTags.value = res.data.data
    }
  } catch {
    // 降级：resourceTags 为空，使用 picture.tags
  }
}

/** 点击标签跳转首页搜索 */
const goTagSearch = (tagName: string) => {
  router.push({ path: '/', query: { tag: tagName } })
}

// 是否具有编辑权限
/*const canEdit = computed(() => {
  const loginUser = loginUserStore.loginUser
  // 未登录不可编辑
  if (!loginUser.id) {
    return false
  }
  // 仅本人或管理员可编辑
  const user = picture.value.user || {}
  return loginUser.id === user.id || loginUser.userRole === 'admin'
})*/

// 根据 Sa-Token 后端返回的 permissionList 进行前端按钮显隐
const permissionList = computed(() => picture.value.permissionList)
const canEditPicture = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_EDIT)
const canDeletePicture = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_DELETE)
// 编辑
const doEdit = () => {
  router.push({
    path: '/add_picture',
    query: {
      id: picture.value.id,
      spaceId: picture.value.spaceId,
    },
  })
}
// 删除
const doDelete = async () => {
  const id = picture.value.id
  if (!id) {
    return
  }
  const res = await deletePicture({ id })
  if (res.data.code === 0) {
    message.success('删除成功')
    if (picture.value.spaceId) {
      await router.push(`/space/${picture.value.spaceId}`)
      return
    }
    await router.push({
      path: '/',
    })
  } else {
    message.error('删除失败')
  }
}

// ----- 分享操作 ----
const shareModalRef = ref()
// 分享链接
const shareLink = ref<string>()
// 跨空间共享
const shareSpaceVisible = ref(false)
const crossSpaceShareInfo = ref<API.CrossSpaceShareCheckVO>({})
const canShareToTeamSpace = computed(() => {
  return !!picture.value.spaceId && picture.value.id != null && !crossSpaceShareInfo.value.shared
})
/** 已共享到团队空间，展示"取消共享"按钮 */
const isAlreadySharedToTeamSpace = computed(() => {
  return !!picture.value.spaceId && picture.value.id != null && crossSpaceShareInfo.value.shared
})
const fetchCrossSpaceShareCheck = async () => {
  if (!picture.value.id) return
  try {
    const res = await checkCrossSpaceShare({
      bizType: 'picture',
      bizId: picture.value.id,
    })
    if (res.data.code === 0 && res.data.data) {
      crossSpaceShareInfo.value = res.data.data
    }
  } catch {
    // 降级：检查失败不影响页面
  }
}

// 分享
const doShare = () => {
  // 生成分享链接，这样写的好处是，当项目上线后，可以自动适配域名和协议（http或https）
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.value.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}

// 处理下载
const doDownload = () => {
  const downloadUrl = picture.value.accessUrl || picture.value.url
  if (!downloadUrl) {
    message.warning('资源地址为空，暂时无法下载')
    return
  }
  downloadImage(downloadUrl)
}

const onCancelTeamShare = () => {
  message.info('取消共享到团队空间功能开发中')
}

// 返回
const goHome = () => {
  if (picture.value.spaceId) {
    router.push(`/space/${picture.value.spaceId}`)
    return
  }
  router.push('/')
}
</script>

<style scoped>
#pictureDetailPage {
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
.info-panel,
.detail-placeholder {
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

.image-stage {
  flex: 1;
  min-height: 460px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 28px;
  background:
    linear-gradient(135deg, rgba(18, 28, 22, 0.08), rgba(255, 255, 255, 0.34)),
    rgba(255, 255, 255, 0.38);
}

.image-stage :deep(.ant-image) {
  max-width: 100%;
  max-height: 100%;
}

.detail-image {
  max-width: 100%;
  max-height: calc(100vh - 260px);
  object-fit: contain;
  border-radius: 22px;
  box-shadow: var(--az-shadow-float);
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

/* 互动区域 */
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
  animation: labelPulse 2s ease-in-out infinite;
}

@keyframes labelPulse {
  0%, 100% { opacity: 1; transform: scale(1); }
  50% { opacity: 0.5; transform: scale(0.7); }
}

/* 互动按钮浮动动效 - 由 InteractionBar 组件自身管理 */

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

.author-card span,
.info-item span,
.color-line span {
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
  gap: 6px;
  margin-top: 12px;
}

.category-tag,
.tag-item {
  min-height: 24px;
  display: inline-flex;
  align-items: center;
  padding: 0 10px;
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  font-size: 11px;
  background: rgba(255, 255, 255, 0.48);
  border: 1px solid var(--az-border-subtle);
  transition: all 0.2s ease;
}

.tag-clickable {
  cursor: pointer;
}
.tag-clickable:hover {
  transform: translateY(-1px);
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.08);
}

.tag-icon {
  margin-right: 3px;
  font-size: 12px;
}

.tag-dot {
  display: inline-block;
  width: 6px;
  height: 6px;
  border-radius: 50%;
  margin-right: 4px;
  flex-shrink: 0;
}

.tag-empty {
  font-size: 12px;
  color: var(--az-text-tertiary);
  font-style: italic;
}

.category-tag {
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.16);
}

.category-breadcrumb {
  display: inline-flex;
  align-items: center;
  padding: 3px 10px;
  border-radius: var(--az-radius-pill);
  background: rgba(127, 155, 138, 0.12);
  border: 1px solid rgba(127, 155, 138, 0.25);
  font-size: 12px;
}

.category-breadcrumb :deep(.ant-breadcrumb-separator) {
  color: var(--az-accent-strong);
  opacity: 0.6;
}

.crumb-parent {
  color: var(--az-text-tertiary);
}

.crumb-current {
  color: var(--az-accent-strong);
  font-weight: 500;
}

.crumb-icon {
  margin-right: 3px;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 12px;
}

.info-item {
  padding: 10px 12px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.44);
  border: 1px solid var(--az-border-subtle);
}

.info-item strong {
  display: block;
  margin-top: 4px;
  font-size: 13px;
  color: var(--az-text-primary);
}

.color-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  padding: 10px 12px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.44);
}

.color-line i {
  width: 16px;
  height: 16px;
  border-radius: 50%;
  box-shadow: inset 0 0 0 1px rgba(255, 255, 255, 0.7);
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
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
  margin-top: 12px;
}

.owner-actions {
  grid-template-columns: 1fr;
}

.detail-extension {
  position: relative;
  z-index: 1;
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 16px;
  margin-top: 16px;
}

.extension-left {
  display: flex;
  flex-direction: column;
  gap: 16px;
  min-width: 0;
}

.extension-right {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

@media (max-width: 1120px) {
  .detail-shell {
    grid-template-columns: 1fr;
  }

  .detail-extension {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .top-actions {
    align-items: stretch;
    flex-direction: column;
  }

  .action-group {
    grid-template-columns: 1fr;
    display: grid;
  }
}
</style>
