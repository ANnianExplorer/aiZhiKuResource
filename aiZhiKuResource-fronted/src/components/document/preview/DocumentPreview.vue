<template>
  <DocumentPreviewContent v-bind="contentProps" @download="emit('download')" />
  <a-modal
    v-model:open="readerOpen"
    :title="title || '文档阅读'"
    width="min(1200px, calc(100vw - 20px))"
    :footer="null"
    centered
    destroy-on-close
  >
    <div v-if="readerOpen" class="document-reader" aria-label="放大后的文档预览">
      <DocumentPreviewContent v-bind="contentProps" @download="emit('download')" />
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import DocumentPreviewContent from './DocumentPreviewContent.vue'

const props = defineProps<{
  previewUrl?: string
  format?: string
  title?: string
}>()
const emit = defineEmits<{ download: [] }>()

const readerOpen = ref(false)
const loading = ref(false)
const textContent = ref('')
const textFailure = '预览加载失败，请尝试下载文件查看。'

const kind = computed<'embed' | 'markdown' | 'text' | 'unsupported'>(() => {
  const format = props.format?.toLowerCase() ?? ''
  if (['pdf', 'doc', 'docx'].includes(format)) return 'embed'
  if (format === 'md' || format === 'markdown') return 'markdown'
  if (format === 'txt') return 'text'
  return 'unsupported'
})

const contentProps = computed(() => ({
  kind: kind.value,
  previewUrl: props.previewUrl,
  format: props.format?.toUpperCase() || '文档',
  loading: loading.value,
  text: textContent.value,
}))

const openReader = () => {
  if (props.previewUrl && kind.value !== 'unsupported') readerOpen.value = true
}

defineExpose({ openReader })

watch([() => props.previewUrl, kind], async ([url, previewKind], _, onCleanup) => {
  if (previewKind !== 'markdown' && previewKind !== 'text') {
    loading.value = false
    return
  }
  if (!url) {
    loading.value = false
    textContent.value = textFailure
    return
  }

  const controller = new AbortController()
  onCleanup(() => controller.abort())
  loading.value = true
  try {
    const res = await fetch(url, { signal: controller.signal })
    if (!res.ok) throw new Error('文档预览请求失败')
    const text = await res.text()
    if (!controller.signal.aborted) textContent.value = text
  } catch {
    if (!controller.signal.aborted) textContent.value = textFailure
  } finally {
    if (!controller.signal.aborted) loading.value = false
  }
}, { immediate: true })
</script>

<style scoped>
.document-reader {
  --resource-preview-height: 76svh;
  --document-reading-padding: clamp(16px, 5vw, 58px);
  --document-reading-font: 16px;
  border: 1px solid #d6dfd7;
  border-radius: 8px;
  overflow: hidden;
}
</style>
