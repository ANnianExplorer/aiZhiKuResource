<template>
  <component
    :is="detailPath ? RouterLink : 'article'"
    :to="detailPath"
    class="interaction-cover-card"
  >
    <div class="interaction-cover" :style="{ aspectRatio: ratio }">
      <img :src="coverUrl" alt="" loading="lazy" @load="updateRatio" @error="fallbackCover" />
      <span v-if="typeLabel" class="interaction-type">{{ typeLabel }}</span>
    </div>
    <h3>{{ item.targetTitle || '未命名资源' }}</h3>
    <div class="interaction-meta">
      <span v-if="folderName" class="interaction-folder"><FolderOutlined /> {{ folderName }}</span>
      <time v-if="item.createTime" :datetime="item.createTime">{{ timeLabel }}</time>
    </div>
  </component>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { FolderOutlined } from '@ant-design/icons-vue'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import { getInteractionListCoverUrl } from '@/utils/documentCover'
import { documentCoverRatio, resourceCoverRatio } from '@/utils/resourceCoverRatio'
import { getResourceDetailPath } from '@/utils/resourceNavigation'
import { RESOURCE_TYPE, RESOURCE_TYPE_LABEL } from '@/constants/resource'

dayjs.extend(relativeTime)
const props = defineProps<{
  item: API.MyLikeVO | API.MyFavoriteVO
  folderName?: string
}>()
const detailPath = computed(() => getResourceDetailPath(props.item))
const coverUrl = computed(() => getInteractionListCoverUrl(props.item))
const defaultCover = computed(() => getInteractionListCoverUrl({ ...props.item, targetThumbnail: undefined }))
const typeLabel = computed(() => RESOURCE_TYPE_LABEL[props.item.targetType ?? ''] ?? props.item.targetType)
const timeLabel = computed(() => dayjs(props.item.createTime).fromNow())
const originalRatio = ref<number | string>()
const ratio = computed(() => {
  if (props.item.targetType === RESOURCE_TYPE.DOCUMENT) return documentCoverRatio
  return originalRatio.value ?? (props.item.targetType === RESOURCE_TYPE.VIDEO ? '16 / 9' : '4 / 3')
})

watch(coverUrl, () => { originalRatio.value = undefined })

const updateRatio = (event: Event) => {
  const img = event.currentTarget as HTMLImageElement
  if (img.getAttribute('src') !== defaultCover.value) {
    originalRatio.value = resourceCoverRatio(img.naturalWidth, img.naturalHeight)
  }
}

const fallbackCover = (event: Event) => {
  const img = event.currentTarget as HTMLImageElement
  if (img.getAttribute('src') !== defaultCover.value) img.src = defaultCover.value
}
</script>

<style scoped>
.interaction-cover-card {
  display: block;
  min-width: 0;
  color: var(--az-text-primary);
}

.interaction-cover {
  position: relative;
  overflow: hidden;
  border-radius: 10px;
  background: var(--az-surface-muted);
}

.interaction-cover img {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.interaction-type {
  position: absolute;
  inset: 8px auto auto 8px;
  padding: 2px 8px;
  border-radius: 10px;
  color: #fff;
  background: rgba(21, 32, 25, 0.76);
  font-size: 11px;
}

h3 {
  display: -webkit-box;
  margin: 7px 0 2px;
  overflow: hidden;
  overflow-wrap: anywhere;
  font-size: 14px;
  font-weight: 650;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.interaction-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 2px 8px;
  color: var(--az-text-secondary);
  font-size: 12px;
}

.interaction-folder {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

a.interaction-cover-card:hover h3 {
  text-decoration: underline;
}
</style>
