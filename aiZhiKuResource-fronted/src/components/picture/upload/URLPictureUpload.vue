<template>
  <div class="url-picture-upload">
    <a-input-group compact style="margin-bottom: 16px">
      <a-input v-model:value="fileUrl" style="width: calc(100% - 120px)" placeholder="请输入图片 URL" />
      <a-button type="primary" :loading="loading" @click="handleUpload" style="width: 120px">提交</a-button>
    </a-input-group>
    <img v-if="picture?.accessUrl || picture?.url" :src="picture?.accessUrl || picture?.url" alt="avatar" />
  </div>
</template>
<script lang="ts" setup>
import { ref } from 'vue';
import { message } from 'ant-design-vue'
import { uploadPictureByUrl } from '@/api/pictureController'
import {
  UPLOAD_REQUEST_ID_HEADER,
  clearUploadRequestId,
  showUploadError,
  uploadRequestIdFor,
} from '@/utils/uploadAdmission'

// 让父组件控制上传信息
interface Props {
  picture?: API.PictureVO; // 用于接收图片对象（可选）
  spaceId?: number;
  onSuccess: (newPicture: API.PictureVO) => void; // 用于接收一个成功后的回调函数
}
// props.onSuccess(data) 把上传成功后的新图片数据传回给父组件。
// 实际声明并获取 properties
const props = defineProps<Props>();

const loading = ref<boolean>(false)
const fileUrl = ref<string>()

// 上传图片
const handleUpload = async () => {
  loading.value = true;
  const requestKey = `url:${fileUrl.value || ''}`;
  try {
    const params: API.PictureUploadRequest = { fileUrl: fileUrl.value }
    if (props.picture && props.picture.id) {
      params.id = props.picture.id
    }
    params.spaceId = props.spaceId;
    // 调用接口，利用第三个参数 options 覆盖原本死板的 headers 和 data
    const res = await uploadPictureByUrl(params, {
      headers: {
        'Content-Type': 'application/json',
        [UPLOAD_REQUEST_ID_HEADER]: uploadRequestIdFor(requestKey),
      },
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
</script>
<style scoped>

</style>
