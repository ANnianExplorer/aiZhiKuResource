<template>
  <div id="pictureDetailPage" class="az-page">
    <ResourceDetailLayout
      :resource-type="RESOURCE_TYPE.PICTURE"
      :resource-id="picture.id"
      :title="picture.name"
      :description="picture.introduction"
      :author-id="picture.user?.id ?? picture.userId"
      :author-name="picture.user?.userName"
      :author-avatar="picture.user?.userAvatar"
      :visibility="picture.visibility"
      :category-path="categoryPath"
      :tags="displayTags"
      :metadata="metadata"
      @tag-select="goTagSearch"
    >
      <template #preview>
        <div class="picture-preview">
          <a-image
            :src="picture.accessUrl || picture.url"
            :alt="picture.name || '图片预览'"
            :preview="{ visible: imagePreviewOpen, onVisibleChange: onImagePreviewChange }"
          />
        </div>
      </template>
      <template #actions>
        <a-button v-if="picture.accessUrl || picture.url" @click="imagePreviewOpen = true">
          <template #icon><ExpandOutlined /></template>
          原图
        </a-button>
        <a-button v-if="picture.id" type="primary" @click="doDownload">
          <template #icon><DownloadOutlined /></template>
          下载
        </a-button>
        <a-button v-if="picture.id && !picture.shareForbidden" @click="doShare">
          <template #icon><ShareAltOutlined /></template>
          分享
        </a-button>
      </template>
      <template v-if="canEditPicture || canShareToTeamSpace || canDeletePicture" #manage>
        <a-menu-item v-if="canEditPicture" key="edit" @click="doEdit">
          <EditOutlined /> 编辑
        </a-menu-item>
        <a-menu-item v-if="canShareToTeamSpace" key="share-to-team" @click="shareSpaceVisible = true">
          <SendOutlined /> 共享到团队
        </a-menu-item>
        <a-menu-item v-if="isAlreadySharedToTeamSpace && canEditPicture" key="stop-sharing" @click="onCancelTeamShare">
          <StopOutlined /> 取消共享
        </a-menu-item>
        <a-menu-item v-if="canDeletePicture" key="delete" danger @click="confirmDelete">
          <DeleteOutlined /> 删除
        </a-menu-item>
      </template>
    </ResourceDetailLayout>

    <ShareModal ref="shareModalRef" title="分享资源" :link="shareLink || ''" />

    <!-- 跨空间共享弹窗 -->
    <ShareSpaceModal
      :visible="shareSpaceVisible"
      :biz-type="RESOURCE_TYPE.PICTURE"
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
import { message, Modal } from 'ant-design-vue'
import { downloadImage, formatSize, toHexColor } from '@/utils'
import router from '@/router'
import {
  EditOutlined,
  ExpandOutlined,
  DeleteOutlined,
  ShareAltOutlined,
  DownloadOutlined,
  SendOutlined,
  StopOutlined,
} from '@ant-design/icons-vue'
import ShareModal from '@/components/ShareModal.vue'
import ShareSpaceModal from '@/components/workflow/ShareSpaceModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'
import { RESOURCE_TYPE } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import ResourceDetailLayout from '@/components/resource/ResourceDetailLayout.vue'

const props = defineProps<{
  id: string | number
}>()

const picture = ref<API.PictureVO>({})
const imagePreviewOpen = ref(false)
const onImagePreviewChange = (visible: boolean) => {
  imagePreviewOpen.value = visible
}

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
      id: props.id as number,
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
const goTagSearch = (tagName?: string) => {
  if (tagName) router.push({ path: '/', query: { tag: tagName } })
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
const confirmDelete = () => Modal.confirm({
  title: '确定删除这张图片？',
  okText: '删除',
  okType: 'danger',
  cancelText: '取消',
  onOk: doDelete,
})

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
  return !!picture.value.spaceId && picture.value.id != null && !picture.value.shareForbidden && !crossSpaceShareInfo.value.shared && canEditPicture.value
})
/** 已共享到团队空间，展示"取消共享"按钮 */
const isAlreadySharedToTeamSpace = computed(() => {
  return !!picture.value.spaceId && picture.value.id != null && crossSpaceShareInfo.value.shared
})
const fetchCrossSpaceShareCheck = async () => {
  if (!picture.value.id) return
  try {
    const res = await checkCrossSpaceShare({
      bizType: RESOURCE_TYPE.PICTURE,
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


const displayTags = computed(() =>
  resourceTags.value.length ? resourceTags.value : (picture.value.tags ?? []).map((name) => ({ name })),
)
const metadata = computed(() => {
  const { picFormat, picWidth, picHeight, picScale, picSize, picColor } = picture.value
  return [
    { label: '格式', value: picFormat?.toUpperCase() ?? '-' },
    { label: '尺寸', value: picWidth && picHeight ? picWidth + ' × ' + picHeight : '-' },
    { label: '比例', value: picScale ?? '-' },
    { label: '大小', value: formatSize(picSize) },
    ...(picColor ? [{ label: '主色调', value: picColor, color: toHexColor(picColor) }] : []),
  ]
})
</script>

<style scoped>
.picture-preview {
  display: grid;
  min-height: 140px;
  place-items: center;
}

.picture-preview :deep(.ant-image) {
  max-width: 100%;
}

.picture-preview :deep(.ant-image-img) {
  display: block;
  width: auto;
  max-width: 100%;
  max-height: var(--resource-preview-height);
  object-fit: contain;
}
</style>
