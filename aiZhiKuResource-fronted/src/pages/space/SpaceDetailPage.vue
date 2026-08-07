<template>
  <div id="spaceDetailPage" class="az-page">
    <section class="space-hero az-glass">
      <div class="space-main">
        <span class="az-pill">{{ SPACE_TYPE_MAP[space.spaceType] || '资源空间' }}</span>
        <h1>{{ space.spaceName || '资源空间' }}</h1>
        <p>整理个人和团队资源，沉淀可复用的图片、素材与知识内容。</p>
        <div class="space-actions">
          <a-button type="primary" shape="round" :href="`/add_picture?spaceId=${id}`" v-if="canUploadResource">
            + 创建图片
          </a-button>
          <a-button shape="round" :href="`/add_document?spaceId=${id}`" v-if="canUploadResource">
            + 上传文档
          </a-button>
          <a-button shape="round" :href="`/add_video?spaceId=${id}`" v-if="canUploadResource">
            + 上传视频
          </a-button>
          <a-button shape="round" :icon="h(EditOutlined)" @click="doBatchEdit" v-if="canEditResource && activeResourceType === RESOURCE_TYPE.PICTURE">
            批量编辑
          </a-button>
        </div>
      </div>

      <div class="space-stats">
        <div class="stat-card">
          <span>资源数量</span>
          <strong>{{ space.totalCount ?? 0 }}</strong>
        </div>
        <div class="stat-card">
          <span>容量使用</span>
          <strong>{{ formatSize(space.totalSize) }}</strong>
          <small>/ {{ formatSize(space.maxSize) }}</small>
        </div>
        <a-tooltip :title="`占用空间 ${formatSize(space.totalSize)} / ${formatSize(space.maxSize)}`">
          <a-progress type="circle" :percent="spaceUsagePercent" :size="74" />
        </a-tooltip>
      </div>
    </section>

    <section class="collab-strip az-glass">
      <a-button
        shape="round"
        :icon="h(TeamOutlined)"
        :href="`/spaceUserManage/${id}`"
        v-if="canManageSpaceUser"
      >
        成员管理
      </a-button>
      <a-button
        shape="round"
        :icon="h(BarChartOutlined)"
        :href="`/space_analyze?spaceId=${id}`"
        v-if="canManageSpaceUser"
        target="_blank"
      >
        空间分析
      </a-button>
      <button class="future-chip" @click="showComingSoon('协作动态')">协作动态</button>
      <a-button
        shape="round"
        :icon="h(AuditOutlined)"
        :href="`/space/${id}/workflow`"
        v-if="canManageSpaceUser"
      >
        审批中心
        <a-badge v-if="pendingCount > 0" :count="pendingCount" :offset="[6, -4]" />
      </a-button>
      <button class="future-chip" @click="showComingSoon('AI 整理')">AI 整理</button>
    </section>

    <section class="search-card az-glass">
      <DocumentSearchForm v-if="activeResourceType === RESOURCE_TYPE.DOCUMENT" :on-search="onDocumentSearch" />
      <VideoSearchForm v-else-if="activeResourceType === RESOURCE_TYPE.VIDEO" :on-search="onVideoSearch" />
      <template v-else>
        <PictureSearchForm :onSearch="onSearch" />
        <div class="color-search">
          <span>按颜色搜索</span>
          <color-picker format="hex" @pureColorChange="onColorChange" />
        </div>
      </template>
    </section>

    <section class="space-toolbar">
      <div>
        <h2 class="az-section-title">空间资源</h2>
        <a-tabs v-model:activeKey="activeResourceType" @change="onResourceTypeChange">
          <a-tab-pane :key="RESOURCE_TYPE.PICTURE" tab="图片" />
          <a-tab-pane :key="RESOURCE_TYPE.DOCUMENT" tab="文档" />
          <a-tab-pane :key="RESOURCE_TYPE.VIDEO" tab="视频" />
        </a-tabs>
      </div>
      <span class="az-pill">{{ paginationCurrent }} / {{ totalPages || 1 }}</span>
    </section>

    <PictureList
      v-if="activeResourceType === RESOURCE_TYPE.PICTURE"
      :dataList="dataList"
      :loading="loading"
      :show-op="true"
      :canSearch="true"
      :canEdit="canEditResource"
      :canDelete="canDeleteResource"
      :onReload="fetchData"
    />
    <DocumentList
      v-else-if="activeResourceType === RESOURCE_TYPE.DOCUMENT"
      :data-list="documentDataList"
      :loading="loading"
      :show-op="true"
      :can-edit="canEditResource"
      :can-delete="canDeleteResource"
      :on-reload="fetchDocumentData"
      nav-from="space"
    />
    <VideoList
      v-else-if="activeResourceType === RESOURCE_TYPE.VIDEO"
      :data-list="videoDataList"
      :loading="loading"
      :show-op="true"
      :can-edit="canEditResource"
      :can-delete="canDeleteResource"
      :on-reload="fetchVideoData"
      nav-from="space"
    />

    <div class="space-pagination az-glass">
      <button
        class="page-jump-btn"
        :disabled="paginationCurrent <= 1"
        @click="onPageChange(paginationCurrent - 1, paginationPageSize)"
      >
        上一页
      </button>
      <a-pagination
        v-model:current="paginationCurrent"
        v-model:pageSize="paginationPageSize"
        :total="total"
        :show-size-changer="false"
        :show-total="showPaginationTotal"
        @change="onPageChange"
      />
      <button
        class="page-jump-btn"
        :disabled="paginationCurrent >= (totalPages || 1)"
        @click="onPageChange(paginationCurrent + 1, paginationPageSize)"
      >
        下一页
      </button>
    </div>

    <EditBatchPictureModal
      ref="batchEditPictureModalRef"
      :spaceId="id"
      :pictureList="dataList"
      :onSuccess="onBatchEditPictureSuccess"
    />
  </div>
</template>
<script setup lang="ts">
import { getSpaceVoById } from '@/api/spaceController'
import {
  getPictureVoList,
  searchPictureByColor
} from '@/api/pictureController'
import { SPACE_LEVEL_ENUM, SPACE_LEVEL_OPTIONS, SPACE_PERMISSION_ENUM, SPACE_TYPE_MAP } from '@/constants/space'
import { RESOURCE_TYPE } from '@/constants/resource'
import { createSpacePermissionChecker } from '@/utils/spacePermission'
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { formatSize } from '@/utils'
import PictureList from '@/components/picture/PictureList.vue'
import DocumentList from '@/components/document/DocumentList.vue'
import DocumentSearchForm from '@/components/document/DocumentSearchForm.vue'
import { getDocumentVoList } from '@/api/documentController'
import { getVideoVoList } from '@/api/videoController'
import { listWorkflowInstances } from '@/api/adminWorkflowController'
import VideoList from '@/components/video/VideoList.vue'
import VideoSearchForm from '@/components/video/VideoSearchForm.vue'
import { EditOutlined, AuditOutlined, BarChartOutlined, TeamOutlined } from '@ant-design/icons-vue'
import PictureSearchForm from '@/components/picture/PictureSearchForm.vue'
import { ColorPicker } from 'vue3-colorpicker'
import 'vue3-colorpicker/style.css'
import EditBatchPictureModal from '@/components/picture/EditBatchPictureModal.vue'

const props = defineProps<{
  id: number | string
}>()
const space = ref<API.SpaceVO>({})

const permissionList = computed(() => space.value.permissionList)
const canManageSpaceUser = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.SPACE_USER_MANAGE)
const canUploadResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_UPLOAD)
const canEditResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_EDIT)
const canDeleteResource = createSpacePermissionChecker(permissionList, SPACE_PERMISSION_ENUM.RESOURCE_DELETE)

// 获取空间详情
const fetchSpaceDetail = async () => {
  try {
    const res = await getSpaceVoById({
      id: props.id
    })
    if (res.data.code === 0 && res.data.data) {
      space.value = res.data.data
    } else {
      message.error('获取空间详情失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('获取空间详情失败：' + e.message)
  }
}
// 数据
const activeResourceType = ref<'picture' | 'document' | 'video'>(RESOURCE_TYPE.PICTURE)
const dataList = ref<API.PictureVO[]>([])
const documentDataList = ref<API.DocumentVO[]>([])
const videoDataList = ref<API.VideoVO[]>([])
const total = ref(0)
const loading = ref(true)

const documentSearchParams = ref<API.DocumentQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend',
})

const videoSearchParams = ref<API.VideoQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend',
})

const spaceUsagePercent = computed(() => {
  if (!space.value.maxSize || !space.value.totalSize) {
    return 0
  }
  return Number(((space.value.totalSize * 100) / space.value.maxSize).toFixed(1))
})

const paginationCurrent = computed({
  get: () =>
    activeResourceType.value === RESOURCE_TYPE.DOCUMENT
      ? documentSearchParams.value.current ?? 1
      : activeResourceType.value === RESOURCE_TYPE.VIDEO
        ? videoSearchParams.value.current ?? 1
        : searchParams.value.current ?? 1,
  set: (page: number) => {
    if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
      documentSearchParams.value.current = page
    } else if (activeResourceType.value === RESOURCE_TYPE.VIDEO) {
      videoSearchParams.value.current = page
    } else {
      searchParams.value.current = page
    }
  },
})

const paginationPageSize = computed({
  get: () =>
    activeResourceType.value === RESOURCE_TYPE.DOCUMENT
      ? documentSearchParams.value.pageSize ?? 12
      : activeResourceType.value === RESOURCE_TYPE.VIDEO
        ? videoSearchParams.value.pageSize ?? 12
        : searchParams.value.pageSize ?? 12,
  set: (pageSize: number) => {
    if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
      documentSearchParams.value.pageSize = pageSize
    } else if (activeResourceType.value === RESOURCE_TYPE.VIDEO) {
      videoSearchParams.value.pageSize = pageSize
    } else {
      searchParams.value.pageSize = pageSize
    }
  },
})

const totalPages = computed(() => Math.ceil(total.value / (paginationPageSize.value || 12)))

const showPaginationTotal = (totalCount: number) => {
  return `第 ${paginationCurrent.value} / ${totalPages.value || 1} 页 · 共 ${totalCount} 条`
}

// 搜索条件
const searchParams = ref<API.PictureQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend'
})

const onPageChange = (page: number, pageSize: number) => {
  if (activeResourceType.value === RESOURCE_TYPE.DOCUMENT) {
    documentSearchParams.value.current = page
    documentSearchParams.value.pageSize = pageSize
    fetchDocumentData()
    return
  }
  if (activeResourceType.value === RESOURCE_TYPE.VIDEO) {
    videoSearchParams.value.current = page
    videoSearchParams.value.pageSize = pageSize
    fetchVideoData()
    return
  }
  searchParams.value.current = page
  searchParams.value.pageSize = pageSize
  fetchData()
}

/**
 * 按颜色搜索
 */
const onColorChange = async (color: string) => {
  const res = await searchPictureByColor({
    picColor: color,
    spaceId: props.id
  })
  if (res.data.code === 0 && res.data.data) {
    const data = res.data.data ?? []
    dataList.value = data
    total.value = data.length
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
}

// 获取数据
const fetchData = async () => {
  loading.value = true
  const params = {
    ...searchParams.value,
    spaceId: props.id,
  }
  const res = await getPictureVoList(params)
  if (res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
  loading.value = false
}

const fetchDocumentData = async () => {
  loading.value = true
  const params: API.DocumentQueryRequest = {
    ...documentSearchParams.value,
    spaceId: props.id as unknown as number,
  }
  const res = await getDocumentVoList(params)
  if (res.data.code === 0 && res.data.data) {
    documentDataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取文档失败，' + res.data.message)
  }
  loading.value = false
}

const fetchVideoData = async () => {
  loading.value = true
  const params: API.VideoQueryRequest = {
    ...videoSearchParams.value,
    spaceId: props.id as unknown as number,
  }
  const res = await getVideoVoList(params)
  if (res.data.code === 0 && res.data.data) {
    videoDataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取视频失败，' + res.data.message)
  }
  loading.value = false
}

const onResourceTypeChange = (key: string) => {
  searchParams.value.current = 1
  documentSearchParams.value.current = 1
  videoSearchParams.value.current = 1
  if (key === RESOURCE_TYPE.DOCUMENT) {
    fetchDocumentData()
  } else if (key === RESOURCE_TYPE.VIDEO) {
    fetchVideoData()
  } else {
    fetchData()
  }
}

const onDocumentSearch = (params: API.DocumentQueryRequest) => {
  documentSearchParams.value = {
    ...documentSearchParams.value,
    ...params,
    current: 1,
  }
  fetchDocumentData()
}

const onVideoSearch = (params: API.VideoQueryRequest) => {
  videoSearchParams.value = {
    ...videoSearchParams.value,
    ...params,
    current: 1,
  }
  fetchVideoData()
}
// 搜索
const onSearch = (newSearchParams: API.PictureQueryRequest) => {
  searchParams.value = {
    ...searchParams.value,
    ...newSearchParams,
    current: 1 // 搜索时重置到第一页
  }
  fetchData()
}
// ===================================== 批量编辑 =================================
// 编辑弹窗引用
const batchEditPictureModalRef = ref()

// 批量编辑成功后，刷新数据
const onBatchEditPictureSuccess = () => {
  fetchData()
}
// 打开批量编辑弹窗
const doBatchEdit = () => {
  if (batchEditPictureModalRef.value) {
    batchEditPictureModalRef.value.openModal()
  }
}

const pendingCount = ref(0)

const fetchPendingWorkflowCount = async () => {
  try {
    const res = await listWorkflowInstances({
      current: 1,
      pageSize: 1,
      status: 'pending',
      spaceId: props.id as unknown as number,
    })
    if (res.data.code === 0 && res.data.data) {
      pendingCount.value = res.data.data.total ?? 0
    }
  } catch {
    // ignore silently
  }
}

const showComingSoon = (name: string) => {
  message.info(`${name}待开发`)
}
// 切换空间时（id发生变化），应该重新获取空间信息和图片列表。可以使用 watch 来监听空间 id 变量实现
watch(
  () => props.id,
  (newSpaceId) => {
    fetchSpaceDetail()
    fetchData()
    fetchPendingWorkflowCount()
  }
)

// ===================================== 批量编辑 =================================
// 页面加载时请求一次
onMounted(() => {
  fetchData()
  fetchSpaceDetail()
  fetchPendingWorkflowCount()
})
</script>
<style scoped>
#spaceDetailPage {
  padding-bottom: 44px;
}

.space-hero,
.collab-strip,
.search-card,
.space-pagination {
  border-radius: 32px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

.space-hero:hover,
.collab-strip:hover,
.search-card:hover,
.space-pagination:hover {
  transform: translateY(-4px);
  border-color: rgba(255, 255, 255, 0.9);
  box-shadow: var(--az-shadow-float);
}

.space-hero {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: 24px;
  padding: 34px;
}

.space-main h1 {
  margin: 18px 0 12px;
  color: var(--az-text-primary);
  font-size: clamp(34px, 4vw, 58px);
  line-height: 1.05;
  letter-spacing: -0.06em;
}

.space-main p {
  max-width: 640px;
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.space-actions {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 24px;
}

.space-stats {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
  align-items: center;
}

.space-stats .ant-progress {
  justify-self: end;
  grid-column: span 2;
}

.stat-card {
  min-height: 112px;
  padding: 18px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 24px;
  background: rgba(255, 255, 255, 0.46);
}

.stat-card span,
.stat-card small {
  display: block;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.stat-card strong {
  display: block;
  margin-top: 8px;
  color: var(--az-text-primary);
  font-size: 28px;
}

.collab-strip {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  margin: 18px 0;
  padding: 14px 18px;
}

.future-chip {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.48);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.future-chip:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-2px);
}

.search-card {
  padding: 20px;
  margin-bottom: 24px;
}

.color-search {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 14px;
  color: var(--az-text-secondary);
}

.space-toolbar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 18px;
}

.space-toolbar p {
  margin: 8px 0 0;
}

.space-pagination {
  display: flex;
  justify-content: center;
  align-items: center;
  gap: 14px;
  margin-top: 24px;
  padding: 14px 18px;
}

.space-pagination :deep(.ant-pagination) {
  display: flex;
  align-items: center;
  justify-content: center;
}

.page-jump-btn {
  min-height: 34px;
  padding: 0 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.page-jump-btn:not(:disabled):hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-2px);
}

.page-jump-btn:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

@media (max-width: 960px) {
  .space-hero {
    grid-template-columns: 1fr;
  }

  .space-stats .ant-progress {
    justify-self: start;
  }
}
</style>

<!--

父组件 SpaceDetailPage
├── batchEditPictureModalRef (ref引用)
│   └── 指向 → 子组件 EditBatchPictureModal 实例
│
├── 传递给子组件的 Props:
│   ├── spaceId: id (当前空间ID)
│   ├── pictureList: dataList (当前页图片列表)
│   └── onSuccess: onBatchEditPictureSuccess (回调函数)
│
└── 调用链:
    用户点击 → doBatchEdit()
              → batchEditPictureModalRef.value.openModal()
              → 子组件 visible = true
              → 弹窗显示
              → 用户提交表单
              → handleSubmit()
              → editPictureByBatch API
              → 成功则调用 props.onSuccess()
              → 回到父组件 onBatchEditPictureSuccess()
              → fetchData() 刷新数据
              → closeModal() 关闭弹窗
ref 引用机制：父组件通过 ref 获取子组件实例
defineExpose：Vue 3 Composition API 中显式暴露方法
Props 传递：父传子通过 props（spaceId、pictureList、onSuccess）
回调函数：子传父通过调用 props 中的函数
响应式更新：visible 变化自动触发弹窗显示/隐藏
-->
