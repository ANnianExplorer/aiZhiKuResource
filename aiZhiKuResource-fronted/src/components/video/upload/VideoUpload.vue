<template>
  <div class="video-upload">
    <a-form-item label="视频标题" required>
      <a-input
        v-model:value="titleModel"
        :maxlength="100"
        placeholder="上传前请先填写标题"
        allow-clear
      />
    </a-form-item>

    <a-upload-dragger
      v-if="!uploadedVideo"
      :show-upload-list="false"
      :custom-request="handleUpload"
      :before-upload="beforeUpload"
      :disabled="!canUpload"
      accept=".mp4"
      @drop="onDragState(false)"
      @dragover="onDragState(true)"
      @dragleave="onDragState(false)"
    >
      <div class="upload-drop-zone" :class="{ dragover: isDragging }">
        <div v-if="loading" class="upload-progress">
          <a-progress :percent="uploadPercent" status="active" />
          <p>{{ uploadingFileName }}</p>
        </div>
        <template v-else>
          <div class="upload-icon">
            <PlayCircleOutlined />
          </div>
          <p class="upload-title">拖拽视频文件到此处，或点击选择</p>
          <p class="upload-hint">首发仅支持 MP4，最大 {{ maxFileSizeMB }}MB、120 秒</p>
        </template>
      </div>
    </a-upload-dragger>

    <div v-else class="file-info-card az-glass">
      <div class="file-icon-wrap">
        <PlayCircleOutlined />
      </div>
      <div class="file-meta">
        <strong>{{ titleModel || uploadedVideo?.title }}</strong>
        <span>{{ formatMeta }}</span>
        <a-tag v-if="transcodeLabel" :color="transcodeColor">{{ transcodeLabel }}</a-tag>
      </div>
      <a-button shape="round" @click="resetUpload">替换文件</a-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { PlayCircleOutlined } from '@ant-design/icons-vue'
import { message, type UploadProps } from 'ant-design-vue'
import request from '@/request'
import { VIDEO_MAX_FILE_SIZE_MB, TRANSCODE_STATUS_MAP } from '@/constants/video'
import {
  UPLOAD_REQUEST_ID_HEADER,
  clearUploadRequestId,
  fileRequestKey,
  showUploadError,
  uploadRequestIdFor,
} from '@/utils/uploadAdmission'

interface Props {
  spaceId?: number | string
  videoId?: number
  title: string
  existingVideo?: API.VideoVO
  onSuccess?: (video: API.VideoVO) => void
}

const props = defineProps<Props>()
const emit = defineEmits<{
  'update:title': [value: string]
}>()

const maxFileSizeMB = VIDEO_MAX_FILE_SIZE_MB

const titleModel = computed({
  get: () => props.title,
  set: (val: string) => emit('update:title', val),
})

const loading = ref(false)
const uploadPercent = ref(0)
const uploadingFileName = ref('')
const isDragging = ref(false)
const uploadedVideo = ref<API.VideoVO>(props.existingVideo)

// 编辑模式下同步父组件加载的已有视频
watch(() => props.existingVideo, (vid) => {
  if (vid) uploadedVideo.value = vid
})

const canUpload = computed(() => !!props.title?.trim())

const formatMeta = computed(() => {
  const v = uploadedVideo.value
  if (!v) return ''
  const parts: string[] = []
  if (v.fileFormat) parts.push(v.fileFormat.toUpperCase())
  if (v.fileSize) parts.push(formatSize(v.fileSize))
  return parts.join(' · ')
})

const transcodeLabel = computed(() => {
  const status = uploadedVideo.value?.transcodeStatus
  if (!status || status === 'completed') return ''
  return TRANSCODE_STATUS_MAP[status] || status
})

const transcodeColor = computed(() => {
  const status = uploadedVideo.value?.transcodeStatus
  if (status === 'pending') return 'blue'
  if (status === 'processing') return 'orange'
  if (status === 'failed') return 'red'
  return 'default'
})

const formatSize = (bytes: number) => {
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

const onDragState = (active: boolean) => {
  isDragging.value = active
}

const beforeUpload = (file: UploadProps['fileList'][number]) => {
  if (!props.title?.trim()) {
    message.warning('请先填写视频标题')
    return false
  }
  const maxBytes = maxFileSizeMB * 1024 * 1024
  if (file.size > maxBytes) {
    message.error(`文件不能超过 ${maxFileSizeMB}MB`)
    return false
  }
  return true
}

const handleUpload = async ({ file, onProgress }: any) => {
  loading.value = true
  uploadPercent.value = 0
  uploadingFileName.value = file.name
  const requestKey = fileRequestKey(file)
  try {
    const requestBody: API.VideoUploadRequest = {
      title: props.title.trim(),
      spaceId: props.spaceId ? (props.spaceId as unknown as number) : undefined,
      id: props.videoId,
    }
    const formData = new FormData()
    formData.append('file', file)
    // ⚠️ 将 JSON 元数据作为 Blob 追加（后端 @RequestPart 分别接收 file 和 request）
    formData.append(
      'request',
      new Blob([JSON.stringify(requestBody)], { type: 'application/json' }),
    )

    // ⚠️ 生成的 uploadVideo API 签名不支持 multipart，直接调 request
    const res = await request<API.BaseResponseVideoVO>('/video/upload', {
      method: 'POST',
      headers: {
        'Content-Type': 'multipart/form-data',
        [UPLOAD_REQUEST_ID_HEADER]: uploadRequestIdFor(requestKey),
      },
      data: formData,
      onUploadProgress: (e: ProgressEvent) => {
        if (e.total) {
          const percent = Math.round((e.loaded / e.total) * 100)
          uploadPercent.value = percent
          onProgress?.({ percent })
        }
      },
    })

    if (res.data.code === 0 && res.data.data) {
      clearUploadRequestId(requestKey)
      message.success('上传成功，视频正在转码处理中')
      uploadedVideo.value = res.data.data
      props.onSuccess?.(res.data.data)
    } else {
      message.error('上传失败，' + res.data.message)
    }
  } catch (error) {
    showUploadError(error, '视频上传失败')
  } finally {
    loading.value = false
    uploadPercent.value = 0
    uploadingFileName.value = ''
  }
}

const resetUpload = () => {
  uploadedVideo.value = undefined
}

defineExpose({ uploadedVideo })
</script>

<style scoped>
.video-upload :deep(.ant-upload-drag) {
  border: none !important;
  background: transparent !important;
  padding: 0 !important;
}

.upload-drop-zone {
  min-height: 320px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  padding: 28px;
  border: 1px dashed var(--az-border-subtle);
  border-radius: 28px;
  background: rgba(255, 255, 255, 0.42);
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.upload-drop-zone.dragover {
  animation: az-border-breathe 1.2s ease-in-out infinite;
  background: rgba(127, 155, 138, 0.08);
}

.upload-icon {
  width: 72px;
  height: 72px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 26px;
  font-size: 30px;
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.14);
}

.upload-title {
  margin: 0;
  color: var(--az-text-primary);
  font-size: 18px;
  font-weight: 800;
}

.upload-hint {
  margin: 0;
  color: var(--az-text-tertiary);
}

.upload-progress {
  width: min(360px, 90%);
  text-align: center;
}

.file-info-card {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 20px;
  border-radius: 24px;
}

.file-icon-wrap {
  width: 56px;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 18px;
  font-size: 24px;
}

.file-meta {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.file-meta strong {
  color: var(--az-text-primary);
}

.file-meta span {
  color: var(--az-text-secondary);
  font-size: 13px;
}

@keyframes az-border-breathe {
  0%,
  100% {
    border-color: var(--az-border-subtle);
  }
  50% {
    border-color: var(--az-accent-strong);
  }
}
</style>
