<template>
  <div id="addPicturePage" class="az-page">
    <section class="upload-hero az-glass">
      <div>
        <span class="az-pill">{{ route.query.id ? '编辑资源' : '创作上传' }}</span>
        <h2>{{ route.query.id ? '完善这张图片的资源信息' : '上传一个新的图片' }}</h2>
      </div>
      <a-button shape="round" @click="goBack">返回上一页</a-button>
    </section>

    <section class="type-strip az-glass">
      <button class="type-chip active">图片</button>
      <button class="type-chip" @click="router.push(spaceId ? `/add_document?spaceId=${spaceId}` : '/add_document')">文档</button>
      <button class="type-chip" @click="router.push(spaceId ? `/add_video?spaceId=${spaceId}` : '/add_video')">视频</button>
      <button class="type-chip disabled" @click="showComingSoon('模板资源')">模板</button>
      <button class="type-chip disabled" @click="showComingSoon('AI 资源')">AI 资源</button>
    </section>

    <UploadTargetFloat
      resource-label="图片"
      :space-id="effectiveSpaceId"
      :space-type="space?.spaceType"
      :is-edit="!!route.query.id"
    />

    <section class="upload-workspace">
      <div class="upload-card az-glass">
        <div class="panel-title">
          <span>Step 01</span>
          <strong>选择上传方式</strong>
        </div>
        <a-tabs v-model:activeKey="uploadType">
          <a-tab-pane key="file" tab="文件上传">
            <PictureUpload :picture="picture" :spaceId="spaceId" :onSuccess="onSuccess" />
          </a-tab-pane>
          <a-tab-pane key="url" tab="URL 上传" force-render>
            <UrlPictureUpload :picture="picture" :spaceId="spaceId" :onSuccess="onSuccess" />
          </a-tab-pane>
        </a-tabs>
      </div>

      <div class="form-card az-glass">
        <div class="panel-title">
          <span>Step 02</span>
          <strong>整理资源信息</strong>
        </div>
        <div v-if="!picture" class="empty-form-tip">
          <h3>上传成功后继续编辑</h3>
          <p>图片上传后会在这里填写名称、简介、分类和标签。</p>
        </div>
        <template v-else>
          <div class="edit-bar">
            <a-space size="middle" wrap>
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
          <a-form layout="vertical" :model="pictureForm" @finish="handleSubmit">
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
            <a-form-item label="分类" name="categoryId">
              <a-tree-select
                v-model:value="pictureForm.categoryId"
                :tree-data="categoryTreeForSelect"
                placeholder="请选择分类"
                allow-clear
                tree-default-expand-all
                style="width: 100%"
              />
            </a-form-item>
            <a-form-item label="标签" name="tags">
              <TagSelector v-model="selectedTagNames" :max="MAX_TAGS_PER_RESOURCE" targetType="picture" />
            </a-form-item>
            <a-form-item>
              <a-button type="primary" html-type="submit" block>
                {{ route.query.id ? '保存修改' : '创建资源' }}
              </a-button>
            </a-form-item>
          </a-form>
        </template>
      </div>
    </section>
  </div>
</template>
<script setup lang="ts">
import PictureUpload from '@/components/picture/upload/PictureUpload.vue'
import ImageCropper from '@/components/picture/cropper/ImageCropper.vue'
import ImageOutPainting from '@/components/picture/outpainting/ImageOutPaintingModal.vue'
import ImageCropperNew from '@/components/picture/cropper/ImageCropperNew.vue'
import UrlPictureUpload from '@/components/picture/upload/URLPictureUpload.vue'
import TagSelector from '@/components/tag/TagSelector.vue'
import UploadTargetFloat from '@/components/upload/UploadTargetFloat.vue'
import { MAX_TAGS_PER_RESOURCE } from '@/constants/tag'
import { computed, h, onMounted, reactive, ref, watchEffect } from 'vue'
import { message } from 'ant-design-vue'
import router from '@/router'
import { editPicture, getPictureVoById } from '@/api/pictureController'
import { listCategoryForUser } from '@/api/categoryController'
import { getResourceTags } from '@/api/tagController'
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
  return route.query?.spaceId as string | undefined
})
const spaceName = ref<string>('')

const effectiveSpaceId = computed(() => {
  if (spaceId.value) return String(spaceId.value)
  if (picture.value?.spaceId != null) return String(picture.value.spaceId)
  return undefined
})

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
  console.log('表单提交，值为：', values)
  const pictureId = picture.value.id
  if (!pictureId) {
    message.error('图片ID不存在')
    return
  }
  // 同步标签名到表单（后端 editPicture 内部已处理 setResourceTags）
  values.tags = selectedTagNames.value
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

// 展示分类列表 & 标签选中
const categoryTree = ref<API.CategoryUserVO[]>([])
const selectedTagNames = ref<string[]>([])

/** 将 CategoryUserVO 树转换为 a-tree-select 所需格式（value = 分类 ID） */
const buildTreeSelectData = (nodes: API.CategoryUserVO[]): any[] =>
  nodes.map((node) => {
    const iconPart = node.icon ? `${node.icon} ` : ''
    const countPart = node.resourceCount != null && node.resourceCount > 0 ? ` (${node.resourceCount})` : ''
    return {
      title: `${iconPart}${node.name}${countPart}`,
      value: node.id,
      key: node.id,
      children: node.children?.length ? buildTreeSelectData(node.children) : undefined,
    }
  })

const categoryTreeForSelect = computed(() => buildTreeSelectData(categoryTree.value))

// 通过接口得到
const getTagAndCategoryList = async () => {
  const catRes = await listCategoryForUser()
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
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
      pictureForm.categoryId = data.categoryId
      pictureForm.tags = data.tags
      // 加载新标签体系（resource_tag），用于 TagSelector 回显
      loadResourceTags(data.id)
    }
  }
}

/** 加载资源标签名，回显到 TagSelector */
const loadResourceTags = async (pictureId: number) => {
  try {
    const res = await getResourceTags({ targetType: 'picture', targetId: pictureId })
    if (res.data.code === 0 && res.data.data?.length) {
      selectedTagNames.value = res.data.data.map((t: any) => t.name).filter(Boolean)
    }
  } catch {
    // 降级：新标签体系不可用时不影响编辑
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

const showComingSoon = (name: string) => {
  message.info(`${name}待开发`)
}

onMounted(() => {
  getOldPicture()
  getSpaceName()
  getTagAndCategoryList()
})
</script>

<style scoped>
#addPicturePage {
  padding-bottom: 44px;
}

.upload-hero,
.type-strip,
.upload-card,
.form-card {
  border-radius: 32px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

.upload-hero:hover,
.type-strip:hover,
.upload-card:hover,
.form-card:hover {
  transform: translateY(-4px);
  border-color: rgba(255, 255, 255, 0.9);
  box-shadow: var(--az-shadow-float);
}

.upload-hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 24px;
  padding: 34px;
}

.upload-hero h1 {
  margin: 18px 0 12px;
  color: var(--az-text-primary);
  font-size: clamp(32px, 4vw, 52px);
  line-height: 1.08;
  letter-spacing: -0.05em;
}

.upload-hero p {
  max-width: 720px;
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.type-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 18px 0;
  padding: 14px 18px;
}

.type-chip {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.48);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.type-chip.active,
.type-chip:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-2px);
}

.type-chip.disabled {
  opacity: 0.55;
}

.space-target {
  margin-left: auto;
  color: var(--az-text-secondary);
}

.space-target a {
  color: var(--az-accent-strong);
  font-weight: 700;
}

.upload-workspace {
  display: grid;
  grid-template-columns: minmax(360px, 1.1fr) minmax(320px, 0.9fr);
  gap: 20px;
}

.upload-card,
.form-card {
  padding: 22px;
}

.panel-title {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 18px;
}

.panel-title span {
  color: var(--az-text-tertiary);
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.panel-title strong {
  color: var(--az-text-primary);
  font-size: 20px;
}

#addPicturePage .edit-bar {
  margin-bottom: 18px;
}

.empty-form-tip {
  min-height: 320px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 28px;
  border: 1px dashed var(--az-border-subtle);
  border-radius: 24px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.34);
}

.empty-form-tip h3 {
  margin: 0 0 8px;
  color: var(--az-text-primary);
}

@media (max-width: 960px) {
  .upload-hero {
    flex-direction: column;
  }

  .upload-workspace {
    grid-template-columns: 1fr;
  }

  .space-target {
    margin-left: 0;
  }
}
</style>
