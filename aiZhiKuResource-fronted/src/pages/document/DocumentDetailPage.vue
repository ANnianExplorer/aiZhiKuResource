<template>
  <div id="documentDetailPage" class="az-page">
    <ResourceDetailLayout
      :resource-type="RESOURCE_TYPE.DOCUMENT"
      :resource-id="doc.id"
      :title="doc.title"
      :description="doc.description"
      :author-id="doc.user?.id ?? doc.userId"
      :author-name="doc.user?.userName"
      :author-avatar="doc.user?.userAvatar"
      :visibility="doc.visibility"
      :category-path="categoryPath"
      :tags="resourceTags"
      :metadata="metadata"
      @tag-select="goTagSearch"
    >
      <template #preview>
        <DocumentPreview
          v-if="doc.id"
          ref="documentPreview"
          :preview-url="previewUrl"
          :format="doc.fileFormat"
          :title="doc.title"
          @download="doDownload"
        />
      </template>
      <template #actions>
        <a-button v-if="previewUrl" type="primary" @click="documentPreview?.openReader()">
          <template #icon><ExpandOutlined /></template>
          放大查看
        </a-button>
        <a-button v-if="doc.id" @click="doDownload">
          <template #icon><DownloadOutlined /></template>
          下载
        </a-button>
        <a-button v-if="doc.id && !doc.shareForbidden" @click="doShare">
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

    <ShareModal ref="shareModalRef" title="分享文档" :link="shareLink || ''" />
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      :biz-type="RESOURCE_TYPE.DOCUMENT"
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
import { message, Modal } from 'ant-design-vue'
import {
  DeleteOutlined,
  DownloadOutlined,
  EditOutlined,
  ExpandOutlined,
  ShareAltOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import { checkCrossSpaceShare } from '@/api/workflowController'
import { deleteDocument, getDocumentDownloadUrl, getDocumentPreviewUrl, getDocumentVoById } from '@/api/documentController'
import { listCategoryForUser } from '@/api/categoryController'
import DocumentPreview from '@/components/document/preview/DocumentPreview.vue'
import ResourceDetailLayout from '@/components/resource/ResourceDetailLayout.vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { RESOURCE_TYPE } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'
import { formatSize } from '@/utils'
import router from '@/router'

const props = defineProps<{ id: string | number }>()
const route = useRoute()

const loginUserStore = useLoginUserStore()
const doc = ref<API.DocumentVO>({})
const previewUrl = ref<string>()
const documentPreview = ref<InstanceType<typeof DocumentPreview>>()
const categoryTree = ref<API.CategoryUserVO[]>([])
const resourceTags = ref<API.TagVO[]>([])
const shareModalRef = ref()
const shareLink = ref<string>()
const shareSpaceVisible = ref(false)
const crossSpaceShareInfo = ref<API.CrossSpaceShareCheckVO>({})
const canShareToTeamSpace = computed(() => {
  return !!doc.value.spaceId && doc.value.id != null && !doc.value.shareForbidden && !crossSpaceShareInfo.value.shared && canEditBySpace.value
})
const isAlreadySharedToTeamSpace = computed(() => {
  return !!doc.value.spaceId && doc.value.id != null && crossSpaceShareInfo.value.shared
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

const confirmDelete = () => Modal.confirm({
  title: '确定删除该文档？',
  okText: '删除',
  okType: 'danger',
  cancelText: '取消',
  onOk: doDelete,
})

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
    const res = await checkCrossSpaceShare({ bizType: RESOURCE_TYPE.DOCUMENT, bizId: doc.value.id })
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

onMounted(() => {
  fetchDetail()
  listCategoryForUser().then((res) => {
    if (res.data.code === 0 && res.data.data) {
      categoryTree.value = res.data.data
    }
  })
})

const metadata = computed(() => [
  { label: '格式', value: doc.value.fileFormat?.toUpperCase() ?? '-' },
  { label: '页数', value: doc.value.pageCount ?? '-' },
  { label: '字数', value: doc.value.wordCount ?? '-' },
  { label: '大小', value: formatSize(doc.value.fileSize) },
])
</script>
