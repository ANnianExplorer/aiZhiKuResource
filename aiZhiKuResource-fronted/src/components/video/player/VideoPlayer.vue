<template>
  <div class="video-player-container">
    <!-- 转码中 / 排队中 -->
    <div v-if="isPending" class="transcoding-state">
      <a-spin :tip="pendingTip" />
    </div>

    <!-- 转码失败 -->
    <div v-else-if="isFailed" class="transcoding-state failed">
      <CloseCircleOutlined class="failed-icon" />
      <p>视频转码失败，请尝试重新上传</p>
    </div>

    <!-- 转码完成 → hls.js 播放 -->
    <video
      v-else-if="isReady"
      ref="videoRef"
      controls
      class="player"
      :poster="poster"
      playsinline
    />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onBeforeUnmount, watch, nextTick } from 'vue'
import { CloseCircleOutlined } from '@ant-design/icons-vue'
import Hls from 'hls.js'
import { TRANSCODE_STATUS_MAP } from '@/constants/video'

const props = defineProps<{
  playUrl?: string
  poster?: string
  transcodeStatus?: string
  transcodeMode?: string
}>()

const videoRef = ref<HTMLVideoElement>()
let hls: Hls | null = null

const isPending = computed(() => !props.transcodeStatus || props.transcodeStatus === 'pending' || props.transcodeStatus === 'processing')
const isFailed = computed(() => props.transcodeStatus === 'failed')
const isReady = computed(() => props.transcodeStatus === 'completed' && !!props.playUrl)

const pendingTip = computed(() => {
  const status = props.transcodeStatus
  if (status === 'processing') return '视频转码中，请稍后刷新...'
  return '视频排队处理中...'
})

const initPlayer = () => {
  if (!isReady.value || !videoRef.value || !props.playUrl) return

  // VOD 模式由 TCPlayer 处理（P2 实现），当前只处理 FFmpeg/CI 的 HLS
  if (props.transcodeMode === 'vod') return

  if (Hls.isSupported()) {
    hls = new Hls()
    hls.loadSource(props.playUrl)
    hls.attachMedia(videoRef.value)
  } else if (videoRef.value.canPlayType('application/vnd.apple.mpegurl')) {
    // Safari 原生 HLS 支持
    videoRef.value.src = props.playUrl
  }
}

const destroyPlayer = () => {
  hls?.destroy()
  hls = null
}

onMounted(() => nextTick(initPlayer))

// 等 isReady 变为 true 且 DOM 更新后再初始化播放器
watch(isReady, (ready) => {
  if (ready) {
    nextTick(initPlayer)
  } else {
    destroyPlayer()
  }
})

onBeforeUnmount(destroyPlayer)
</script>

<style scoped>
.video-player-container {
  width: min(100%, calc(var(--resource-preview-height, 100vh) * 1.7778));
  aspect-ratio: 16 / 9;
  margin-inline: auto;
  overflow: hidden;
  background: #141c18;
  display: flex;
  align-items: center;
  justify-content: center;
}

.player {
  width: 100%;
  height: 100%;
  object-fit: contain;
}

.transcoding-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  color: var(--az-text-secondary);
}

.transcoding-state.failed {
  color: var(--az-error, #ff4d4f);
}

.failed-icon {
  font-size: 48px;
}

.transcoding-state p {
  margin: 0;
  font-size: 14px;
}
</style>
