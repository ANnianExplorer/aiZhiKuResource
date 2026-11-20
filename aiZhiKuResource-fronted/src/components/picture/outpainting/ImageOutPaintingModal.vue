<template>
  <a-modal
    class="image-out-painting-modal"
    v-model:open="visible"
    title="AI 扩图"
    :footer="false"
    @cancel="closeModal"
  >
    <a-row gutter="16">
      <a-col span="12">
        <h4>原始图片</h4>
        <img :src="picture?.accessUrl || picture?.url" :alt="picture?.name" style="max-width: 100%" />
      </a-col>
      <a-col span="12">
        <h4>扩图结果</h4>
        <img
          v-if="resultImageUrl"
          :src="resultImageUrl"
          :alt="picture?.name"
          style="max-width: 100%"
        />
      </a-col>
    </a-row>
    <div style="margin-bottom: 16px" />
    <a-flex justify="center" gap="16">
      <a-button type="primary" :loading="!!taskId" ghost @click="createTask">生成图片</a-button>
      <a-button v-if="resultImageUrl" type="primary" :loading="uploadLoading" @click="handleUpload">
        应用结果
      </a-button>
    </a-flex>
    <!-- 详细操作提示 -->
    <a-alert type="info" show-icon style="margin-top: 12px">
      <template #message>
        <span style="font-weight: 500">💡 操作指南</span>
      </template>
      <template #description>
        <div style="font-size: 12px; line-height: 1.8; color: rgba(0, 0, 0, 0.65)">
          <div>• <strong>图像格式</strong>：JPG、JPEG、PNG、HEIF、WEBP</div>
          <div>• <strong>图像大小</strong>：不超过10MB</div>
          <div>• <strong>图像分辨率</strong>：不低于512×512像素且不超过4096×4096像素</div>
          <div>• <strong>图像单边长度范围</strong>：[512, 4096]，单位像素</div>
        </div>
      </template>
    </a-alert>
  </a-modal>
</template>

<script lang="ts" setup>
import { ref } from 'vue'
import {
  createOutPaintingTask, getOutPaintingTaskResult, uploadPictureByUrl

} from '@/api/pictureController'
import { message } from 'ant-design-vue'
import {
  UPLOAD_REQUEST_ID_HEADER,
  clearUploadRequestId,
  showUploadError,
  uploadRequestIdFor,
} from '@/utils/uploadAdmission'

interface Props {
  picture?: API.PictureVO
  spaceId?: number
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

const resultImageUrl = ref<string>('')

// 任务 id
const taskId = ref<string>()

/**
 * 创建任务
 */
const createTask = async () => {
  if (!props.picture?.id) {
    return
  }
  const res = await createOutPaintingTask({
    pictureId: props.picture.id,
    // 根据需要设置扩图参数
    parameters: {
      xScale: 2,
      yScale: 2,
    },
  })
  if (res.data.code === 0 && res.data.data) {
    message.success('创建任务成功，请耐心等待，不要退出界面')
    console.log(res.data.data.output.taskId)
    taskId.value = res.data.data.output.taskId
    // 开启轮询
    startPolling()
  } else {
    message.error('图片任务失败，' + res.data.message)
  }
}

// 轮询定时器
let pollingTimer: NodeJS.Timeout = null

// 开始轮询
const startPolling = () => {
  if (!taskId.value) {
    return
  }

  pollingTimer = setInterval(async () => {
    try {
      const res = await getOutPaintingTaskResult({
        taskId: taskId.value,
      })
      if (res.data.code === 0 && res.data.data) {
        const taskResult = res.data.data.output
        if (taskResult.taskStatus === 'SUCCEEDED') {
          message.success('扩图任务执行成功')
          resultImageUrl.value = taskResult.outputImageUrl
          // 清理轮询
          clearPolling()
        } else if (taskResult.taskStatus === 'FAILED') {
          message.error('扩图任务执行失败' + res.data.data.output.message)
          // 清理轮询
          clearPolling()
        }
      }
    } catch (error) {
      console.error('扩图任务轮询失败', error)
      message.error('扩图任务轮询失败，' + error.message)
      // 清理轮询
      clearPolling()
    }
  }, 3000) // 每 3 秒轮询一次
}

// 清理轮询
const clearPolling = () => {
  if (pollingTimer) {
    clearInterval(pollingTimer)
    pollingTimer = null
    taskId.value = null
  }
}

// 是否正在上传
const uploadLoading = ref(false)

/**
 * 上传图片
 * @param file
 */
const handleUpload = async () => {
  uploadLoading.value = true
  try {
    const params: API.PictureUploadRequest = {
      fileUrl: resultImageUrl.value,
      spaceId: props.spaceId,
    }
    if (props.picture) {
      params.id = props.picture.id
    }
    // alert('即将上传图片，图片URL为：' + params.fileUrl)
    // // 去掉?之后的后缀
    // params.fileUrl = params.fileUrl.split('?')[0]
    // alert('即将上传图片，图片URL为：' + params.fileUrl)
    const requestKey = `url:${resultImageUrl.value || ''}`
    const res = await uploadPictureByUrl(params, {
      headers: {
        'Content-Type': 'application/json',
        [UPLOAD_REQUEST_ID_HEADER]: uploadRequestIdFor(requestKey),
      },
    })
    if (res.data.code === 0 && res.data.data) {
      clearUploadRequestId(requestKey)
      message.success('图片上传成功')
      // 将上传成功的图片信息传递给父组件
      props.onSuccess?.(res.data.data)
      // 关闭弹窗
      closeModal()
    } else {
      message.error('图片上传失败，' + res.data.message)
    }
  } catch (error) {
    showUploadError(error, '图片上传失败')
  }
  uploadLoading.value = false
}

// 是否可见
const visible = ref(false)

// 打开弹窗
const openModal = () => {
  visible.value = true
}

// 关闭弹窗
const closeModal = () => {
  // 轮询过程中关闭弹窗，清理轮询
  clearPolling()
  visible.value = false
}

// 暴露函数给父组件
defineExpose({
  openModal,
})
</script>

<style>
.image-out-painting-modal {
  text-align: center;
}
</style>
