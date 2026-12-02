<template>
  <div id="spaceDetailPage" class="az-page">
    <header class="space-header">
      <div class="space-heading">
        <span class="space-kind">{{ spaceTypeLabel }}</span>
        <h1>{{ space.spaceName || '资源空间' }}</h1>
        <div v-if="space.id" class="space-stats">
          <span><strong>{{ space.totalCount ?? 0 }}</strong> 项资源</span>
          <span class="space-capacity">
            <strong>{{ formatSize(space.totalSize) }}</strong>
            <span v-if="space.maxSize">/ {{ formatSize(space.maxSize) }}</span>
          </span>
          <a-progress
            v-if="space.maxSize"
            :percent="spaceUsagePercent"
            :show-info="false"
            stroke-color="#5f7f6d"
            size="small"
          />
        </div>
      </div>

      <div class="space-actions">
        <a-dropdown v-if="canUploadResource" :trigger="['click']">
          <a-button type="primary">
            <PlusOutlined /> 上传资源 <DownOutlined class="action-chevron" />
          </a-button>
          <template #overlay>
            <a-menu>
              <a-menu-item key="picture">
                <RouterLink :to="{ path: '/add_picture', query: { spaceId: id } }">创建图片</RouterLink>
              </a-menu-item>
              <a-menu-item key="document">
                <RouterLink :to="{ path: '/add_document', query: { spaceId: id } }">上传文档</RouterLink>
              </a-menu-item>
              <a-menu-item key="video">
                <RouterLink :to="{ path: '/add_video', query: { spaceId: id } }">上传视频</RouterLink>
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
        <a-button
          v-if="canEditResource && activeResourceType === RESOURCE_TYPE.PICTURE"
          :disabled="loading || !dataList.length"
          @click="batchEditPictureModalRef?.openModal()"
        >
          <EditOutlined /> 批量编辑
        </a-button>
        <a-dropdown v-if="canManageSpaceUser" :trigger="['click']">
          <a-button>
            <SettingOutlined /> 空间管理 <DownOutlined class="action-chevron" />
            <a-badge v-if="pendingCount" :count="pendingCount" />
          </a-button>
          <template #overlay>
            <a-menu>
              <a-menu-item key="members">
                <RouterLink :to="'/spaceUserManage/' + id"><TeamOutlined /> 成员管理</RouterLink>
              </a-menu-item>
              <a-menu-item key="analyze">
                <RouterLink :to="{ path: '/space_analyze', query: { spaceId: id } }" target="_blank" rel="noopener">
                  <BarChartOutlined /> 空间分析
                </RouterLink>
              </a-menu-item>
              <a-menu-item key="workflow">
                <RouterLink :to="'/space/' + id + '/workflow'">
                  <AuditOutlined /> 审批中心 <a-badge v-if="pendingCount" :count="pendingCount" />
                </RouterLink>
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
      </div>
    </header>

    <section ref="toolbar" class="space-toolbar" aria-label="空间资源">
      <div class="resource-types" role="group" aria-label="资源类型">
        <button
          v-for="type in resourceTypes"
          :key="type.value"
          type="button"
          :aria-pressed="activeResourceType === type.value"
          @click="switchResourceType(type.value)"
        >{{ type.label }}</button>
      </div>
      <div class="search-controls">
        <a-input-search
          v-model:value="keywordDraft"
          aria-label="搜索空间资源"
          placeholder="搜索名称或简介"
          enter-button="搜索"
          allow-clear
          @search="submitKeyword"
        />
        <a-button
          :type="hasAdvancedFilters && !isColorSearch ? 'primary' : 'default'"
          :aria-expanded="advancedOpen"
          @click="openFilters"
        >
          <FilterOutlined /> 高级筛选
        </a-button>
      </div>
    </section>

    <div v-if="isColorSearch" class="active-color">
      <span class="color-swatch" :style="{ backgroundColor: activeColor }" aria-hidden="true" />
      <span>按颜色匹配 {{ activeColor }}</span>
      <a-button type="link" size="small" @click="clearColorSearch">退出颜色搜索</a-button>
    </div>

    <div v-if="loadError" class="resource-error" role="status">
      <span>资源加载失败，请重试。</span>
      <a-button @click="fetchResources">重试</a-button>
    </div>
    <PictureList
      v-else-if="activeResourceType === RESOURCE_TYPE.PICTURE"
      :data-list="dataList"
      :loading="loading"
      :can-edit="canEditResource"
      :can-delete="canDeleteResource"
      :current-space-id="id"
      :is-team-space="space.spaceType === SPACE_TYPE_ENUM.TEAM"
      :on-reload="fetchResources"
      can-search
      show-op
      waterfall
    />
    <DocumentList
      v-else-if="activeResourceType === RESOURCE_TYPE.DOCUMENT"
      :data-list="documentDataList"
      :loading="loading"
      :can-edit="canEditResource"
      :can-delete="canDeleteResource"
      :on-reload="fetchResources"
      nav-from="space"
      show-op
      waterfall
    />
    <VideoList
      v-else
      :data-list="videoDataList"
      :loading="loading"
      :can-edit="canEditResource"
      :can-delete="canDeleteResource"
      :on-reload="fetchResources"
      nav-from="space"
      show-op
      waterfall
    />

    <a-pagination
      v-if="!loadError && !isColorSearch && total > pageSize"
      :current="page"
      :page-size="pageSize"
      :total="total"
      :disabled="loading"
      :show-size-changer="false"
      class="space-pagination"
      @change="onPageChange"
    />

    <a-modal
      v-model:open="advancedOpen"
      :title="activeTypeLabel + '筛选'"
      :width="560"
      :style="{ top: 'min(6vh, 40px)' }"
      :body-style="{ maxHeight: 'calc(100dvh - 128px)', overflowY: 'auto' }"
      :footer="null"
      destroy-on-close
    >
      <div v-if="advancedOpen" class="advanced-fields">
        <PictureSearchForm
          v-if="activeResourceType === RESOURCE_TYPE.PICTURE"
          :initial-filters="pictureFilters"
          :on-search="onPictureFilters"
        />
        <DocumentSearchForm
          v-else-if="activeResourceType === RESOURCE_TYPE.DOCUMENT"
          :initial-filters="documentFilters"
          :on-search="onDocumentFilters"
          compact
        />
        <VideoSearchForm v-else :initial-filters="videoFilters" :on-search="onVideoFilters" compact />

        <section v-if="activeResourceType === RESOURCE_TYPE.PICTURE" class="color-search">
          <label for="space-color-filter">按颜色匹配</label>
          <input id="space-color-filter" v-model="colorDraft" type="color" />
          <a-button @click="searchByColor">搜索相近颜色</a-button>
        </section>
      </div>
    </a-modal>

    <EditBatchPictureModal
      v-if="canEditResource"
      :key="id"
      ref="batchEditPictureModalRef"
      :space-id="spaceId"
      :picture-list="dataList"
      :on-success="fetchResources"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import {
  AuditOutlined, BarChartOutlined, DownOutlined, EditOutlined,
  FilterOutlined, PlusOutlined, SettingOutlined, TeamOutlined,
} from '@ant-design/icons-vue'
import { getSpaceVoById } from '@/api/spaceController'
import { getPictureVoList, searchPictureByColor } from '@/api/pictureController'
import { getDocumentVoList } from '@/api/documentController'
import { getVideoVoList } from '@/api/videoController'
import { listWorkflowInstances } from '@/api/adminWorkflowController'
import { SPACE_PERMISSION_ENUM, SPACE_TYPE_ENUM, SPACE_TYPE_MAP } from '@/constants/space'
import { RESOURCE_TYPE } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import { formatSize } from '@/utils'
import PictureList from '@/components/picture/PictureList.vue'
import DocumentList from '@/components/document/DocumentList.vue'
import VideoList from '@/components/video/VideoList.vue'
import PictureSearchForm from '@/components/picture/PictureSearchForm.vue'
import DocumentSearchForm from '@/components/document/DocumentSearchForm.vue'
import VideoSearchForm from '@/components/video/VideoSearchForm.vue'
import EditBatchPictureModal from '@/components/picture/EditBatchPictureModal.vue'

const props = defineProps<{ id: number | string }>()
// 保留路由中的 ID 字符串精度，后端将其作为 Long 解析。
const spaceId = computed(() => props.id as number)
const space = ref<API.SpaceVO>({})
const spaceTypeLabel = computed(() =>
  space.value.spaceType == null ? '资源空间' : SPACE_TYPE_MAP[space.value.spaceType] ?? '资源空间',
)
const permissionList = computed(() => space.value.permissionList)
const canManageSpaceUser = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.SPACE_USER_MANAGE)
const canUploadResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_UPLOAD)
const canEditResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_EDIT)
const canDeleteResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_DELETE)

const spaceUsagePercent = computed(() => {
  if (!space.value.maxSize) return 0
  return Math.min(100, Number((((space.value.totalSize ?? 0) * 100) / space.value.maxSize).toFixed(1)))
})

const resourceTypes = [
  { value: RESOURCE_TYPE.PICTURE, label: '图片' },
  { value: RESOURCE_TYPE.DOCUMENT, label: '文档' },
  { value: RESOURCE_TYPE.VIDEO, label: '视频' },
] as const
type SpaceResourceType = (typeof resourceTypes)[number]['value']
const activeResourceType = ref<SpaceResourceType>(RESOURCE_TYPE.PICTURE)
const activeTypeLabel = computed(() => resourceTypes.find((type) => type.value === activeResourceType.value)?.label)
const dataList = ref<API.PictureVO[]>([])
const documentDataList = ref<API.DocumentVO[]>([])
const videoDataList = ref<API.VideoVO[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 12
const loading = ref(true)
const loadError = ref(false)
const pendingCount = ref(0)
const toolbar = ref<HTMLElement>()
const batchEditPictureModalRef = ref<InstanceType<typeof EditBatchPictureModal>>()

const keywordDraft = ref('')
const keywords = reactive<Record<SpaceResourceType, string>>({ picture: '', document: '', video: '' })
const pictureFilters = ref<API.PictureQueryRequest>({})
const documentFilters = ref<API.DocumentQueryRequest>({})
const videoFilters = ref<API.VideoQueryRequest>({})
const activeFilters = computed(() => {
  if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) return documentFilters.value
  if (activeResourceType.value === RESOURCE_TYPE.VIDEO) return videoFilters.value
  return pictureFilters.value
})
const hasAdvancedFilters = computed(() => Object.values(activeFilters.value).some((value) =>
  Array.isArray(value) ? value.length > 0 : value != null && value !== '',
))

const advancedOpen = ref(false)
const activeColor = ref('')
const colorDraft = ref('#5f7f6d')
const isColorSearch = computed(() => activeResourceType.value === RESOURCE_TYPE.PICTURE && !!activeColor.value)

const openFilters = () => {
  colorDraft.value = activeColor.value || '#5f7f6d'
  advancedOpen.value = true
}

const readData = <T,>(response: { data: { code?: number; data?: T; message?: string } }) => {
  if (response.data.code !== 0 || response.data.data == null) throw new Error(response.data.message)
  return response.data.data
}

let requestVersion = 0
const fetchResources = async () => {
  const request = ++requestVersion
  const type = activeResourceType.value
  const query = {
    current: page.value,
    pageSize,
    sortField: 'createTime',
    sortOrder: 'descend',
    spaceId: spaceId.value,
    searchText: keywords[type] || undefined,
  }
  loading.value = true
  loadError.value = false

  try {
    if (isColorSearch.value) {
      const pictures = readData(await searchPictureByColor({ picColor: activeColor.value, spaceId: query.spaceId }))
      if (request !== requestVersion) return
      dataList.value = pictures
      total.value = pictures.length
    } else if (type === RESOURCE_TYPE.DOCUMENT) {
      const result = readData(await getDocumentVoList({ ...documentFilters.value, ...query }))
      if (request !== requestVersion) return
      documentDataList.value = result.records ?? []
      total.value = Number(result.total ?? 0)
    } else if (type === RESOURCE_TYPE.VIDEO) {
      const result = readData(await getVideoVoList({ ...videoFilters.value, ...query }))
      if (request !== requestVersion) return
      videoDataList.value = result.records ?? []
      total.value = Number(result.total ?? 0)
    } else {
      const result = readData(await getPictureVoList({ ...pictureFilters.value, ...query }))
      if (request !== requestVersion) return
      dataList.value = result.records ?? []
      total.value = Number(result.total ?? 0)
    }
  } catch {
    if (request === requestVersion) loadError.value = true
  } finally {
    if (request === requestVersion) loading.value = false
  }
}

const refreshFirstPage = () => {
  page.value = 1
  fetchResources()
}

const switchResourceType = (type: SpaceResourceType) => {
  if (type === activeResourceType.value) return
  activeResourceType.value = type
  keywordDraft.value = keywords[type]
  total.value = 0
  refreshFirstPage()
}

const onPageChange = (nextPage: number) => {
  page.value = nextPage
  toolbar.value?.scrollIntoView({ block: 'start' })
  fetchResources()
}

const clearColorSearch = () => {
  activeColor.value = ''
  refreshFirstPage()
}

const submitKeyword = (keyword: string) => {
  keywords[activeResourceType.value] = keyword.trim()
  if (activeResourceType.value === RESOURCE_TYPE.PICTURE) activeColor.value = ''
  refreshFirstPage()
}

const applyFilters = () => {
  advancedOpen.value = false
  if (activeResourceType.value === RESOURCE_TYPE.PICTURE) activeColor.value = ''
  refreshFirstPage()
}

const onPictureFilters = (filters: API.PictureQueryRequest) => {
  pictureFilters.value = filters
  applyFilters()
}
const onDocumentFilters = (filters: API.DocumentQueryRequest) => {
  documentFilters.value = filters
  applyFilters()
}
const onVideoFilters = (filters: API.VideoQueryRequest) => {
  videoFilters.value = filters
  applyFilters()
}

const searchByColor = () => {
  activeColor.value = colorDraft.value
  advancedOpen.value = false
  refreshFirstPage()
}

watch(spaceId, (id, _, onCleanup) => {
  let active = true
  onCleanup(() => { active = false })
  space.value = {}
  pendingCount.value = 0
  dataList.value = []
  documentDataList.value = []
  videoDataList.value = []
  total.value = 0
  pictureFilters.value = {}
  documentFilters.value = {}
  videoFilters.value = {}
  Object.assign(keywords, { picture: '', document: '', video: '' })
  keywordDraft.value = ''
  advancedOpen.value = false
  activeColor.value = ''
  refreshFirstPage()

  getSpaceVoById({ id }).then(readData).then((detail) => {
    if (!active) return
    space.value = detail
    if (canManageSpaceUser.value) {
      listWorkflowInstances({ current: 1, pageSize: 1, status: 'pending', spaceId: id })
        .then(readData)
        .then((result) => { if (active) pendingCount.value = Number(result.total ?? 0) })
        .catch(() => {})
    }
  }).catch(() => {
    if (active) message.error('获取空间详情失败')
  })
}, { immediate: true })
</script>

<style scoped>
#spaceDetailPage {
  padding: 0 12px 24px;
}

.space-header {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 14px 24px;
  padding: 14px 0 16px;
  border-bottom: 1px solid var(--az-border-subtle);
}

.space-heading {
  min-width: 0;
}

.space-kind {
  color: #4d6858;
  font-size: 12px;
  font-weight: 650;
}

.space-heading h1 {
  margin: 2px 0 6px;
  color: var(--az-text-primary);
  font-size: clamp(24px, 2.7vw, 38px);
  line-height: 1.18;
  overflow-wrap: anywhere;
}

.space-stats {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 5px 12px;
  font-size: 12px;
  color: var(--az-text-secondary);
}

.space-stats strong {
  color: var(--az-text-primary);
  font-weight: 650;
}

.space-stats :deep(.ant-progress) {
  width: 70px;
  margin: 0;
}

.space-actions,
.search-controls {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
}

.action-chevron {
  font-size: 10px;
}

.space-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px 14px;
  padding: 11px 0 13px;
}

.resource-types {
  display: flex;
  gap: 4px;
}

.resource-types button {
  min-height: 32px;
  padding: 0 15px;
  border: 0;
  border-radius: 6px;
  color: var(--az-text-primary);
  background: transparent;
  font: inherit;
  font-weight: 600;
  cursor: pointer;
}

.resource-types button[aria-pressed='true'] {
  color: #fff;
  background: #355645;
}

.resource-types button[aria-pressed='false']:hover {
  background: #e9f0eb;
}

.resource-types button:focus-visible {
  outline: 2px solid #355645;
  outline-offset: 2px;
}

.search-controls {
  width: min(100%, 410px);
  flex-wrap: nowrap;
}

.search-controls :deep(.ant-input-search) {
  flex: 1;
  min-width: 0;
}

.active-color {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin: 0 0 10px;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.color-swatch {
  width: 14px;
  height: 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 3px;
}

.space-pagination,
.resource-error {
  display: flex;
  justify-content: center;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 20px;
}

.advanced-fields {
  padding: 2px;
}

.advanced-fields :deep(.ant-form) {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px 12px;
}

.advanced-fields :deep(.ant-form-item) {
  margin: 0;
}

.advanced-fields :deep(.ant-form-item-label) {
  padding-bottom: 3px;
}

.advanced-fields :deep(.filter-wide) {
  grid-column: 1 / -1;
}

.advanced-fields :deep(.filter-actions),
.color-search {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px;
}

.color-search {
  justify-content: flex-start;
  margin-top: 13px;
  padding-top: 13px;
  border-top: 1px solid var(--az-border-subtle);
}

.color-search input {
  width: 34px;
  height: 28px;
  padding: 1px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 5px;
  background: #fff;
  cursor: pointer;
}

@media (max-width: 620px) {
  #spaceDetailPage {
    padding-inline: 14px;
  }

  .space-header {
    padding-block: 8px 10px;
    gap: 9px;
  }

  .space-toolbar {
    padding-block: 8px 10px;
  }
}

@media (max-width: 480px) {
  .space-toolbar :deep(.ant-input) {
    min-width: 0;
  }

  #spaceDetailPage :deep(.picture-list .author-line) {
    flex-wrap: wrap;
    gap: 4px 6px;
  }

  #spaceDetailPage :deep(.picture-list .author-name) {
    min-width: 3ch;
  }

  #spaceDetailPage :deep(.picture-list .action-btn) {
    width: 28px;
    height: 28px;
    border-radius: 7px;
  }

}
</style>
