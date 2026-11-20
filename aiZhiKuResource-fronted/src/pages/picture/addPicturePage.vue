<template>
  <div id="addPicturePage" class="az-page resource-editor">
    <header class="upload-hero">
      <div class="editor-heading">
        <span class="editor-kind-icon" aria-hidden="true"><PictureOutlined /></span>
        <h1>{{ route.query.id ? '编辑图片' : '上传图片' }}</h1>
      </div>
      <a-button class="editor-back" @click="goBack">
        <template #icon><ArrowLeftOutlined /></template>
        返回
      </a-button>
    </header>

    <UploadTargetFloat
      resource-label="图片"
      :space-id="effectiveSpaceId"
      :space-type="space?.spaceType"
      :is-edit="!!route.query.id"
    />

    <section class="upload-workspace">
      <div class="upload-card az-glass">
        <div class="panel-title">
          <CloudUploadOutlined aria-hidden="true" />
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
          <FormOutlined aria-hidden="true" />
          <strong>整理资源信息</strong>
        </div>
        <div v-if="!picture" class="empty-form-tip">
          <FileAddOutlined aria-hidden="true" />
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
                tree-icon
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
              <a-button type="primary" html-type="submit" class="editor-save"><SaveOutlined aria-hidden="true" />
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
import ResourceFilterIcon from '@/components/tag/ResourceFilterIcon.vue'
import TagSelector from '@/components/tag/TagSelector.vue'
import UploadTargetFloat from '@/components/upload/UploadTargetFloat.vue'
import { MAX_TAGS_PER_RESOURCE } from '@/constants/tag'
import { RESOURCE_TYPE } from '@/constants/resource'
import {
  getPictureVisibilityOptions,
  normalizePictureVisibility,
} from '@/constants/picture'
import '@/styles/resource-editor.css'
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
import { ArrowLeftOutlined, CloudUploadOutlined, FormOutlined, FileAddOutlined, PictureOutlined, SaveOutlined, EditOutlined, FullscreenOutlined, GlobalOutlined, TeamOutlined, LockOutlined } from '@ant-design/icons-vue'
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
    const countPart = node.resourceCount != null && node.resourceCount > 0 ? ` (${node.resourceCount})` : ''
    return {
      title: `${node.name}${countPart}`,
      icon: () => h(ResourceFilterIcon, { kind: 'category', name: node.name, icon: node.icon }),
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
