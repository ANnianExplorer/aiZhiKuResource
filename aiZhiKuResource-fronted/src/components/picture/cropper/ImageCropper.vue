<template>
  <!-- 图片裁剪弹窗组件 -->
  <a-modal class="image-cropper"
           v-model:visible="visible"
           title="编辑图片"
           :footer="false"
           @cancel="closeModal"
           width="800px"
  >
    <!-- 裁剪比例选择器 -->
    <div class="aspect-ratio-selector">
      <a-space direction="vertical" style="width: 100%">
        <span class="label-text">裁剪比例：</span>
        <a-radio-group v-model:value="aspectRatio" button-style="solid" @change="handleAspectRatioChange">
          <a-radio-button value="free">自由比例</a-radio-button>
          <a-radio-button value="1:1">1:1</a-radio-button>
          <a-radio-button value="4:3">4:3</a-radio-button>
          <a-radio-button value="16:9">16:9</a-radio-button>
          <a-radio-button value="3:4">3:4</a-radio-button>
          <a-radio-button value="9:16">9:16</a-radio-button>
        </a-radio-group>
      </a-space>
    </div>

    <!-- vue-cropper 裁剪组件 -->
    <vue-cropper
      ref="cropperRef"
      :img="localImageUrl"
      :autoCrop="true"
      :fixedBox="false"
      :centerBox="true"
      :canMoveBox="true"
      :info="true"
      outputType="png"
      :fixed="aspectRatio !== 'free'"
      :fixedNumber="currentAspectRatio"
      :canScale="true"
      :high="true"
      :mode="'contain'"
      :outputSize="1"
    />

    <div style="margin-bottom: 16px" />

    <!-- 操作按钮区域 -->
    <div class="image-cropper-actions">
      <a-space wrap :size="[12, 12]">
        <!-- 旋转操作 -->
        <a-button @click="rotateLeft">
          <template #icon>↺</template>
          左旋90°
        </a-button>
        <a-button @click="rotateRight">
          <template #icon>↻</template>
          右旋90°
        </a-button>

        <a-divider type="vertical" style="height: 24px" />

        <!-- 缩放操作 -->
        <a-button @click="zoomIn">
          <template #icon>🔍</template>
          放大
        </a-button>
        <a-button @click="zoomOut">
          <template #icon>🔎</template>
          缩小
        </a-button>

        <a-divider type="vertical" style="height: 24px" />

        <!-- 重置和确认 -->
        <a-button @click="resetCrop">
          <template #icon>🔄</template>
          重置
        </a-button>

        <a-button type="primary" :loading="loading" @click="handleConfirm">
          <template #icon>✓</template>
          确认裁剪
        </a-button>
      </a-space>
    </div>

    <!-- 操作提示 -->
    <a-alert
      message="操作提示"
      type="info"
      show-icon
      style="margin-top: 16px"
    >
      <template #description>
        <ul style="margin: 0; padding-left: 20px; font-size: 12px; line-height: 1.8">
          <li>鼠标滚轮：缩放图片大小</li>
          <li>拖动图片：调整图片位置</li>
          <li>拖动裁剪框：调整裁剪区域位置和大小</li>
          <li>选择比例：固定裁剪框宽高比（自由比例可任意调整）</li>
        </ul>
      </template>
    </a-alert>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { uploadPicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import 'vue-cropper/dist/index.css'

/**
 * 组件属性定义
 */
interface Props {
  imageUrl?: string              // 待裁剪的图片URL
  picture?: API.PictureVO        // 图片对象（用于获取名称等信息）
  spaceId?: number               // 空间ID
  onSuccess?: (newPicture: API.PictureVO) => void  // 裁剪成功后的回调函数
}

const props = defineProps<Props>()

// 裁剪组件的引用，用于调用 vue-cropper 的方法
const cropperRef = ref()
// 上传加载状态
const loading = ref<boolean>(false)
// 弹窗可见性控制
const visible = ref(false)
// 当前选中的裁剪比例
const aspectRatio = ref('free')
// 本地图片URL（用于重置功能）
const localImageUrl = ref<string>('')

/**
 * 计算当前裁剪比例的数值数组
 * @returns [宽度, 高度] 或 [0, 0]（自由比例）
 */
const currentAspectRatio = computed(() => {
  if (aspectRatio.value === 'free') return [0, 0]
  const [width, height] = aspectRatio.value.split(':').map(Number)
  return [width, height]
})

/**
 * 打开裁剪弹窗
 */
const openModal = () => {
  visible.value = true
  aspectRatio.value = 'free'
  // 初始化本地图片URL
  localImageUrl.value = props.imageUrl || ''
}

/**
 * 关闭裁剪弹窗
 */
const closeModal = () => {
  visible.value = false
}

/**
 * 处理裁剪比例变化事件
 * 切换比例后重新生成裁剪框以适应新比例
 */
const handleAspectRatioChange = () => {
  setTimeout(() => {
    cropperRef.value?.goAutoCrop()
  }, 100)
}

/**
 * 向左旋转90度
 */
const rotateLeft = () => {
  cropperRef.value?.rotateLeft()
}

/**
 * 向右旋转90度
 */
const rotateRight = () => {
  cropperRef.value?.rotateRight()
}

/**
 * 放大图片（每次放大10%）
 */
const zoomIn = () => {
  cropperRef.value?.changeScale(0.1)
}

/**
 * 缩小图片（每次缩小10%）
 */
const zoomOut = () => {
  cropperRef.value?.changeScale(-0.1)
}

/**
 * 重置裁剪状态
 * 完全重置：包括图片旋转、缩放、裁剪框和比例选择
 */
const resetCrop = () => {
  // 保存当前图片URL
  const currentImageUrl = localImageUrl.value

  // 第一步：临时清空图片（触发组件重新渲染）
  localImageUrl.value = ''

  // 第二步：延迟后重新加载图片，实现完全重置
  setTimeout(() => {
    localImageUrl.value = currentImageUrl

    // 第三步：等待图片加载完成后，重新生成裁剪框
    setTimeout(() => {
      cropperRef.value?.goAutoCrop()
    }, 200)
  }, 100)

  // 第四步：重置裁剪比例为自由模式
  aspectRatio.value = 'free'

  // 第五步：提示用户重置成功
  message.success('已重置图片和裁剪状态')
}

/**
 * 确认裁剪并上传图片
 * 获取裁剪后的 Blob 数据，转换为 File 对象后上传
 */
const handleConfirm = () => {
  cropperRef.value.getCropBlob((blob: Blob) => {
    // 生成文件名（使用原图片名称或默认名称）
    const fileName = (props.picture?.name || 'image') + '.png'
    // 将 Blob 转换为 File 对象
    const file = new File([blob], fileName, { type: blob.type })
    // 执行上传
    handleUpload({ file })
  })
}

/**
 * 上传裁剪后的图片到服务器
 * @param file - 裁剪后的文件对象
 */
const handleUpload = async ({ file }: any) => {
  loading.value = true;
  try {
    // 构建上传参数：如果有图片ID则更新，否则创建新图片
    const params: API.PictureUploadRequest = props.picture && props.picture.id ? {
      id: props.picture.id
    } : {};

    // 设置空间ID
    params.spaceId = props.spaceId;

    // 使用 FormData 包装文件（后端要求 multipart/form-data 格式）
    const formData = new FormData();
    formData.append('file', file);

    // 调用上传接口，自定义 headers 和 data
    const res = await uploadPicture(params, {}, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
      data: formData,
    });

    // 处理上传结果
    if (res.data.code === 0 && res.data.data) {
      message.success('上传成功！');
      // 调用成功回调，传递新的图片数据
      props.onSuccess?.(res.data.data);
      // 关闭弹窗
      closeModal();
    } else {
      message.error('上传失败，' + res.data.message);
    }
  } catch (error) {
    message.error('上传出现异常！');
  } finally {
    loading.value = false;
  }
}

defineExpose({
  openModal,
})
</script>

<style scoped>
.image-cropper {
  text-align: center;
}

.image-cropper .vue-cropper {
  height: 500px !important;
}

.aspect-ratio-selector {
  text-align: left;
  margin-bottom: 16px;
}

.label-text {
  font-size: 14px;
  color: rgba(0, 0, 0, 0.85);
  font-weight: 500;
}

.image-cropper-actions {
  text-align: center;
}

:deep(.ant-alert-description) {
  padding: 4px 0;
}
</style>
<!--
ImageCropper 组件修改与完善清单
1. 基础配置与依赖优化
[ 引入 CSS 样式：在 <script setup> 中添加了 import 'vue-cropper/dist/index.css'，确保裁剪组件样式正常渲染。
[ 优化 Props 定义：为 Props 接口添加了详细的字段注释（如 imageUrl, picture, spaceId 等）。
[ 增加本地状态管理：新增 localImageUrl 响应式变量，用于解决 props 无法直接修改导致的重置难题。
2. 裁剪功能增强
[ 修复比例切换逻辑：
为 a-radio-group 添加 @change="handleAspectRatioChange" 监听。
实现切换比例后自动调用 goAutoCrop() 重新生成适配的裁剪框。
[ 优化缩放体验：
将缩放步长从 1 调整为 0.1，实现更精细的放大/缩小控制。
启用 :canScale="true" 和 :high="true"，支持鼠标滚轮缩放及高清屏输出。
[ 完善旋转功能：
明确标注旋转为 90° 倍数（受限于 vue-cropper 库特性）。
优化按钮文案为“左旋90°”和“右旋90°”。
3. 核心功能：完全重置 (Reset)
[ 实现图片状态重置：通过“清空 localImageUrl -> 延迟赋值 -> 重新加载”的流程，强制组件重渲染，从而清除图片的旋转和缩放状态。
[ 实现裁剪框重置：在图片重载完成后，自动调用 goAutoCrop() 恢复默认居中裁剪框。
[ 同步重置比例：点击重置时，自动将比例选择器切回“自由比例”。
[ 用户反馈：重置成功后弹出 message.success 提示。
4. UI/UX 交互优化
[ 弹窗尺寸调整：将 a-modal 宽度固定为 800px，提供更宽敞的操作视野。
[ 裁剪区域高度：将 .vue-cropper 高度从 400px 提升至 500px。
[ 按钮布局重构：
使用 <a-space wrap> 实现响应式换行布局。
添加垂直分割线 <a-divider> 区分“旋转”、“缩放”、“其他”功能区。
为按钮添加 Emoji 图标（↺, ↻, 🔍, 🔄, ✓），提升视觉辨识度。
[ 操作提示面板：
底部新增 <a-alert> 组件，详细列出鼠标滚轮、拖动、比例选择等操作指南。
5. 代码质量与规范
[ 全量代码注释：为所有函数（如 openModal, resetCrop, handleUpload 等）添加了 JSDoc 风格的说明。
[ 逻辑解耦：将上传逻辑 handleUpload 与确认逻辑 handleConfirm 清晰分离。
[ 错误处理：在上传过程中增加了 try-catch 捕获异常，并统一了成功/失败的 message 提示。
6. 遗留问题说明
[ ] 任意角度旋转：目前仍仅支持 90° 倍数旋转。若需真正的任意角度（如 15°、45°），建议后续迁移至 cropperjs 或 cropper-next-vue 库。
-->

<!--
<template>
  <a-modal class="image-cropper"
           v-model:visible="visible"
           title="编辑图片"
           :footer="false"
           @cancel="closeModal"
  >
    &lt;!&ndash; 比例选择 &ndash;&gt;
    <div class="aspect-ratio-selector">
      <a-radio-group v-model:value="aspectRatio" button-style="solid">
        <a-radio-button value="free">自由比例</a-radio-button>
        <a-radio-button value="1:1">1:1</a-radio-button>
        <a-radio-button value="4:3">4:3</a-radio-button>
        <a-radio-button value="16:9">16:9</a-radio-button>
        <a-radio-button value="3:4">3:4</a-radio-button>
        <a-radio-button value="9:16">9:16</a-radio-button>
      </a-radio-group>
    </div>

    <vue-cropper
      ref="cropperRef"
      :img="imageUrl"
      :autoCrop="true"
      :fixedBox="false"
      :centerBox="true"
      :canMoveBox="true"
      :info="true"
      outputType="png"
      :fixed="aspectRatio !== 'free'"
      :fixedNumber="currentAspectRatio"
    />

    <div style="margin-bottom: 16px" />
    &lt;!&ndash; 图片操作 &ndash;&gt;
    <div class="image-cropper-actions">
      <a-space>
        <a-button @click="rotateLeft">向左旋转</a-button>
        <a-button @click="rotateRight">向右旋转</a-button>
        <a-button @click="changeScale(1)">放大</a-button>
        <a-button @click="changeScale(-1)">缩小</a-button>
        <a-button type="primary" :loading="loading" @click="handleConfirm">确认</a-button>
      </a-space>
    </div>
  </a-modal>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { uploadPicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'

interface Props {
  imageUrl?: string
  picture?: API.PictureVO
  spaceId?: number
  onSuccess?: (newPicture: API.PictureVO) => void
}

const props = defineProps<Props>()

// 编辑器组件的引用
const cropperRef = ref()

const loading = ref<boolean>(false)

// 确认裁剪
const handleConfirm = () => {
  cropperRef.value.getCropBlob((blob: Blob) => {
    const fileName = (props.picture?.name || 'image') + '.png'
    const file = new File([blob], fileName, { type: blob.type })
    // 上传图片
    handleUpload({ file })
  })
}

/**
 * 上传
 * @param file
 */
// todo 这里先采用前端修改上传图片接口的参数逻辑，后续再改成后端修改上传图片接口的参数逻辑（如下handleUpload2）
const handleUpload = async ({ file }: any) => {
  loading.value = true;
  try {
    const params: API.PictureUploadRequest = props.picture && props.picture.id ? {
      id: props.picture.id
    } : {};

    params.spaceId = props.spaceId;
    // 必须使用 FormData 来包装文件进行上传（假设后端接收的参数名为 'file'）
    const formData = new FormData();
    formData.append('file', file);

    // 调用接口，利用第三个参数 options 覆盖原本死板的 headers 和 data
    const res = await uploadPicture(params, {}, {
      headers: {
        'Content-Type': 'multipart/form-data',
      },
      data: formData,
    });

    if (res.data.code === 0 && res.data.data) {
      message.success('上传成功！');
      props.onSuccess?.(res.data.data);
      closeModal();
    } else {
      message.error('上传失败，' + res.data.message);
    }
  } catch (error) {
    message.error('上传出现异常！');
  } finally {
    loading.value = false;
  }
}
// 向左旋转
const rotateLeft = () => {
  cropperRef.value.rotateLeft()
}

// 向右旋转
const rotateRight = () => {
  cropperRef.value.rotateRight()
}

// 缩放
const changeScale = (num: number) => {
  cropperRef.value.changeScale(num)
}

// 是否可见
const visible = ref(false)

// 打开弹窗
const openModal = () => {
  visible.value = true
}

// 关闭弹窗
const closeModal = () => {
  visible.value = false
}

const aspectRatio = ref('free')

// 计算当前宽高比
const currentAspectRatio = computed(() => {
  if (aspectRatio.value === 'free') return [0, 0]
  const [width, height] = aspectRatio.value.split(':').map(Number)
  return [width, height]
})

// 暴露函数给父组件
defineExpose({
  openModal,
})
</script>

<style scoped>
.image-cropper {
  text-align: center;
}

.image-cropper .vue-cropper {
  height: 400px !important;
}
</style>
-->
