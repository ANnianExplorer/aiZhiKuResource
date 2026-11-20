<template>
  <div id="videoDetailPage" class="az-page">
    <ResourceDetailLayout
      :resource-type="RESOURCE_TYPE.VIDEO"
      :resource-id="video.id"
      :title="video.title"
      :description="video.description"
      :author-id="video.user?.id ?? video.userId"
      :author-name="video.user?.userName"
      :author-avatar="video.user?.userAvatar"
      :visibility="video.visibility"
      :category-path="categoryPath"
      :tags="resourceTags"
      :metadata="metadata"
      @tag-select="goTagSearch"
    >
      <template #preview>
        <VideoPlayer
          :play-url="video.playUrl"
          :poster="video.thumbnailUrl"
          :transcode-status="video.transcodeStatus"
          :transcode-mode="video.transcodeMode"
        />
      </template>
      <template #actions>
        <a-button v-if="video.id && !video.shareForbidden" @click="doShare">
          <template #icon><ShareAltOutlined /></template>
          分享
        </a-button>
      </template>
      <template v-if="canEdit || canShareToTeamSpace || canDelete" #manage>
        <a-menu-item v-if="canEdit" key="edit" @click="doEdit">
          <EditOutlined /> 编辑
        </a-menu-item>
        <a-menu-item v-if="canShareToTeamSpace" key="share-to-team" @click="shareSpaceVisible = true">
          <SendOutlined /> 共享到团队
        </a-menu-item>
        <a-menu-item v-if="isAlreadySharedToTeamSpace && canEdit" key="stop-sharing" @click="onCancelTeamShare">
          <StopOutlined /> 取消共享
        </a-menu-item>
        <a-menu-item v-if="canDelete" key="delete" danger @click="confirmDelete">
          <DeleteOutlined /> 删除
        </a-menu-item>
      </template>
    </ResourceDetailLayout>

    <ShareModal ref="shareModalRef" title="分享视频" :link="shareLink || ''" />
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      :biz-type="RESOURCE_TYPE.VIDEO"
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
import { message, Modal } from 'ant-design-vue'
import { useRoute } from 'vue-router'
import router from '@/router'
import {
  ShareAltOutlined,
  EditOutlined,
  DeleteOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import { checkCrossSpaceShare } from '@/api/workflowController'
import VideoPlayer from '@/components/video/player/VideoPlayer.vue'
import ResourceDetailLayout from '@/components/resource/ResourceDetailLayout.vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { RESOURCE_TYPE } from '@/constants/resource'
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
  return !!video.value.spaceId && video.value.id != null && !video.value.shareForbidden && !crossSpaceShareInfo.value.shared && canEdit.value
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
    const res = await checkCrossSpaceShare({ bizType: RESOURCE_TYPE.VIDEO, bizId: video.value.id })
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

const doShare = () => {
  shareLink.value = window.location.href
  shareModalRef.value?.openModal()
}
const doEdit = () =>
  router.push({
    path: '/add_video',
    query: { id: video.value.id, spaceId: video.value.spaceId },
  })
const confirmDelete = () => Modal.confirm({
  title: '确定删除该视频？',
  okText: '删除',
  okType: 'danger',
  cancelText: '取消',
  onOk: doDelete,
})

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

const metadata = computed(() => [
  { label: '格式', value: video.value.fileFormat?.toUpperCase() ?? '-' },
  { label: '时长', value: formatDuration(video.value.duration) },
  { label: '分辨率', value: video.value.width && video.value.height
    ? video.value.width + ' × ' + video.value.height : '-' },
  { label: '大小', value: formatSize(video.value.fileSize) },
])
</script>
