<template>
  <!-- 图片裁剪弹窗组件 (基于 cropper-next-vue) -->
  <a-modal
    class="image-cropper"
    v-model:open="visible"
    title="编辑图片"
    :footer="false"
    @cancel="closeModal"
    width="760px"
  >
    <!-- 顶部控制栏：比例与旋转 -->
    <div class="control-panel" v-if="!isTeamSpace">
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

        <div class="row" v-if="aspectRatio === 'free'">
          <span class="label-text">裁剪框宽：</span>
          <a-slider v-model:value="customWidth" :min="100" :max="500" :step="10" style="width: 150px" @change="updateCustomSize" />
          <span class="label-text" style="margin-left: 16px">裁剪框高：</span>
          <a-slider v-model:value="customHeight" :min="100" :max="500" :step="10" style="width: 150px" @change="updateCustomSize" />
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
              width: previews.w ? Math.min(previews.w, 220) + 'px' : '150px',
              height: previews.h ? Math.min(previews.h, 220) + 'px' : '150px',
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

    <!-- 协同编辑操作 -->
    <div class="image-edit-actions" v-if="isTeamSpace" style="text-align: center">
      <a-space>
        <a-button v-if="!collaborationConnected" disabled>协同编辑未连接</a-button>
        <a-button v-if="editingUser" disabled> {{ editingUser.userName }}正在编辑</a-button>
        <a-button v-if="canEnterEdit" type="primary" ghost @click="enterEdit">进入编辑</a-button>
        <a-button v-if="canExitEdit" danger ghost @click="exitEdit">退出编辑</a-button>
      </a-space>
    </div>
    <div style="height: 12px"></div>
    <!-- 底部操作按钮 -->
    <div class="image-cropper-actions" style="text-align: center">
      <a-space wrap :size="[8, 8]">
        <a-button size="small" @click="rotateLeft" :disabled="!canEdit">↺ 左旋</a-button>
        <a-button size="small" @click="rotateRight" :disabled="!canEdit">↻ 右旋</a-button>
        <a-divider type="vertical" />
        <a-button size="small" @click="zoomIn" :disabled="!canEdit">🔍 放大</a-button>
        <a-button size="small" @click="zoomOut" :disabled="!canEdit">🔎 缩小</a-button>
        <a-divider type="vertical" />
<!--        <a-button size="small" @click="resetCrop">🔄 重置</a-button>-->
        <a-button type="primary" size="small" :loading="loading" :disabled="!canEdit" @click="handleConfirm">✓ 确认裁剪</a-button>
      </a-space>
    </div>

    <!-- 详细操作提示 -->
    <a-alert type="info" show-icon style="margin-top: 8px; padding: 4px 12px">
      <template #message>
        <span style="font-weight: 500; font-size: 12px">💡 操作指南</span>
      </template>
      <template #description>
        <div style="font-size: 11px; line-height: 1.5; color: rgba(0, 0, 0, 0.65)">
          • <strong>裁剪调整</strong>：选择固定比例或在自由比例下使用滑块调整裁剪框大小 &nbsp;<br/>
          • <strong>图片操作</strong>：鼠标滚轮缩放，按住左键拖动图片调整位置（基于图片而非裁剪区本身） <br/>
          • <strong>旋转功能</strong>：点击「左旋/右旋」每次旋转 90°
        </div>
      </template>
    </a-alert>
  </a-modal>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, watch } from 'vue'
import { uploadPicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import { VueCropper } from 'cropper-next-vue'
import 'cropper-next-vue/style.css'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import PictureEditWebSocket from '@/utils/pictureEditWebSocket'
import { PICTURE_EDIT_ACTION_ENUM, PICTURE_EDIT_MESSAGE_TYPE_ENUM } from '@/constants/picture'
import { SPACE_TYPE_ENUM } from '@/constants/space'

interface Props {
  imageUrl?: string
  picture?: API.PictureVO
  spaceId?: number
  space?: API.SpaceVO
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

const cropperRef = ref()
const visible = ref(false)
const loading = ref(false)

// 核心状态变量
const aspectRatio = ref('free')
const rotateAngle = ref(0)
const customWidth = ref(240)
const customHeight = ref(240)
const cropLayout = ref({ width: 240, height: 240 })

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

// 关闭弹窗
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
    cropLayout.value = { width: customWidth.value, height: customHeight.value }
  } else {
    const [width, height] = aspectRatio.value.split(':').map(Number)
    cropLayout.value = {
      width: 240,
      height: 240 * (height / width)
    }
  }

  if (cropperRef.value) {
    cropperRef.value.setCropLayout(cropLayout.value)
  }
}

/**
 * 自由比例下更新宽高
 */
const updateCustomSize = () => {
  if (aspectRatio.value === 'free') {
    cropLayout.value = { width: customWidth.value, height: customHeight.value }
    if (cropperRef.value) {
      cropperRef.value.setCropLayout(cropLayout.value)
    }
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
  editAction(PICTURE_EDIT_ACTION_ENUM.ROTATE_LEFT)
}

/**
 * 向右旋转90度
 */
const rotateRight = () => {
  if (!cropperRef.value) return
  cropperRef.value.rotateRight()
  const newAngle = normalizeRotate(rotateAngle.value + 90)
  rotateAngle.value = newAngle
  editAction(PICTURE_EDIT_ACTION_ENUM.ROTATE_RIGHT)
}

/**
 * 放大
 */
const zoomIn = () => {
  if (!cropperRef.value) return
  const el = cropperRef.value.$el
  if (el) {
    const rect = el.getBoundingClientRect()
    const clientX = rect.left + rect.width / 2
    const clientY = rect.top + rect.height / 2
    el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, clientX, clientY }))
    window.dispatchEvent(new WheelEvent('wheel', { deltaY: -100, wheelDelta: 120, clientX, clientY, bubbles: true, cancelable: true }))
  }
  editAction(PICTURE_EDIT_ACTION_ENUM.ZOOM_IN)
}

/**
 * 缩小
 */
const zoomOut = () => {
  if (!cropperRef.value) return
  const el = cropperRef.value.$el
  if (el) {
    const rect = el.getBoundingClientRect()
    const clientX = rect.left + rect.width / 2
    const clientY = rect.top + rect.height / 2
    el.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, clientX, clientY }))
    window.dispatchEvent(new WheelEvent('wheel', { deltaY: 100, wheelDelta: -120, clientX, clientY, bubbles: true, cancelable: true }))
  }
  editAction(PICTURE_EDIT_ACTION_ENUM.ZOOM_OUT)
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

// --------------- WebSocket 协同实时编辑 --------------
const loginUserStore = useLoginUserStore()
// 当前持有图片编辑权的用户
const editingUser = ref<API.UserVO>()
// 协同编辑 WebSocket 是否已建立连接（未连接时禁用进入编辑操作）
const collaborationConnected = ref(false)
// 已连接且当前无人编辑时，可点击进入编辑
const canEnterEdit = computed(() => {
  return collaborationConnected.value && !editingUser.value
})
// 已连接且当前编辑者为本人时，可点击退出编辑（实时读取 store 防止登录态变更后闭包陈旧）
const canExitEdit = computed(() => {
  const userId = loginUserStore.loginUser.id
  return collaborationConnected.value && userId != null && editingUser.value?.id === userId
})
// 可以编辑（非团队空间直接允许，团队空间仅当前编辑者允许）
const canEdit = computed(() => {
  // 不是团队空间，则默认可编辑
  if (!isTeamSpace.value) {
    return true
  }
  return canExitEdit.value
})

let websocket: PictureEditWebSocket | null = null

// 创建并绑定单次 WebSocket 协同连接（由下方 watch 的 onCleanup 统一负责断开与状态重置）
const createWebsocket = (pictureId: number) => {
  const connection = new PictureEditWebSocket(pictureId)
  connection.on('open', () => {
    collaborationConnected.value = true
  })
  connection.on('close', () => {
    if (collaborationConnected.value) message.warning('协同编辑连接已断开，请重新打开编辑窗口')
    collaborationConnected.value = false
    editingUser.value = undefined
  })
  connection.on('error', (error) => {
    collaborationConnected.value = false
    editingUser.value = undefined
    message.error(error instanceof Error ? error.message : '协同编辑连接失败')
  })

  // 监听通知消息
  connection.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.INFO, (msg) => {
    console.log('收到通知消息：', msg)
    message.info(msg.message)
  })

  // 监听错误消息
  connection.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.ERROR, (msg) => {
    console.log('收到错误消息：', msg)
    message.error(msg.message)
  })

  // 监听进入编辑状态消息
  connection.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.ENTER_EDIT, (msg) => {
    console.log('收到进入编辑状态消息：', msg)
    message.info(msg.message)
    editingUser.value = msg.user
  })

  // 监听编辑操作消息
  connection.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.EDIT_ACTION, (msg) => {
    console.log('收到编辑操作消息：', msg)
    message.info(msg.message || '接收到了协同编辑操作')
    switch (msg.editAction) {
      case PICTURE_EDIT_ACTION_ENUM.ROTATE_LEFT:
        cropperRef.value.rotateLeft()
        break
      case PICTURE_EDIT_ACTION_ENUM.ROTATE_RIGHT:
        cropperRef.value.rotateRight()
        break
      case PICTURE_EDIT_ACTION_ENUM.ZOOM_IN:
        if (cropperRef.value && cropperRef.value.$el) {
          const el1 = cropperRef.value.$el;
          const rect1 = el1.getBoundingClientRect();
          const cx1 = rect1.left + rect1.width / 2;
          const cy1 = rect1.top + rect1.height / 2;
          el1.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, clientX: cx1, clientY: cy1 }));
          window.dispatchEvent(new WheelEvent('wheel', { deltaY: -100, clientX: cx1, clientY: cy1, bubbles: true, cancelable: true }));
        }
        break
      case PICTURE_EDIT_ACTION_ENUM.ZOOM_OUT:
        if (cropperRef.value && cropperRef.value.$el) {
          const el2 = cropperRef.value.$el;
          const rect2 = el2.getBoundingClientRect();
          const cx2 = rect2.left + rect2.width / 2;
          const cy2 = rect2.top + rect2.height / 2;
          el2.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, clientX: cx2, clientY: cy2 }));
          window.dispatchEvent(new WheelEvent('wheel', { deltaY: 100, clientX: cx2, clientY: cy2, bubbles: true, cancelable: true }));
        }
        break
    }
  })

  // 监听退出编辑状态消息
  connection.on(PICTURE_EDIT_MESSAGE_TYPE_ENUM.EXIT_EDIT, (msg) => {
    console.log('收到退出编辑状态消息：', msg)
    message.info(msg.message)
    editingUser.value = undefined
  })
  return connection
}

// 进入编辑状态
const enterEdit = () => {
  if (websocket) {
    // 发送进入编辑状态的消息
    websocket.sendMessage({
      type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.ENTER_EDIT,
    })
  }
}

// 退出编辑状态
const exitEdit = () => {
  if (websocket) {
    // 发送退出编辑状态的消息
    websocket.sendMessage({
      type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.EXIT_EDIT,
    })
  }
}

// 编辑图片操作
const editAction = (action: string) => {
  if (websocket) {
    // 发送编辑操作的请求
    websocket.sendMessage({
      type: PICTURE_EDIT_MESSAGE_TYPE_ENUM.EDIT_ACTION,
      editAction: action,
    })
  }
}
// 是否为团队空间
const isTeamSpace = computed(() => {
  return props.space?.spaceType === SPACE_TYPE_ENUM.TEAM;
})


// 监听弹窗显隐、团队空间状态、图片与登录用户变化，统一管理 WebSocket 生命周期（sync 确保关闭弹窗立即释放连接）
watch(
  [visible, isTeamSpace, () => props.picture?.id, () => loginUserStore.loginUser.id],
  ([open, team, pictureId], _previous, onCleanup) => {
    if (!open || !team || !pictureId) return
    const connection = createWebsocket(pictureId)
    websocket = connection
    // 依赖变化或组件卸载时自动中止换票/关闭连接并重置协同状态
    onCleanup(() => {
      connection.disconnect()
      websocket = null
      collaborationConnected.value = false
      editingUser.value = undefined
    })
    void connection.connect()
  },
  { flush: 'sync' },
)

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
  height: 300px;
  background: repeating-conic-gradient(#f0f0f0 0% 25%, transparent 0% 50%) 50% / 20px 20px;
  border-radius: 4px;
  border: 1px solid #e8e8e8;
}

.preview-wrapper {
  width: 260px;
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
  min-height: 220px;
  max-height: 250px;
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
