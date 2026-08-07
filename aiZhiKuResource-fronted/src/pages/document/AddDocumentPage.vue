<template>
  <div id="addDocumentPage" class="az-page">
    <section class="upload-hero az-glass">
      <div>
        <span class="az-pill">{{ route.query.id ? '更新文档' : '文档上传' }}</span>
        <h2>{{ route.query.id ? '替换文件或完善文档信息' : '上传一份可检索的知识文档' }}</h2>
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
          :existing-doc="document"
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
              <TagSelector v-model="selectedTagNames" :max="MAX_TAGS_PER_RESOURCE" :target-type="RESOURCE_TYPE.DOCUMENT" />
            </a-form-item>
            <a-form-item v-if="showVisibilityField" label="可见性" name="visibility">
              <div class="visibility-status-card" :class="'card-' + documentForm.visibility">
                <div class="status-icon">
                  <GlobalOutlined v-if="documentForm.visibility === 'shared'" />
                  <TeamOutlined v-else-if="documentForm.visibility === 'team'" />
                  <LockOutlined v-else />
                </div>
                <div class="status-text">
                  <strong>{{ visibilityStatusLabel }}</strong>
                  <span>{{ visibilityStatusDesc }}</span>
                </div>
              </div>
              <!-- ⚠️ 内容安全违规标记：禁止申请共享（后端 shareForbidden 判定，不泄露审核身份） -->
              <a-alert
                v-if="document?.shareForbidden"
                type="warning"
                show-icon
                message="该资源因内容安全审核未通过，无法申请共享，请联系管理员处理"
                style="margin-bottom: 12px"
              />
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

    <VisibilityConfirmModal
      :visible="visibilityConfirmVisible"
      :resource-title="documentForm.title || ''"
      @confirm="onVisibilityConfirm"
      @cancel="onVisibilityCancel"
    />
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
import VisibilityConfirmModal from '@/components/workflow/VisibilityConfirmModal.vue'
import { GlobalOutlined, TeamOutlined, LockOutlined } from '@ant-design/icons-vue'
import { MAX_TAGS_PER_RESOURCE } from '@/constants/tag'
import { RESOURCE_TYPE } from '@/constants/resource'
import {
  getDocVisibilityOptions,
  normalizeDocVisibility,
} from '@/constants/document'
import { SPACE_TYPE_ENUM } from '@/constants/space'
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
  visibility: 'private',
})

const spaceId = computed(() => route.query?.spaceId as string | undefined)
const documentId = computed(() => (route.query?.id ? (route.query.id as unknown as number) : undefined))

// 右侧表单标题变化 → 同步左侧 card 标题
watch(() => documentForm.title, (val) => { if (val) uploadTitle.value = val })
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

const visibilityStatusLabel = computed(() => {
  const vis = documentForm.visibility
  if (vis === 'shared') return '公开分享'
  if (vis === 'team') return '团队可见'
  return '仅自己可见'
})

const visibilityStatusDesc = computed(() => {
  const vis = documentForm.visibility
  if (vis === 'shared') return '保存后提交审核，通过后资源将在公共广场展示'
  if (vis === 'team') return '仅空间内成员可以查看此资源'
  return '仅你本人可以查看此资源'
})

const visibilityConfirmVisible = ref(false)
const prevVisibility = ref<string>()
const isInitializing = ref(true)

watch(() => documentForm.visibility, (newVal, oldVal) => {
  if (isInitializing.value) return
  if (newVal === 'shared' && oldVal !== 'shared') {
    // ⚠️ 2026-08-07：内容安全违规标记的资源禁止申请共享（后端 fillReviewInfo 同源拦截，403 兜底）
    if (document.value?.shareForbidden) {
      documentForm.visibility = oldVal
      message.warning('资源因内容安全审核未通过，无法申请共享，请联系管理员处理')
      return
    }
    prevVisibility.value = oldVal
    visibilityConfirmVisible.value = true
  }
})

const onVisibilityConfirm = () => { visibilityConfirmVisible.value = false }
const onVisibilityCancel = () => {
  documentForm.visibility = prevVisibility.value || 'private'
  visibilityConfirmVisible.value = false
}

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
    const res = await getResourceTags({ targetType: RESOURCE_TYPE.DOCUMENT, targetId: id })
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

onMounted(async () => {
  await loadOldDocument()
  await getSpaceName()
  getTagAndCategoryList()
  isInitializing.value = false
})

watch(spaceId, () => {
  getSpaceName()
})
</script>

<style scoped>
#addDocumentPage {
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

.visibility-status-card .status-icon { font-size: 28px; flex-shrink: 0; }

.visibility-status-card .status-text { display: flex; flex-direction: column; gap: 2px; }

.visibility-status-card .status-text strong { font-size: 16px; font-weight: 700; }

.visibility-status-card .status-text span { font-size: 12px; opacity: 0.75; }

.card-shared {
  background: linear-gradient(135deg, rgba(250, 140, 22, 0.12), rgba(250, 173, 20, 0.06));
  border-color: rgba(250, 140, 22, 0.35);
  color: #ad4e00;
}

.card-team {
  background: linear-gradient(135deg, rgba(72, 124, 199, 0.1), rgba(72, 124, 199, 0.04));
  border-color: rgba(72, 124, 199, 0.3);
  color: #1f5a7a;
}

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
}
</style>
