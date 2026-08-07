<template>
  <div id="addPicturePage" class="az-page">
    <section class="upload-hero az-glass">
      <div>
        <span class="az-pill">{{ route.query.id ? '编辑资源' : '创作上传' }}</span>
        <h2>{{ route.query.id ? '完善这张图片的资源信息' : '上传一个新的图片' }}</h2>
      </div>
      <a-button shape="round" @click="goBack">返回上一页</a-button>
    </section>

    <div class="section-divider">
      <svg viewBox="0 0 1440 60" preserveAspectRatio="none" class="wave-svg">
        <path d="M0,30 C240,50 480,10 720,25 C960,40 1200,15 1440,30 L1440,60 L0,60 Z" class="wave-1" />
        <path d="M0,35 C300,55 600,20 900,35 C1100,48 1300,25 1440,38 L1440,60 L0,60 Z" class="wave-2" />
      </svg>
    </div>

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
              :imageUrl="picture?.accessUrl || picture?.url"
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
              <TagSelector v-model="selectedTagNames" :max="MAX_TAGS_PER_RESOURCE" :targetType="RESOURCE_TYPE.PICTURE" />
            </a-form-item>
            <a-form-item v-if="showVisibilityField" label="可见性" name="visibility">
              <!-- ⚠️ 内容安全违规标记：禁止申请共享（后端 shareForbidden 判定，不泄露审核身份） -->
              <a-alert
                v-if="picture?.shareForbidden"
                type="warning"
                show-icon
                message="该资源因内容安全审核未通过，无法申请共享，请联系管理员处理"
                style="margin-bottom: 12px"
              />
              <!-- 醒目状态提示卡片 -->
              <div class="visibility-status-card" :class="'card-' + pictureForm.visibility">
                <div class="status-icon">
                  <GlobalOutlined v-if="pictureForm.visibility === 'shared'" />
                  <TeamOutlined v-else-if="pictureForm.visibility === 'team'" />
                  <LockOutlined v-else />
                </div>
                <div class="status-text">
                  <strong>{{ visibilityStatusLabel }}</strong>
                  <span>{{ visibilityStatusDesc }}</span>
                </div>
              </div>
              <a-radio-group v-model:value="pictureForm.visibility" :options="visibilityOptions" />
              <p v-if="visibilityHint" class="visibility-hint">{{ visibilityHint }}</p>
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

    <VisibilityConfirmModal
      :visible="visibilityConfirmVisible"
      :resource-title="pictureForm.name || ''"
      @confirm="onVisibilityConfirm"
      @cancel="onVisibilityCancel"
    />
  </div>
</template>
<script setup lang="ts">
import PictureUpload from '@/components/picture/upload/PictureUpload.vue'
import VisibilityConfirmModal from '@/components/workflow/VisibilityConfirmModal.vue'
import ImageOutPainting from '@/components/picture/outpainting/ImageOutPaintingModal.vue'
import ImageCropperNew from '@/components/picture/cropper/ImageCropperNew.vue'
import UrlPictureUpload from '@/components/picture/upload/URLPictureUpload.vue'
import TagSelector from '@/components/tag/TagSelector.vue'
import UploadTargetFloat from '@/components/upload/UploadTargetFloat.vue'
import { MAX_TAGS_PER_RESOURCE } from '@/constants/tag'
import { RESOURCE_TYPE } from '@/constants/resource'
import {
  getPictureVisibilityOptions,
  normalizePictureVisibility,
} from '@/constants/picture'
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import router from '@/router'
import { editPicture, getPictureVoById } from '@/api/pictureController'
import { listCategoryForUser } from '@/api/categoryController'
import { getResourceTags } from '@/api/tagController'
import { useRoute } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'
import { getSpaceVoById } from '@/api/spaceController'
import { EditOutlined, FullscreenOutlined, GlobalOutlined, TeamOutlined, LockOutlined } from '@ant-design/icons-vue'
import { SPACE_TYPE_ENUM } from '@/constants/space'

const loginUserStore = useLoginUserStore()

// console.log('loginUserStore.loginUser', loginUserStore.loginUser)
// console.log('loginUserStore.loginUser.userRole', loginUserStore.loginUser.userRole)

/**
 * 父传子 (数据向下)：父组件将 picture.value 通过 :picture="picture" 传给子组件，子组件用来回显图片。
 * 子传父 (事件向上/状态提升)：父组件把函数 onSuccess 当作 prop 传给子组件，
 * 子组件在上传完成时执行 props.onSuccess(res.data.data)，从而触发父组件响应式数据更新。
 */
const picture = ref<API.PictureVO>()
const pictureForm = reactive<API.PictureEditRequest>({
  visibility: 'private',
})

const inSpace = computed(() => !!spaceId.value || space.value?.spaceType != null)
const showVisibilityField = computed(() => inSpace.value)
const visibilityOptions = computed(() => getPictureVisibilityOptions(space.value?.spaceType))
const visibilityHint = computed(() => {
  if (!showVisibilityField.value) return ''
  if (space.value?.spaceType === SPACE_TYPE_ENUM.PRIVATE) {
    return '选择「公开分享」后需管理员审核，通过后方可在首页展示'
  }
  if (space.value?.spaceType === SPACE_TYPE_ENUM.TEAM) {
    return '「团队可见」仅成员可访问；「公开分享」需审核后对外展示'
  }
  return ''
})

const visibilityStatusLabel = computed(() => {
  const vis = pictureForm.visibility
  if (vis === 'shared') return '公开分享'
  if (vis === 'team') return '团队可见'
  return '仅自己可见'
})

const visibilityStatusDesc = computed(() => {
  const vis = pictureForm.visibility
  if (vis === 'shared') return '保存后提交审核，通过后资源将在公共广场展示'
  if (vis === 'team') return '仅空间内成员可以查看此资源'
  return '仅你本人可以查看此资源'
})

const visibilityConfirmVisible = ref(false)
const prevVisibility = ref<string>()
const isInitializing = ref(true)

// 切换到"公开分享"时弹出确认弹窗（仅用户手动切换时触发，初始化加载不触发）
watch(() => pictureForm.visibility, (newVal, oldVal) => {
  if (isInitializing.value) return
  if (newVal === 'shared' && oldVal !== 'shared') {
    // ⚠️ 2026-08-07：内容安全违规标记的资源禁止申请共享（后端 fillReviewInfo 同源拦截，403 兜底）
    if (picture.value?.shareForbidden) {
      pictureForm.visibility = oldVal
      message.warning('资源因内容安全审核未通过，无法申请共享，请联系管理员处理')
      return
    }
    prevVisibility.value = oldVal
    visibilityConfirmVisible.value = true
  }
})

const onVisibilityConfirm = () => {
  visibilityConfirmVisible.value = false
}

const onVisibilityCancel = () => {
  pictureForm.visibility = prevVisibility.value || 'private'
  visibilityConfirmVisible.value = false
}

const syncVisibility = (visibility?: string) => {
  pictureForm.visibility = normalizePictureVisibility(visibility, space.value?.spaceType, inSpace.value)
}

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
  syncVisibility(pictureForm.visibility)
  const res = await editPicture({
    id: pictureId,
    spaceId: spaceId.value,
    visibility: pictureForm.visibility,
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
      syncVisibility(data.visibility)
      // 加载新标签体系（resource_tag），用于 TagSelector 回显
      loadResourceTags(data.id)
    }
  }
}

/** 加载资源标签名，回显到 TagSelector */
const loadResourceTags = async (pictureId: number) => {
  try {
    const res = await getResourceTags({ targetType: RESOURCE_TYPE.PICTURE, targetId: pictureId })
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
  if (!spaceId.value) return
  // 防止重复请求同一个空间
  if (space.value && String(space.value.id) === String(spaceId.value)) return
  const res = await getSpaceVoById({ id: spaceId.value })
  if (res.data.code === 0 && res.data.data) {
    space.value = res.data.data
  }
}

// 仅监听 spaceId 变化，避免 fetchSpace 设置 space.value 后触发死循环
watch(spaceId, async () => {
  await fetchSpace()
  syncVisibility(pictureForm.visibility)
}, { immediate: true })
// 返回上一页
const goBack = () => {
  router.back()
}

onMounted(async () => {
  await getOldPicture()
  await getSpaceName()
  getTagAndCategoryList()
  isInitializing.value = false
})
</script>

<style scoped>
#addPicturePage {
  padding-bottom: 44px;
}

.section-divider {
  width: 100%;
  height: 50px;
  overflow: hidden;
  margin: -4px 0 10px;
}
.wave-svg {
  width: 100%;
  height: 100%;
  animation: waveDrift 6s ease-in-out infinite alternate;
}
.wave-1 { fill: rgba(127,155,138,0.14); }
.wave-2 { fill: rgba(181,166,203,0.10); }
@keyframes waveDrift {
  0% { transform: translateX(0) scaleY(1); }
  100% { transform: translateX(2%) scaleY(0.92); }
}

.upload-hero,
.upload-card,
.form-card {
  border-radius: 32px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

.upload-hero:hover,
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

.visibility-hint {
  margin: 10px 0 0;
  color: var(--az-text-tertiary);
  font-size: 12px;
  line-height: 1.6;
}

.visibility-status-card {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px 18px;
  margin-bottom: 14px;
  border-radius: 16px;
  border: 1px solid;
  transition: all 0.3s ease;
}

.visibility-status-card .status-icon {
  font-size: 28px;
  flex-shrink: 0;
}

.visibility-status-card .status-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.visibility-status-card .status-text strong {
  font-size: 16px;
  font-weight: 700;
}

.visibility-status-card .status-text span {
  font-size: 12px;
  color: inherit;
  opacity: 0.75;
}

/* 公开分享 — 橙色警示 */
.card-shared {
  background: linear-gradient(135deg, rgba(250, 140, 22, 0.12), rgba(250, 173, 20, 0.06));
  border-color: rgba(250, 140, 22, 0.35);
  color: #ad4e00;
}

/* 团队可见 — 蓝色 */
.card-team {
  background: linear-gradient(135deg, rgba(72, 124, 199, 0.1), rgba(72, 124, 199, 0.04));
  border-color: rgba(72, 124, 199, 0.3);
  color: #1f5a7a;
}

/* 仅自己 — 灰色 */
.card-private {
  background: linear-gradient(135deg, rgba(150, 150, 150, 0.08), rgba(150, 150, 150, 0.03));
  border-color: rgba(150, 150, 150, 0.25);
  color: #555;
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
