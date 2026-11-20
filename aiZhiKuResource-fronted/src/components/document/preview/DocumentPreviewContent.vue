<template>
  <div class="doc-preview-wrap">
    <div v-if="loading" class="preview-state"><a-spin tip="加载预览中..." /></div>
    <iframe
      v-else-if="kind === 'embed' && previewUrl"
      :src="previewUrl"
      class="preview-iframe"
      allow="fullscreen"
      :title="format + ' 预览'"
    />
    <MarkdownPreview v-else-if="kind === 'markdown'" :content="text" />
    <pre v-else-if="kind === 'text'" class="txt-preview">{{ text }}</pre>
    <div v-else class="preview-state">
      <FileOutlined class="unsupported-icon" aria-hidden="true" />
      <p>{{ kind === 'embed' ? '预览加载失败' : '此格式暂不支持在线预览' }}</p>
      <a-button @click="emit('download')">下载文件</a-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { FileOutlined } from '@ant-design/icons-vue'
import MarkdownPreview from './MarkdownPreview.vue'

defineProps<{
  kind: 'embed' | 'markdown' | 'text' | 'unsupported'
  previewUrl?: string
  format: string
  loading: boolean
  text: string
}>()
const emit = defineEmits<{ download: [] }>()
</script>

<style scoped>
.doc-preview-wrap {
  min-width: 0;
  overflow: hidden;
  background: #fff;
  color: #25362e;
}

.preview-iframe {
  display: block;
  width: 100%;
  height: var(--resource-preview-height, 72vh);
  border: none;
}

.preview-state {
  display: grid;
  align-content: center;
  justify-items: center;
  gap: 8px;
  min-height: 210px;
  padding: 16px;
  color: var(--az-text-secondary);
}

.preview-state p {
  margin: 0;
}

.unsupported-icon {
  font-size: 32px;
  color: var(--az-accent-strong);
}

.txt-preview {
  margin: 0;
  max-height: var(--resource-preview-height, 72vh);
  overflow: auto;
  padding: var(--document-reading-padding, clamp(16px, 3.6vw, 38px));
  font: var(--document-reading-font, 13px)/1.65 ui-monospace, SFMono-Regular, Menlo, Consolas, monospace;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
