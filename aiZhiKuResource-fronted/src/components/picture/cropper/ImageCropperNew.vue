<template>
  <!-- 图片裁剪弹窗组件 (基于 cropper-next-vue) -->
  <a-modal
    class="image-cropper"
    v-model:visible="visible"
    title="编辑图片"
    :footer="false"
    @cancel="closeModal"
    width="1100px"
  >
    <!-- 顶部控制栏：比例与旋转 -->
    <div class="control-panel">
      <a-space direction="vertical" style="width: 100%">
        <div class="row">
          <span class="label-text">裁剪比例：</span>
          <a-radio-group v-model:value="aspectRatio" button-style="solid" @change="handleAspectRatioChange">
            <a-radio-button value="free">自由比例</a-radio-button>
            <a-radio-button value="1:1">1:1</a-radio-button>
            <a-radio-button value="4:3">4:3</a-radio-button>
            <a-radio-button value="16:9">16:9</a-radio-button>
            <a-radio-button value="3:4">3:4</a-radio-button>
            <a-radio-button value="9:16">9:16</a-radio-button>
          </a-radio-group>
        </div>

        <div class="row">
          <span class="label-text">旋转角度：</span>
          <a-slider
            v-model:value="rotateAngle"
            :min="0"
            :max="360"
            :step="1"
            style="width: 250px"
            @change="handleRotateChange"
          />
          <span class="angle-text">{{ rotateAngle }}°</span>
        </div>
      </a-space>
    </div>

    <!-- 主体区域：裁剪 + 预览 -->
    <div class="main-content">
      <!-- 左侧：裁剪区域 -->
      <div class="cropper-wrapper">
        <vue-cropper
          ref="cropperRef"
          :img="imageUrl"
          :wrapper="{ width: '100%', height: '100%' }"
          :default-rotate="rotateAngle"
          :center-box="true"
          :center-wrapper="true"
          :center-box-delay="100"
          :center-wrapper-delay="100"
          :crop-layout="cropLayout"
          :can-scale="true"
          :can-move-box="true"
          @real-time="handlePreview"
        />
      </div>

      <!-- 右侧：实时预览区域 -->
      <div class="preview-wrapper">
        <div class="preview-header">
          <span class="preview-title">📷 实时预览</span>
          <a-tag color="blue" style="font-size: 11px">{{ previews.w?.toFixed(0) || 0 }} × {{ previews.h?.toFixed(0) || 0 }} px</a-tag>
        </div>
        <div class="preview-container">
          <div
            class="preview-box"
            :style="{
              width: previews.w ? Math.min(previews.w, 450) + 'px' : '200px',
              height: previews.h ? Math.min(previews.h, 450) + 'px' : '200px',
              overflow: 'hidden'
            }"
          >
            <img
              v-if="previews.url"
              :src="previews.url"
              class="realtime-image"
              :style="previews.img"
              alt="realtime preview"
            />
          </div>
        </div>
      </div>
    </div>

    <!-- 底部操作按钮 -->
    <div class="image-cropper-actions">
      <a-space wrap :size="[8, 8]">
        <a-button size="small" @click="rotateLeft">↺ 左旋</a-button>
        <a-button size="small" @click="rotateRight">↻ 右旋</a-button>
        <a-divider type="vertical" />
        <a-button size="small" @click="zoomIn">🔍 放大</a-button>
        <a-button size="small" @click="zoomOut">🔎 缩小</a-button>
        <a-divider type="vertical" />
        <a-button size="small" @click="resetCrop">🔄 重置</a-button>
        <a-button type="primary" size="small" :loading="loading" @click="handleConfirm">✓ 确认裁剪</a-button>
      </a-space>
    </div>

    <!-- 详细操作提示 -->
    <a-alert type="info" show-icon style="margin-top: 12px">
      <template #message>
        <span style="font-weight: 500">💡 操作指南</span>
      </template>
      <template #description>
        <div style="font-size: 12px; line-height: 1.8; color: rgba(0, 0, 0, 0.65)">
          <div>• <strong>裁剪调整</strong>：拖动裁剪框的边框或角点可调整大小，拖动内部可移动位置</div>
          <div>• <strong>图片操作</strong>：鼠标滚轮缩放图片，按住左键拖动可调整图片位置</div>
          <div>• <strong>旋转功能</strong>：点击「左旋/右旋」按钮每次旋转 90°，滑块显示当前角度</div>
          <div>• <strong>比例切换</strong>：选择固定比例后裁剪框将锁定宽高比，自由比例可任意调整</div>
          <div>• <strong>实时预览</strong>：右侧面板实时显示裁剪后的效果及最终尺寸</div>
        </div>
      </template>
    </a-alert>
  </a-modal>
</template>

<script setup lang="ts">
import { ref, computed, nextTick } from 'vue'
import { uploadPicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import { VueCropper } from 'cropper-next-vue'
import 'cropper-next-vue/style.css'

interface Props {
  imageUrl?: string
  picture?: API.PictureVO
  spaceId?: number
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

const cropperRef = ref()
const visible = ref(false)
const loading = ref(false)

// 核心状态变量
const aspectRatio = ref('free')
const rotateAngle = ref(0)
const cropLayout = ref({ width: 320, height: 320 })

// 实时预览数据
const previews = ref<any>({
  w: 0,
  h: 0,
  url: '',
  img: {
    width: '0px',
    height: '0px',
    transform: '',
  }
})

/**
 * 打开弹窗
 */
const openModal = () => {
  visible.value = true
  resetCrop()
}

const closeModal = () => {
  visible.value = false
}

/**
 * 实时预览回调
 */
const handlePreview = (payload: any) => {
  previews.value.w = payload.w
  previews.value.h = payload.h
  previews.value.url = payload.url
  previews.value.img = payload.img
}

/**
 * 旋转角度变化处理（支持任意角度）
 */
const handleRotateChange = (value: number) => {
  rotateAngle.value = value
  // 使用 setRotateAngle 设置旋转角度
  if (cropperRef.value) {
    cropperRef.value.setRotateAngle(value)
  }
}

/**
 * 切换比例
 */
const handleAspectRatioChange = () => {
  if (aspectRatio.value === 'free') {
    cropLayout.value = { width: 320, height: 320 }
  } else {
    const [width, height] = aspectRatio.value.split(':').map(Number)
    cropLayout.value = {
      width: 320,
      height: 320 * (height / width)
    }
  }

  if (cropperRef.value) {
    cropperRef.value.setCropLayout(cropLayout.value)
  }
}

/**
 * 向左旋转90度
 */
const rotateLeft = () => {
  if (!cropperRef.value) return
  cropperRef.value.rotateLeft()
  const newAngle = normalizeRotate(rotateAngle.value - 90)
  rotateAngle.value = newAngle
}

/**
 * 向右旋转90度
 */
const rotateRight = () => {
  if (!cropperRef.value) return
  cropperRef.value.rotateRight()
  const newAngle = normalizeRotate(rotateAngle.value + 90)
  rotateAngle.value = newAngle
}

/**
 * 放大
 */
const zoomIn = () => {
  if (!cropperRef.value) return
  cropperRef.value.changeScale(0.1)
}

/**
 * 缩小
 */
const zoomOut = () => {
  if (!cropperRef.value) return
  cropperRef.value.changeScale(-0.1)
}

/**
 * 重置所有状态
 */
const resetCrop = () => {
  rotateAngle.value = 0
  aspectRatio.value = 'free'
  previews.value = {
    w: 0,
    h: 0,
    url: '',
    img: {
      width: '0px',
      height: '0px',
      transform: '',
    }
  }

  if (cropperRef.value) {
    cropperRef.value.rotateClear()
    // 重新加载图片
    cropperRef.value.reload()
  }

  message.success('已重置')
}

/**
 * 规范化角度到 0-360
 */
const normalizeRotate = (val: number) => {
  const r = ((val % 360) + 360) % 360
  return r
}

/**
 * 确认并上传
 */
const handleConfirm = async () => {
  if (!cropperRef.value) return

  loading.value = true
  try {
    // 获取裁剪后的 Canvas
    const canvas = await cropperRef.value.getCropBlob()

    const fileName = (props.picture?.name || 'image') + '.png'
    const file = new File([canvas], fileName, { type: 'image/png' })
    handleUpload({ file })
  } catch (error) {
    message.error('裁剪失败')
  } finally {
    loading.value = false
  }
}

const handleUpload = async ({ file }: any) => {
  loading.value = true
  try {
    const params: API.PictureUploadRequest = props.picture?.id ? { id: props.picture.id } : {}
    params.spaceId = props.spaceId

    const formData = new FormData()
    formData.append('file', file)

    const res = await uploadPicture(params, {}, {
      headers: { 'Content-Type': 'multipart/form-data' },
      data: formData,
    })

    if (res.data.code === 0 && res.data.data) {
      message.success('上传成功！')
      props.onSuccess?.(res.data.data)
      closeModal()
    } else {
      message.error('上传失败：' + res.data.message)
    }
  } catch (error) {
    message.error('处理异常')
  } finally {
    loading.value = false
  }
}

defineExpose({
  openModal
})
</script>

<style scoped>
.control-panel {
  margin-bottom: 16px;
  padding: 12px;
  background: #f5f5f5;
  border-radius: 4px;
}
.row {
  display: flex;
  align-items: center;
  gap: 12px;
}

/* 主体布局：左裁剪 + 右预览 */
.main-content {
  display: flex;
  gap: 16px;
  margin-bottom: 16px;
}

.cropper-wrapper {
  flex: 1;
  height: 480px;
  background: repeating-conic-gradient(#f0f0f0 0% 25%, transparent 0% 50%) 50% / 20px 20px;
  border-radius: 4px;
  border: 1px solid #e8e8e8;
}

.preview-wrapper {
  width: 480px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 12px;
  background: #fafafa;
  border-radius: 6px;
  border: 1px solid #e8e8e8;
}

.preview-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 8px;
  border-bottom: 1px solid #e8e8e8;
}

.preview-title {
  font-weight: 500;
  font-size: 13px;
  color: rgba(0, 0, 0, 0.85);
}

.preview-container {
  display: flex;
  align-items: center;
  justify-content: center;
  min-height: 400px;
  max-height: 500px;
  overflow: auto;
}

.preview-box {
  border: 2px solid #1890ff;
  border-radius: 4px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.15);
  background: #fff;
  overflow: hidden;
}

.label-text {
  font-weight: 500;
  min-width: 70px;
  font-size: 13px;
}

.angle-text {
  font-size: 13px;
  font-weight: 500;
  color: #1890ff;
  min-width: 40px;
}
</style>
