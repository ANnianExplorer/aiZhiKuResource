<template>
  <article
    class="document-card az-glass az-card-hover"
    :class="{ 'gallery-card': waterfall }"
    :style="waterfall ? { '--gallery-cover-ratio': card.coverRatio } : undefined"
    :tabindex="waterfall ? 0 : undefined"
    @keydown.enter.self="emit('click', document)"
    @click="emit('click', document)"
  >
    <div class="card-head">
      <span class="doc-badge" :class="badgeClass">{{ formatLabel }}</span>
      <h3>{{ document.title || '未命名文档' }}</h3>
    </div>

    <div class="cover-area">
      <img :src="coverUrl" :alt="document.title" loading="lazy" @error="onCoverError" />
    </div>

    <p class="description">{{ document.description || '暂无简介' }}</p>

    <div class="tag-line" v-if="tagNames.length">
      <span v-for="tag in tagNames.slice(0, 3)" :key="tag" class="tag-item">{{ tag }}</span>
    </div>

    <div class="card-footer">
      <div class="author-line">
        <a-avatar :size="24" :src="document.user?.userAvatar" />
        <span>{{ document.user?.userName || '匿名用户' }}</span>
      </div>
      <span class="meta-text">{{ metaText }}</span>
      <div v-if="showOp" class="card-actions" @click.stop>
        <a-tooltip title="分享">
          <button class="action-btn" @click="emit('share', document)"><ShareAltOutlined /></button>
        </a-tooltip>
        <a-tooltip v-if="canEdit" title="编辑">
          <button class="action-btn" @click="emit('edit', document)"><EditOutlined /></button>
        </a-tooltip>
        <a-popconfirm
          v-if="canDelete"
          title="确定要删除该文档吗？"
          ok-text="确定"
          cancel-text="取消"
          @confirm="emit('delete', document)"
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
import { documentToResourceCard } from '@/utils/resourceAdapter'
import { getDocumentCoverUrl } from '@/utils/documentCover'

const props = withDefaults(
  defineProps<{
    document: API.DocumentVO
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
  click: [doc: API.DocumentVO]
  edit: [doc: API.DocumentVO]
  delete: [doc: API.DocumentVO]
  share: [doc: API.DocumentVO]
}>()

const card = computed(() => documentToResourceCard(props.document))

/**
 * 团队/私有空间文档的缩略图可能因后端 stripQuery 导致预签名 URL 丢失 CI 参数而加载失败。
 * 镜像点赞/收藏页的 onerror 逻辑：加载失败时降级为格式 SVG。
 */
const onCoverError = (e: Event) => {
  const img = e.target as HTMLImageElement | null
  if (!img) return
  img.onerror = null
  img.src = getDocumentCoverUrl({
    thumbnailUrl: undefined, // 强制跳过 isBrowserLoadableUrl，走 SVG 兜底
    fileFormat: props.document.fileFormat,
    title: props.document.title,
  } as API.DocumentVO)
}

const coverUrl = computed(() => getDocumentCoverUrl(props.document))

const formatLabel = computed(() => (props.document.fileFormat || 'DOC').toUpperCase())
const badgeClass = computed(() => `doc-badge-${(props.document.fileFormat || 'default').toLowerCase()}`)
const metaText = computed(() => card.value.metaText)
const tagNames = computed(() => card.value.tags)
</script>

<style scoped>
@import './document.css';

.document-card {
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

.cover-area {
  height: 120px;
  border-radius: 18px;
  overflow: hidden;
  background: var(--az-surface-muted);
}

.cover-area img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  background: var(--az-surface-muted);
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
