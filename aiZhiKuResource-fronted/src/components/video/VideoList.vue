<template>
  <div class="video-list">
    <a-list
      :grid="{ gutter: 20, xs: 1, sm: 2, md: 2, lg: 3, xl: 4, xxl: 4 }"
      :data-source="dataList"
      :loading="loading"
    >
      <template #renderItem="{ item }">
        <a-list-item style="padding: 0">
          <VideoCard
            :video="item"
            :show-op="showOp"
            :can-edit="canEdit"
            :can-delete="canDelete"
            @click="doClick"
            @edit="doEdit"
            @delete="doDelete"
            @share="doShare"
          />
        </a-list-item>
      </template>
    </a-list>
    <ShareModal ref="shareModalRef" title="分享视频" :link="shareLink || ''" />
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import VideoCard from './VideoCard.vue'
import ShareModal from '@/components/ShareModal.vue'
import { deleteVideo } from '@/api/videoController'

const props = withDefaults(
  defineProps<{
    dataList?: API.VideoVO[]
    loading?: boolean
    showOp?: boolean
    canEdit?: boolean
    canDelete?: boolean
    onReload?: () => void
    navFrom?: 'list' | 'space' | 'home'
  }>(),
  {
    dataList: () => [],
    loading: false,
    showOp: false,
    canEdit: false,
    canDelete: false,
  },
)

const router = useRouter()
const shareModalRef = ref()
const shareLink = ref<string>()

const doClick = (video: API.VideoVO) => {
  const query: Record<string, string> = {}
  if (props.navFrom) {
    query.from = props.navFrom
  }
  router.push({ path: `/video/${video.id}`, query })
}

const doEdit = (video: API.VideoVO) => {
  router.push({
    path: '/add_video',
    query: {
      id: video.id,
      spaceId: video.spaceId,
    },
  })
}

const doDelete = async (video: API.VideoVO) => {
  if (!video.id) return
  const res = await deleteVideo({ id: video.id })
  if (res.data.code === 0) {
    message.success('删除成功')
    props.onReload?.()
  } else {
    message.error('删除失败，' + res.data.message)
  }
}

const doShare = (video: API.VideoVO) => {
  shareLink.value = `${window.location.protocol}//${window.location.host}/video/${video.id}`
  shareModalRef.value?.openModal()
}
</script>

<style scoped>
.video-list :deep(.ant-list-item) {
  height: 100%;
}
</style>
