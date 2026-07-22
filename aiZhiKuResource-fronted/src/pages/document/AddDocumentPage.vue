<template>
  <div id="addDocumentPage" class="az-page">
    <section class="upload-hero az-glass">
      <div>
        <span class="az-pill">{{ route.query.id ? '更新文档' : '文档上传' }}</span>
        <h2>{{ route.query.id ? '替换文件或完善文档信息' : '上传一份可检索的知识文档' }}</h2>
      </div>
      <a-button shape="round" @click="goBack">返回上一页</a-button>
    </section>

    <section class="type-strip az-glass">
      <button class="type-chip" @click="router.push(spaceId ? `/add_picture?spaceId=${spaceId}` : '/add_picture')">图片</button>
      <button class="type-chip active">文档</button>
      <button class="type-chip" @click="router.push(spaceId ? `/add_video?spaceId=${spaceId}` : '/add_video')">视频</button>
      <button class="type-chip disabled" @click="showComingSoon('模板资源')">模板</button>
      <button class="type-chip disabled" @click="showComingSoon('AI 资源')">AI 资源</button>
    </section>

    <UploadTargetFloat
      resource-label="文档"
      :space-id="effectiveSpaceId"
      :space-type="spaceType"
      :is-edit="!!documentId"
    />

    <section class="upload-workspace">
      <div class="upload-card az-glass">
        <div class="panel-title">
          <span>Step 01</span>
          <strong>上传文档文件</strong>
        </div>
        <DocumentUpload
          v-model:title="uploadTitle"
          :space-id="spaceId"
          :document-id="documentId"
          :on-success="onUploadSuccess"
        />
      </div>

      <div class="form-card az-glass">
        <div class="panel-title">
          <span>Step 02</span>
          <strong>整理文档信息</strong>
        </div>
        <div v-if="!document" class="empty-form-tip">
          <h3>上传成功后继续编辑</h3>
          <p>文档上传后会在这里填写描述、分类、标签和可见性。</p>
        </div>
        <template v-else>
          <a-form layout="vertical" :model="documentForm" @finish="handleSubmit">
            <a-form-item label="标题" name="title" :rules="[{ required: true, message: '请输入标题' }]">
              <a-input v-model:value="documentForm.title" placeholder="文档标题" :maxlength="100" />
            </a-form-item>
            <a-form-item label="描述" name="description">
              <a-textarea
                v-model:value="documentForm.description"
                placeholder="简要说明文档内容"
                :rows="3"
                :maxlength="500"
                allow-clear
              />
            </a-form-item>
            <a-form-item label="分类" name="categoryId">
              <a-tree-select
                v-model:value="documentForm.categoryId"
                :tree-data="categoryTreeForSelect"
                placeholder="请选择分类"
                allow-clear
                tree-default-expand-all
                style="width: 100%"
              />
            </a-form-item>
            <a-form-item label="标签" name="tags">
              <TagSelector v-model="selectedTagNames" :max="MAX_TAGS_PER_RESOURCE" target-type="document" />
            </a-form-item>
            <a-form-item v-if="showVisibilityField" label="可见性" name="visibility">
              <a-radio-group v-model:value="documentForm.visibility" :options="visibilityOptions" />
              <p v-if="visibilityHint" class="visibility-hint">{{ visibilityHint }}</p>
            </a-form-item>
            <a-form-item>
              <a-button type="primary" html-type="submit" block>保存文档信息</a-button>
            </a-form-item>
          </a-form>
        </template>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { useRoute } from 'vue-router'
import router from '@/router'
import DocumentUpload from '@/components/document/upload/DocumentUpload.vue'
import UploadTargetFloat from '@/components/upload/UploadTargetFloat.vue'
import TagSelector from '@/components/tag/TagSelector.vue'
import { MAX_TAGS_PER_RESOURCE } from '@/constants/tag'
import {
  getDefaultDocVisibility,
  getDocVisibilityOptions,
  normalizeDocVisibility,
} from '@/constants/document'
import { SPACE_TYPE_ENUM } from '@/constants/space'
import { showComingSoon } from '@/utils/featureFlag'
import { editDocument, getDocumentVoById } from '@/api/documentController'
import { listCategoryForUser } from '@/api/categoryController'
import { getResourceTags } from '@/api/tagController'
import { getSpaceVoById } from '@/api/spaceController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'

const route = useRoute()
const loginUserStore = useLoginUserStore()

const document = ref<API.DocumentVO>()
const uploadTitle = ref('')
const documentForm = reactive<API.DocumentEditRequest>({
  id: 0,
  title: '',
  description: '',
  categoryId: undefined,
  tags: [],
  visibility: getDefaultDocVisibility(),
})

const spaceId = computed(() => route.query?.spaceId as string | undefined)
const documentId = computed(() => (route.query?.id ? (route.query.id as unknown as number) : undefined))
const spaceName = ref('')
const spaceType = ref<number | undefined>()

const effectiveSpaceId = computed(() => {
  if (spaceId.value) return spaceId.value
  if (document.value?.spaceId != null) return String(document.value.spaceId)
  return undefined
})

const inSpace = computed(() => !!spaceId.value || spaceType.value != null)
const showVisibilityField = computed(() => inSpace.value)
const visibilityOptions = computed(() => getDocVisibilityOptions(spaceType.value))
const visibilityHint = computed(() => {
  if (!showVisibilityField.value) return ''
  if (spaceType.value === SPACE_TYPE_ENUM.PRIVATE) {
    return '选择「公开分享」后需管理员审核，通过后方可在首页展示'
  }
  if (spaceType.value === SPACE_TYPE_ENUM.TEAM) {
    return '「团队可见」仅成员可访问；「公开分享」需审核后对外展示'
  }
  return ''
})

const syncVisibility = (visibility?: string) => {
  documentForm.visibility = normalizeDocVisibility(visibility, spaceType.value, inSpace.value)
}

const categoryTree = ref<API.CategoryUserVO[]>([])
const selectedTagNames = ref<string[]>([])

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

const onUploadSuccess = (doc: API.DocumentVO) => {
  document.value = doc
  documentForm.id = doc.id!
  documentForm.title = doc.title || uploadTitle.value
  documentForm.description = doc.description
  documentForm.categoryId = doc.categoryId
  if (doc.spaceId != null && spaceType.value == null) {
    loadSpaceInfo(String(doc.spaceId))
  }
  syncVisibility(documentId.value ? doc.visibility : undefined)
}

const handleSubmit = async () => {
  if (!document.value?.id) {
    message.error('请先上传文档')
    return
  }
  documentForm.tags = selectedTagNames.value
  syncVisibility(documentForm.visibility)
  const res = await editDocument({
    ...documentForm,
    id: document.value.id,
  })
  if (res.data.code === 0) {
    message.success('保存成功')
    if (spaceId.value || loginUserStore.loginUser.userRole === ACCESS_ENUM.ADMIN) {
      router.push(`/document/${document.value.id}`)
    } else {
      router.push('/')
    }
  } else {
    message.error('保存失败，' + res.data.message)
  }
}

const loadOldDocument = async () => {
  const id = documentId.value
  if (!id) return
  const res = await getDocumentVoById({ id })
  if (res.data.code === 0 && res.data.data) {
    const data = res.data.data
    document.value = data
    uploadTitle.value = data.title || ''
    documentForm.id = data.id!
    documentForm.title = data.title
    documentForm.description = data.description
    documentForm.categoryId = data.categoryId
    if (data.spaceId != null) {
      await loadSpaceInfo(String(data.spaceId))
    } else {
      spaceType.value = undefined
    }
    syncVisibility(data.visibility)
    if (data.tags?.length) {
      selectedTagNames.value = data.tags.map((t) => (typeof t === 'string' ? t : t.name!)).filter(Boolean)
    } else {
      loadResourceTags(data.id!)
    }
  }
}

const loadResourceTags = async (id: number) => {
  try {
    const res = await getResourceTags({ targetType: 'document', targetId: id })
    if (res.data.code === 0 && res.data.data?.length) {
      selectedTagNames.value = res.data.data.map((t: API.TagVO) => t.name!).filter(Boolean)
    }
  } catch {
    // 降级
  }
}

const loadSpaceInfo = async (id: string) => {
  const res = await getSpaceVoById({ id })
  if (res.data.code === 0 && res.data.data) {
    spaceName.value = res.data.data.spaceName || ''
    spaceType.value = res.data.data.spaceType
    syncVisibility(documentForm.visibility)
  }
}

const getSpaceName = async () => {
  if (!spaceId.value) {
    spaceType.value = undefined
    syncVisibility()
    return
  }
  await loadSpaceInfo(spaceId.value)
}

const getTagAndCategoryList = async () => {
  const catRes = await listCategoryForUser()
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
  }
}

const goBack = () => router.back()

onMounted(() => {
  loadOldDocument()
  getSpaceName()
  getTagAndCategoryList()
})

watch(spaceId, () => {
  getSpaceName()
})
</script>

<style scoped>
#addDocumentPage {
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
  margin: 8px 0 0;
  color: var(--az-text-tertiary);
  font-size: 12px;
  line-height: 1.6;
}

@media (max-width: 960px) {
  .upload-hero {
    flex-direction: column;
  }

  .upload-workspace {
    grid-template-columns: 1fr;
  }
}
</style>
