<template>
  <div id="pictureDetailPage">
    <a-row :gutter="[16, 16]">
      <!-- 图片展示区 -->
      <!-- 图片预览 -->
      <a-col :sm="24" :md="12" :xl="14" style="margin-left: 150px">
        <a-card title="图片预览">
          <!--图片居中-->
          <a-image :src="picture.url" style="max-height: 480px; object-fit: contain; " />
        </a-card>
      </a-col>
      <!-- 图片信息区 -->
      <a-col :sm="24" :md="8" :xl="6">
        <a-card title="图片信息">
          <a-descriptions :column="1">
            <a-descriptions-item label="作者">
              <a-space>
                <a-avatar :size="24" :src="picture.user?.userAvatar" />
                <div>{{ picture.user?.userName }}</div>
              </a-space>
            </a-descriptions-item>
            <a-descriptions-item label="名称">
              {{ picture.name ?? '未命名' }}
            </a-descriptions-item>
            <a-descriptions-item label="简介">
              {{ picture.introduction ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="分类">
              {{ picture.category ?? '默认' }}
            </a-descriptions-item>
            <a-descriptions-item label="标签">
              <a-tag v-for="tag in picture.tags" :key="tag">
                {{ tag }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="格式">
              {{ picture.picFormat ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="宽度">
              {{ picture.picWidth ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="高度">
              {{ picture.picHeight ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="宽高比">
              {{ picture.picScale ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="大小">
              {{ formatSize(picture.picSize) }}
            </a-descriptions-item>
            <a-descriptions-item label="主色调">
              <a-space>
                {{ picture.picColor ?? '-' }}
                <div
                  v-if="picture.picColor"
                  :style="{
                      backgroundColor: toHexColor(picture.picColor),
                      width: '16px',
                      height: '16px',
                    }"
                />
              </a-space>
            </a-descriptions-item>
          </a-descriptions>
          <a-space wrap>
            <a-button
              v-if="canEditPicture"
              :icon="h(EditOutlined)"
              type="default"
              @click="doEdit(picture)"
              style="color: green"
            >
              编辑
              <template #icon>
                <EditOutlined />
              </template>
            </a-button>
            <!--            <a-button v-if="canEdit" :icon="h(DeleteOutlined)"  danger @click="doDelete">-->
            <!--              删除-->
            <!--              <template #icon>-->
            <!--                <DeleteOutlined />-->
            <!--              </template>-->
            <!--            </a-button>-->
            <a-popconfirm
              title="确定要删除该图片吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="doDelete"
            >
              <a-button danger v-if="canDeletePicture">
                删除
                <template #icon>
                  <DeleteOutlined />
                </template>
              </a-button>
            </a-popconfirm>
            <a-button type="primary" ghost @click="doShare">
              分享
              <template #icon>
                <ShareAltOutlined />
              </template>
            </a-button>
            <a-button type="primary" @click="doDownload">
              免费下载
              <template #icon>
                <DownloadOutlined />
              </template>
            </a-button>
            <a-button @click="goHome">
              返回
              <template #icon>
                <BackwardFilled />
              </template>
            </a-button>
          </a-space>
        </a-card>
      </a-col>
    </a-row>
  </div>
</template>

<script setup lang="ts">
import { deletePicture, getPictureVoById } from '@/api/pictureController'
import { computed, h, onMounted, ref } from 'vue'
import { message } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { downloadImage, formatSize, toHexColor } from '@/utils'
import router from '@/router'
import { EditOutlined, DeleteOutlined, ShareAltOutlined, DownloadOutlined, BackwardFilled } from '@ant-design/icons-vue'
import ShareModal from '@/components/ShareModal.vue'
import { SPACE_PERMISSION_ENUM } from '@/constants/space'

const props = defineProps<{
  id: string | number
}>()

const picture = ref<API.PictureVO>({})

// 获取图片详情
const fetchPictureDetail = async () => {
  try {
    const res = await getPictureVoById({
      id: props.id
    })
    if (res.data.code === 0 && res.data.data) {
      picture.value = res.data.data
    } else {
      message.error('获取图片详情失败，' + res.data.message)
      router.push({
        path: '/no404'
      })
    }
  } catch (e: any) {
    message.error('获取图片详情失败：' + e.message)
    router.push({
      path: '/no404'
    })
  }
}

onMounted(() => {
  fetchPictureDetail()
})

const loginUserStore = useLoginUserStore()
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

// 重新Sa-Token后端校验逻辑返回给前端权限集合进行鉴权
// 通用权限检查函数
function createPermissionChecker(permission: string) {
  return computed(() => {
    console.log("权限列表"+picture.value.permissionList)
    return (picture.value.permissionList ?? []).includes(permission)
  })
}
const canEditPicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_EDIT)
const canDeletePicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_DELETE)
// 编辑
const doEdit = () => {
  router.push({
    path: '/add_picture',
    query: {
      id: picture.value.id,
      spaceId: picture.value.spaceId
    }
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
      path: '/'
    })
  } else {
    message.error('删除失败')
  }
}

// ----- 分享操作 ----
const shareModalRef = ref()
// 分享链接
const shareLink = ref<string>()
// 分享
const doShare = (picture, e) => {
  // 阻止冒泡，避免触发点击图片事件
  e.stopPropagation()
  // 生成分享链接，这样写的好处是，当项目上线后，可以自动适配域名和协议（http或https）
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}

// 处理下载
const doDownload = () => {
  downloadImage(picture.value.url)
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
  margin-bottom: 16px;
}
</style>
