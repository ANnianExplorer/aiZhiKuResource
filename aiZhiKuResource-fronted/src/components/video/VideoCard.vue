<template>
  <article
    class="video-card az-glass az-card-hover"
    :class="{ 'gallery-card': waterfall }"
    :style="waterfall ? { '--gallery-cover-ratio': card.coverRatio } : undefined"
    :tabindex="waterfall ? 0 : undefined"
    @keydown.enter.self="emit('click', video)"
    @click="emit('click', video)"
  >
    <div class="card-head">
      <span class="video-badge">{{ formatLabel }}</span>
      <h3>{{ video.title || '未命名视频' }}</h3>
    </div>

    <div class="cover-area">
      <img :src="coverUrl" :alt="video.title" loading="lazy" @error="onCoverError" />
      <div v-if="isProcessing" class="processing-overlay">
        {{ transcodeStatusText }}
      </div>
    </div>

    <p class="description">{{ video.description || '暂无简介' }}</p>

    <div class="tag-line" v-if="tagNames.length">
      <span v-for="tag in tagNames.slice(0, 3)" :key="tag" class="tag-item">{{ tag }}</span>
    </div>

    <div class="card-footer">
      <div class="author-line">
        <a-avatar :size="24" :src="video.user?.userAvatar" />
        <span>{{ video.user?.userName || '匿名用户' }}</span>
      </div>
      <span class="meta-text">{{ metaText }}</span>
      <div v-if="showOp" class="card-actions" @click.stop>
        <a-tooltip title="分享">
          <button class="action-btn" @click="emit('share', video)"><ShareAltOutlined /></button>
        </a-tooltip>
        <a-tooltip v-if="canEdit" title="编辑">
          <button class="action-btn" @click="emit('edit', video)"><EditOutlined /></button>
        </a-tooltip>
        <a-popconfirm
          v-if="canDelete"
          title="确定要删除该视频吗？"
          ok-text="确定"
          cancel-text="取消"
          @confirm="emit('delete', video)"
        >
          <a-tooltip title="删除">
            <button class="action-btn danger" @click.stop><DeleteOutlined /></button>
          </a-tooltip>
        </a-popconfirm>
      </div>
    </div>
  </article>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { DeleteOutlined, EditOutlined, ShareAltOutlined } from '@ant-design/icons-vue'
import { videoToResourceCard } from '@/utils/resourceAdapter'
import { TRANSCODE_STATUS_MAP } from '@/constants/video'
import defaultLogo from '@/assets/logo.png'

const props = withDefaults(
  defineProps<{
    video: API.VideoVO
    waterfall?: boolean
    showOp?: boolean
    canEdit?: boolean
    canDelete?: boolean
  }>(),
  {
    showOp: false,
    canEdit: false,
    canDelete: false,
  },
)

const emit = defineEmits<{
  click: [video: API.VideoVO]
  edit: [video: API.VideoVO]
  delete: [video: API.VideoVO]
  share: [video: API.VideoVO]
}>()

const card = computed(() => videoToResourceCard(props.video))
const formatLabel = computed(() => (props.video.fileFormat || 'MP4').toUpperCase())
const metaText = computed(() => card.value.metaText)
const tagNames = computed(() => card.value.tags)

const coverUrl = computed(() => props.video.thumbnailUrl || defaultLogo)
const isProcessing = computed(() => {
  const s = props.video.transcodeStatus
  return s === 'pending' || s === 'processing'
})
const transcodeStatusText = computed(() => {
  const s = props.video.transcodeStatus
  return s ? TRANSCODE_STATUS_MAP[s] || s : ''
})

const onCoverError = (e: Event) => {
  const img = e.target as HTMLImageElement | null
  if (!img) return
  img.onerror = null
  img.src = defaultLogo
}
</script>

<style scoped>
.video-card {
  height: 100%;
  padding: 16px;
  border-radius: 28px;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.card-head {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  min-height: 52px;
}

.card-head h3 {
  margin: 0;
  flex: 1;
  color: var(--az-text-primary);
  font-size: 16px;
  line-height: 1.4;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.video-badge {
  flex-shrink: 0;
  display: inline-block;
  padding: 3px 10px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  font-weight: 700;
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.15);
}

.cover-area {
  position: relative;
  height: 140px;
  border-radius: 18px;
  overflow: hidden;
  background: var(--az-surface-muted);
}

.cover-area img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.processing-overlay {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(0, 0, 0, 0.45);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
}

.description {
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 13px;
  line-height: 1.6;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.tag-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tag-item {
  padding: 2px 8px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid var(--az-border-subtle);
}

.card-footer {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  padding-top: 10px;
  border-top: 1px solid var(--az-border-subtle);
}

.author-line {
  display: flex;
  align-items: center;
  gap: 6px;
  color: var(--az-text-secondary);
  font-size: 12px;
}

.meta-text {
  margin-left: auto;
  color: var(--az-text-tertiary);
  font-size: 11px;
}

.card-actions {
  display: flex;
  gap: 4px;
}

.action-btn {
  width: 28px;
  height: 28px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.6);
  color: var(--az-text-secondary);
  cursor: pointer;
}

.action-btn.danger {
  color: var(--az-danger);
}
</style>
