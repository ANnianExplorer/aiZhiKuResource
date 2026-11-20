<template>
  <div id="addDocumentPage" class="az-page resource-editor">
    <header class="upload-hero">
      <div class="editor-heading">
        <span class="editor-kind-icon" aria-hidden="true"><FileTextOutlined /></span>
        <h1>{{ route.query.id ? '编辑文档' : '上传文档' }}</h1>
      </div>
      <a-button class="editor-back" @click="goBack">
        <template #icon><ArrowLeftOutlined /></template>
        返回
      </a-button>
    </header>

    <UploadTargetFloat
      resource-label="文档"
      :space-id="effectiveSpaceId"
      :space-type="spaceType"
      :is-edit="!!documentId"
    />

    <section class="upload-workspace">
      <div class="upload-card az-glass">
        <div class="panel-title">
          <CloudUploadOutlined aria-hidden="true" />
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
          <FormOutlined aria-hidden="true" />
          <strong>整理文档信息</strong>
        </div>
        <div v-if="!document" class="empty-form-tip">
          <FileAddOutlined aria-hidden="true" />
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
                tree-icon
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
              <a-button type="primary" html-type="submit" class="editor-save"><SaveOutlined aria-hidden="true" /> 保存文档信息</a-button>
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
import '@/styles/resource-editor.css'
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { useRoute } from 'vue-router'
import router from '@/router'
import DocumentUpload from '@/components/document/upload/DocumentUpload.vue'
import UploadTargetFloat from '@/components/upload/UploadTargetFloat.vue'
import ResourceFilterIcon from '@/components/tag/ResourceFilterIcon.vue'
import TagSelector from '@/components/tag/TagSelector.vue'
import VisibilityConfirmModal from '@/components/workflow/VisibilityConfirmModal.vue'
import { ArrowLeftOutlined, CloudUploadOutlined, FormOutlined, FileAddOutlined, FileTextOutlined, SaveOutlined, GlobalOutlined, TeamOutlined, LockOutlined } from '@ant-design/icons-vue'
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
import { showUploadError } from '@/utils/uploadAdmission'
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
  try {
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
  } catch (error) {
    // 编辑转公开可能触发 429（全站公开申请额度）或 403（未开放）
    showUploadError(error, '保存失败')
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
