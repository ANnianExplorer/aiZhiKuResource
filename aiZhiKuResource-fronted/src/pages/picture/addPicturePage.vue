<template>
  <div id="addPicturePage">
    <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px">
      <h1 style="margin-bottom: 18px">
        {{ route.query.id ? '编辑图片' : '添加图片' }}
      </h1>
      <a-button type="primary" @click="goBack"> 返回上一页</a-button>
    </div>
    <!--    <PictureUpload :picture="picture" :onSuccess="onSuccess"/>-->
    <!-- 选择上传方式 -->
    <a-typography-paragraph v-if="spaceId" type="secondary">
      上传至空间 <a :href="`/space/${spaceId}`">{{ spaceName }}</a>
    </a-typography-paragraph>
    <a-tabs v-model:activeKey="uploadType">
      <a-tab-pane key="file" tab="文件上传">
        <PictureUpload :picture="picture" :spaceId="spaceId" :onSuccess="onSuccess" />
      </a-tab-pane>
      <a-tab-pane key="url" tab="URL 上传" force-render>
        <UrlPictureUpload :picture="picture" :spaceId="spaceId" :onSuccess="onSuccess" />
      </a-tab-pane>
    </a-tabs>

    <!-- 剪裁图片 -->
    <div v-if="picture" class="edit-bar">
      <a-space size="middle">
        <a-button :icon="h(EditOutlined)" @click="doEditPicture">编辑图片</a-button>
        <a-button type="primary" ghost :icon="h(FullscreenOutlined)" @click="doImagePainting">
          AI 扩图
        </a-button>
      </a-space>
      <ImageCropperNew
        ref="imageCropperRef"
        :imageUrl="picture?.url"
        :picture="picture"
        :spaceId="spaceId"
        :space="space"
        :onSuccess="onCropSuccess"
      />
      <ImageOutPainting
        ref="imageOutPaintingRef"
        :picture="picture"
        :spaceId="spaceId"
        :onSuccess="onImageOutPaintingSuccess"
      />
    </div>
    <a-form
      layout="vertical"
      :model="pictureForm"
      @finish="handleSubmit"
      v-if="picture"
    ><!--只有picture存在，也就是上传成功之后，才会显示表单-->
      <a-form-item label="名称" name="name">
        <a-input v-model:value="pictureForm.name" placeholder="请输入名称" />
      </a-form-item>
      <a-form-item label="简介" name="introduction">
        <a-textarea
          v-model:value="pictureForm.introduction"
          placeholder="请输入简介"
          :rows="2"
          autoSize
          allowClear
        />
      </a-form-item>
      <a-form-item label="分类" name="category">
        <a-auto-complete
          v-model:value="pictureForm.category"
          placeholder="请输入分类"
          allowClear
          :options="categoryOptions"
        />
      </a-form-item>
      <a-form-item label="标签" name="tags">
        <a-select
          v-model:value="pictureForm.tags"
          mode="tags"
          placeholder="请输入标签"
          allowClear
          :options="tagOptions"
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit" style="width: 100%">
          {{ route.query.id ? '编辑' : '创建' }}
        </a-button>
      </a-form-item>
    </a-form>
  </div>
</template>
<script setup lang="ts">
import PictureUpload from '@/components/picture/upload/PictureUpload.vue'
import ImageCropper from '@/components/picture/cropper/ImageCropper.vue'
import ImageOutPainting from '@/components/picture/outpainting/ImageOutPaintingModal.vue'
import ImageCropperNew from '@/components/picture/cropper/ImageCropperNew.vue'
import UrlPictureUpload from '@/components/picture/upload/URLPictureUpload.vue'
import { computed, h, onMounted, reactive, ref, watchEffect } from 'vue'
import { message } from 'ant-design-vue'
import router from '@/router'
import { editPicture, getPictureVoById, listPictureTagCategory } from '@/api/pictureController'
import { useRoute } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'
import { getSpaceVoById } from '@/api/spaceController'
import { EditOutlined, FullscreenOutlined } from '@ant-design/icons-vue'

const loginUserStore = useLoginUserStore()

// console.log('loginUserStore.loginUser', loginUserStore.loginUser)
// console.log('loginUserStore.loginUser.userRole', loginUserStore.loginUser.userRole)

/**
 * 父传子 (数据向下)：父组件将 picture.value 通过 :picture="picture" 传给子组件，子组件用来回显图片。
 * 子传父 (事件向上/状态提升)：父组件把函数 onSuccess 当作 prop 传给子组件，
 * 子组件在上传完成时执行 props.onSuccess(res.data.data)，从而触发父组件响应式数据更新。
 */
const picture = ref<API.PictureVO>()
const pictureForm = reactive<API.PictureEditRequest>({})

const route = useRoute()
// 获取空间ID
const spaceId = computed(() => {
  return route.query?.spaceId
})
const spaceName = ref<string>('')

const getSpaceName = async () => {
  // 获取空间名称
  if (spaceId.value) {
    const res = await getSpaceVoById({
      id: spaceId.value
    })
    if (res.data.code === 0 && res.data.data) {
      spaceName.value = res.data.data.spaceName
    }
  }
}

// 上传方式，默认为文件上传
const uploadType = ref<'file' | 'url'>('file')

const onSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
  pictureForm.name = newPicture.name
}

const handleSubmit = async (values: any) => {
  /*  console.log('表单提交，值为：', values)
    console.log("picture",picture)
    console.log("picture.value",picture.value)
    console.log("picture.value.id",picture.value.id)*/
  console.log('表单提交，值为：', values)
  // 这个values是通过vue的form组件获取的，原理是form组件的submit方法会触发一个事件，
  // 这个事件会把表单内所有带有name属性的组件的值收集起来，组成一个对象传给handleSubmit函数。所以values就是这个对象。
  const pictureId = picture.value.id
  if (!pictureId) {
    message.error('图片ID不存在')
    return
  }
  // 发送请求
  const res = await editPicture({
    id: pictureId,
    spaceId: spaceId.value,
    ...values
  })
  if (res.data.code === 0 && res.data.data) {
    message.success('操作成功！')
    // 跳转到首页 todo 后续在完善用户上传
    if (spaceId.value || loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN) {
      // 是空间页
      router.push({
        path: `/picture/${pictureId}`
      })
    } else {
      console.log('不是管理员')
      // 去首页
      router.push('/')
    }
  } else {
    message.error('操作失败，' + res.data.message)
  }
}

// 展示标签和分类列表
const tagOptions = ref<string[]>([])
const categoryOptions = ref<string[]>([])

// 通过接口得到
const getTagAndCategoryList = async () => {
  const res = await listPictureTagCategory()
  if (res.data.code === 0 && res.data.data) {
    tagOptions.value = (res.data.data.tagList ?? []).map((data: string) => {
      return {
        value: data,
        label: data
      }
    })
    categoryOptions.value = (res.data.data.categoryList ?? []).map((data: string) => {
      return {
        value: data,
        label: data
      }
    })
  }
}
// 获取老数据
const getOldPicture = async () => {
  // 获取数据
  const id = route.query?.id
  if (id) {
    const res = await getPictureVoById({
      id: id
    })
    if (res.data.code === 0 && res.data.data) {
      const data = res.data.data
      picture.value = data
      pictureForm.name = data.name
      pictureForm.introduction = data.introduction
      pictureForm.category = data.category
      pictureForm.tags = data.tags
    }
  }
}
// ====================================================================================================================
// 图片编辑弹窗引用
const imageCropperRef = ref()

// 编辑图片
const doEditPicture = () => {
  if (imageCropperRef.value) {
    imageCropperRef.value.openModal()
  }
}

// 编辑成功事件
const onCropSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
}
// ====================================================================================================================
// AI 扩图弹窗引用
const imageOutPaintingRef = ref()

// AI 扩图
const doImagePainting = () => {
  if (imageOutPaintingRef.value) {
    imageOutPaintingRef.value.openModal()
  }
}

// 编辑成功事件
const onImageOutPaintingSuccess = (newPicture: API.PictureVO) => {
  picture.value = newPicture
}
// ====================================================================================================================

// ====================================================================================================================
// 用于团队空间协同编辑图片，获取到空间信息
const space = ref<API.SpaceVO>()

// 获取空间信息
const fetchSpace = async () => {
  // 获取数据
  if (spaceId.value) {
    const res = await getSpaceVoById({
      id: spaceId.value,
    })
    if (res.data.code === 0 && res.data.data) {
      space.value = res.data.data
    }
  }
}

watchEffect(() => {
  fetchSpace()
})
// 返回上一页
const goBack = () => {
  router.back()
}

onMounted(() => {
  getOldPicture()
  getSpaceName()
  getTagAndCategoryList()
})
</script>

<style scoped>
#addPicturePage {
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
#addPicturePage::-webkit-scrollbar {
  display: none;
}

#addPicturePage .edit-bar {
  text-align: center;
  margin: 16px 0;
}
</style>
