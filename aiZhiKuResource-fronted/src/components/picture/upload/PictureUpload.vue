<template>
  <div class="picture-upload">
    <a-upload
      list-type="picture-card"
      :show-upload-list="false"
      :custom-request="handleUpload"
      :before-upload="beforeUpload"
    >
      <img v-if="picture?.url" :src="picture?.url" alt="avatar" />
      <div v-else>
        <loading-outlined v-if="loading"></loading-outlined>
        <plus-outlined v-else></plus-outlined>
        <div class="ant-upload-text">点击或拖拽上传图片</div>
      </div>
    </a-upload>
  </div>
</template>
<script lang="ts" setup>
import { ref } from 'vue';
import { PlusOutlined, LoadingOutlined } from '@ant-design/icons-vue';
import { message, type UploadProps } from 'ant-design-vue'
import { uploadPicture } from '@/api/pictureController'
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
  const isLt2M = file.size / 1024 / 1024 < 2
  if (!isLt2M) {
    message.error('图片必须小于 2MB！');
    return false;
  }
  return isJpgOrPng && isLt2M;
}

// 上传图片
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
    } else {
      message.error('上传失败，' + res.data.message);
    }
  } catch (error) {
    message.error('上传出现异常！');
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
  height: 100% !important;
  min-height: 152px;
  min-width: 152px;
}

.picture-upload img {
  max-width: 100%;
  max-height: 480px;
}

.ant-upload-select-picture-card i {
  font-size: 32px;
  color: #999;
}

.ant-upload-select-picture-card .ant-upload-text {
  margin-top: 8px;
  color: #666;
}
</style>
