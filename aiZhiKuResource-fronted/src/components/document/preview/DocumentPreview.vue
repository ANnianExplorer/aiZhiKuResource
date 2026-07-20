<template>
  <div class="doc-preview-wrap">
    <div v-if="loading" class="preview-loading">
      <a-spin tip="加载预览中..." />
    </div>

    <iframe
      v-else-if="usesCiPreview && ciPreviewSrc"
      :src="ciPreviewSrc"
      class="preview-iframe"
      allow="fullscreen"
      :title="`${(format || '文档').toUpperCase()} 预览`"
    />

    <div v-else-if="usesCiPreview" class="preview-unsupported">
      <FileOutlined class="unsupported-icon" />
      <p>{{ (format || '文档').toUpperCase() }} 预览加载失败</p>
      <a-button type="primary" shape="round" @click="emit('download')">下载文件</a-button>
    </div>

    <MarkdownPreview v-else-if="isMd" :content="textContent" />

    <pre v-else-if="isTxt" class="txt-preview">{{ textContent }}</pre>

    <div v-else class="preview-unsupported">
      <FileOutlined class="unsupported-icon" />
      <p>{{ (format || '未知').toUpperCase() }} 格式暂不支持在线预览</p>
      <a-button type="primary" shape="round" @click="emit('download')">下载文件</a-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { FileOutlined } from '@ant-design/icons-vue'
import MarkdownPreview from './MarkdownPreview.vue'

const props = defineProps<{
  /** 预览 URL（来自 GET /document/preview/url） */
  previewUrl?: string
  format?: string
  title?: string
}>()

const emit = defineEmits<{
  download: []
}>()

const loading = ref(false)
const textContent = ref('')

const normalizedFormat = computed(() => (props.format || '').toLowerCase())

const isPdf = computed(() => normalizedFormat.value === 'pdf')
const isMd = computed(() => ['md', 'markdown'].includes(normalizedFormat.value))
const isTxt = computed(() => normalizedFormat.value === 'txt')
const isOffice = computed(() => ['doc', 'docx', 'xls', 'xlsx', 'ppt', 'pptx'].includes(normalizedFormat.value))
const usesCiPreview = computed(() => isPdf.value || isOffice.value)

const ciPreviewSrc = computed(() => props.previewUrl || '')

const loadTextContent = async () => {
  if (!isMd.value && !isTxt.value) return
  if (!props.previewUrl) {
    textContent.value = '预览加载失败，请尝试下载文件查看。'
    return
  }
  loading.value = true
  try {
    const res = await fetch(props.previewUrl)
    textContent.value = await res.text()
  } catch {
    textContent.value = '预览加载失败，请尝试下载文件查看。'
  } finally {
    loading.value = false
  }
}

watch(() => props.previewUrl, loadTextContent)
onMounted(loadTextContent)
</script>

<style scoped>
@import '../document.css';

.doc-preview-wrap {
  min-height: 420px;
  border-radius: 24px;
  overflow: hidden;
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
}

.preview-iframe {
  width: 100%;
  min-height: 72vh;
  border: none;
  animation: az-fade-in 400ms var(--az-ease-soft);
}

.preview-loading,
.preview-unsupported {
  min-height: 420px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--az-text-secondary);
}

.unsupported-icon {
  font-size: 42px;
  color: var(--az-accent);
}

.txt-preview {
  margin: 0;
  padding: 24px;
  max-height: 72vh;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 13px;
  line-height: 1.7;
}
</style>
