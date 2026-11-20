<template>
  <div class="picture-upload">
    <a-upload
      list-type="picture-card"
      :show-upload-list="false"
      :custom-request="handleUpload"
      :before-upload="beforeUpload"
    >
      <div v-if="picture?.accessUrl || picture?.url" class="upload-preview">
        <img :src="picture?.accessUrl || picture?.url" alt="avatar" />
        <div class="preview-mask">
          <span>点击替换图片</span>
        </div>
      </div>
      <div v-else class="upload-empty">
        <div class="upload-icon">
          <loading-outlined v-if="loading"></loading-outlined>
          <plus-outlined v-else></plus-outlined>
        </div>
        <div class="ant-upload-text">点击或拖拽上传图片</div>
        <p>支持 JPG / PNG，大小不超过 2MB</p>
      </div>
    </a-upload>
  </div>
</template>
<script lang="ts" setup>
import { ref } from 'vue';
import { PlusOutlined, LoadingOutlined } from '@ant-design/icons-vue';
import { message, type UploadProps } from 'ant-design-vue'
import { uploadPicture } from '@/api/pictureController'
import {
  UPLOAD_REQUEST_ID_HEADER,
  clearUploadRequestId,
  fileRequestKey,
  showUploadError,
  uploadRequestIdFor,
} from '@/utils/uploadAdmission'
// import { uploadPicture, uploadPicture2 } from '@/api/pictureController'

// 让父组件控制上传信息
interface Props {
  picture?: API.PictureVO; // 用于接收图片对象（可选）
  spaceId?: number;
  onSuccess: (newPicture: API.PictureVO) => void; // 用于接收一个成功后的回调函数
}
// props.onSuccess(data) 把上传成功后的新图片数据传回给父组件。
// 实际声明并获取 properties
const props = defineProps<Props>();

const loading = ref<boolean>(false);

const beforeUpload = (file: UploadProps['fileList'][number]) => {
  const isJpgOrPng = file.type === 'image/jpeg' || file.type === 'image/png'
  if (!isJpgOrPng) {
    message.error('只能上传 JPG/PNG 格式的图片！');
  }
  const isLt5M = file.size / 1024 / 1024 < 5
  if (!isLt5M) {
    message.error('图片必须小于 5MB！');
    return false;
  }
  return isJpgOrPng && isLt5M;
}

// 上传图片
// todo 这里先采用前端修改上传图片接口的参数逻辑，后续再改成后端修改上传图片接口的参数逻辑（如下handleUpload2）
const handleUpload = async ({ file }: any) => {
  loading.value = true;
  const requestKey = fileRequestKey(file);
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
        [UPLOAD_REQUEST_ID_HEADER]: uploadRequestIdFor(requestKey),
      },
      data: formData,
    });

    if (res.data.code === 0 && res.data.data) {
      clearUploadRequestId(requestKey);
      message.success('上传成功！');
      props.onSuccess?.(res.data.data);
    } else {
      message.error('上传失败，' + res.data.message);
    }
  } catch (error) {
    showUploadError(error, '图片上传失败');
  } finally {
    loading.value = false;
  }
}
/*const handleUpload2 = async () => {
  loading.value = true;
  try {
    const params = props.picture ? {id: props.picture.id} : {}
    const res = await uploadPicture2(params, {})
    if (res.data.code === 0 && res.data.data) {
      message.success('上传成功！');
      props.onSuccess?.(res.data.data);
    } else {
      message.error('上传失败，' + res.data.message);
    }
  } catch (error) {
    message.error('上传失败！');
  } finally {
    loading.value = false;
  }
}*/
</script>
<style scoped>
.picture-upload :deep(.ant-upload) {
  width: 100% !important;
  height: auto !important;
  min-height: 380px;
  border: 1px dashed rgba(95, 127, 109, 0.28) !important;
  border-radius: 28px !important;
  background:
    radial-gradient(circle at 18% 12%, rgba(255, 255, 255, 0.9), transparent 30%),
    rgba(255, 255, 255, 0.42) !important;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease,
    background 320ms ease;
}

.picture-upload :deep(.ant-upload:hover) {
  transform: translateY(-4px);
  border-color: rgba(95, 127, 109, 0.46) !important;
  box-shadow: 0 24px 58px rgba(40, 60, 50, 0.14);
  background: rgba(255, 255, 255, 0.66) !important;
}

.picture-upload img {
  width: 100%;
  height: 100%;
  max-height: 520px;
  object-fit: contain;
}

.upload-empty {
  min-height: 360px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  gap: 12px;
  color: var(--az-text-secondary);
}

.upload-icon {
  width: 72px;
  height: 72px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 26px;
  color: var(--az-accent-strong);
  font-size: 30px;
  background: rgba(127, 155, 138, 0.14);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.76);
}

.ant-upload-select-picture-card .ant-upload-text {
  color: var(--az-text-primary);
  font-size: 18px;
  font-weight: 800;
}

.upload-empty p {
  margin: 0;
  color: var(--az-text-tertiary);
}

.upload-preview {
  position: relative;
  width: 100%;
  min-height: 380px;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  border-radius: 26px;
}

.preview-mask {
  position: absolute;
  inset: auto 18px 18px;
  padding: 12px 14px;
  border-radius: 18px;
  color: #fff;
  background: rgba(18, 28, 22, 0.42);
  backdrop-filter: blur(16px);
  opacity: 0;
  transform: translateY(8px);
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.upload-preview:hover .preview-mask {
  opacity: 1;
  transform: translateY(0);
}
</style>
