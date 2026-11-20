<template>
  <div id="addPictureBatchPage">
    <!--放在同一行-->
    <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px">
      <h2 style="margin: 0">批量创建图片</h2>
      <a-button type="primary" @click="goBack"> 返回上一页 </a-button>
    </div>

    <a-form layout="vertical" :model="formData" @finish="handleSubmit">
      <a-form-item label="关键词" name="searchText">
        <a-input v-model:value="formData.searchText" placeholder="请输入关键词" />
      </a-form-item>
      <a-form-item label="抓取数量" name="count">
        <a-input-number
          v-model:value="formData.count"
          placeholder="请输入数量"
          style="min-width: 180px"
          :min="1"
          :max="30"
          allow-clear
        />
      </a-form-item>
      <a-form-item label="名称前缀" name="namePrefix">
        <a-input v-model:value="formData.namePrefix" placeholder="请输入名称前缀，会自动补充序号" />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit" style="width: 100%" :loading="loading">
          执行任务
        </a-button>
      </a-form-item>
    </a-form>
  </div>
</template>
<script setup lang="ts">
import { reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import router from '@/router'
import {
  uploadPictureByBatch
} from '@/api/pictureController'
import { useRoute } from 'vue-router'
import {
  UPLOAD_REQUEST_ID_HEADER,
  clearUploadRequestId,
  showUploadError,
  uploadRequestIdFor,
} from '@/utils/uploadAdmission'

const formData = reactive<API.PictureUploadByBatchRequest>({
  count: 10,
})
const loading = ref(false)

const handleSubmit = async (values: any) => {
  loading.value = true;
  const requestKey = 'picture-batch';
  try {
    const res = await uploadPictureByBatch(
      {
        ...formData,
      },
      {
        headers: {
          'Content-Type': 'application/json',
          [UPLOAD_REQUEST_ID_HEADER]: uploadRequestIdFor(requestKey),
        },
      },
    )
    if (res.data.code === 0 && res.data.data) {
      clearUploadRequestId(requestKey)
      message.success(`创建成功，共 ${res.data.data} 条`)
      router.push({
        path: '/',
      })
    } else {
      message.error('创建失败，' + res.data.message)
    }
  } catch (error) {
    showUploadError(error, '批量创建失败')
  } finally {
    loading.value = false;
  }
}

// 返回上一页
const goBack = () => {
  router.back()
}
</script>

<style scoped>
#addPictureBatchPage {
  max-width: 720px;
  margin: 0 auto;
  /* 添加以下属性迫使在页面内部出现滚动条 */
  height: calc(100vh - 120px);
  overflow-y: auto;
  padding: 16px;
  /* 隐藏滚动条但保留滚动功能 */
  scrollbar-width: none; /* Firefox */
  -ms-overflow-style: none; /* IE and Edge */
}

/* Chrome, Safari, Opera 隐藏滚动条 */
#addPictureBatchPage::-webkit-scrollbar {
  display: none;
}
</style>
