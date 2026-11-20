<template>
  <div id="myFavoritesPage" class="az-page account-records">
    <header class="records-heading">
      <h1>我的收藏</h1>
      <span v-if="activeTab === 'all'" class="records-count">{{ total }} 条</span>
    </header>

    <!-- Tab 切换：全部收藏 / 收藏夹 -->
    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange" class="records-tabs">
      <!-- ===== 全部收藏 Tab ===== -->
      <a-tab-pane key="all" tab="全部收藏">
        <div class="records-filters">
          <a-select
            v-model:value="searchParams.targetType"
            aria-label="资源类型"
            placeholder="全部类型"
            allow-clear
            :options="RESOURCE_TYPE_OPTIONS"
            @change="doSearch"
          />
          <a-input-search
            v-model:value="searchParams.searchText"
            aria-label="搜索资源名称"
            placeholder="搜索资源名称"
            enter-button="搜索"
            allow-clear
            @search="doSearch"
          />
        </div>
        <ResourceListLayout :items="dataList" :loading="loading" empty-description="暂无收藏记录" waterfall>
          <template #default="{ item }">
            <InteractionResourceCard :item="item" :folder-name="getFolderName(item.folderId)" />
          </template>
        </ResourceListLayout>
        <a-pagination
          v-if="total > 0"
          v-model:current="searchParams.current"
          v-model:page-size="searchParams.pageSize"
          :total="total"
          class="records-pagination"
          show-size-changer
          @change="fetchAllFavorites"
        />
      </a-tab-pane>

      <!-- ===== 收藏夹 Tab ===== -->
      <a-tab-pane key="folder" tab="收藏夹">
        <!-- 未选中收藏夹：展示收藏夹列表 -->
        <template v-if="!currentFolder">
          <section class="folder-section">
            <div class="folder-section-header">
              <span class="folder-section-title">我的收藏夹</span>
              <a-button type="primary" size="small" @click="showFolderModal = true">
                管理收藏夹
              </a-button>
            </div>

            <div class="folder-grid">
              <!-- + 新建收藏夹卡片 -->
              <div class="folder-card az-glass folder-card-add" role="button" tabindex="0" @keydown.enter.self="openCreateModal" @keydown.space.self.prevent="openCreateModal" @click="openCreateModal">
                <div class="folder-card-cover folder-add-cover">
                  <PlusOutlined />
                </div>
                <div class="folder-card-info">
                  <h4>新建收藏夹</h4>
                </div>
              </div>
              <div
                v-for="f in folderList"
                :key="f.id"
                class="folder-card az-glass az-card-hover"
                role="button"
                tabindex="0"
                @keydown.enter.self="enterFolder(f)"
                @keydown.space.self.prevent="enterFolder(f)"
                @click="enterFolder(f)"
              >
                <div class="folder-card-cover">
                  <img v-if="f.coverImage" :src="f.coverImage" alt="" />
                  <div v-else class="folder-card-icon">
                    <FolderOutlined />
                  </div>
                  <a-tag v-if="f.isDefault" class="default-tag" color="blue" :bordered="false">默认</a-tag>
                </div>
                <div class="folder-card-info">
                  <h4>{{ f.name }}</h4>
                  <span>{{ f.resourceCount || 0 }} 条资源</span>
                </div>
              </div>
            </div>
            <a-empty v-if="!folderList.length" description="暂无收藏夹，点击 + 创建" />
          </section>
        </template>

        <!-- 选中收藏夹：展示收藏夹内资源 -->
        <template v-else>
          <section class="folder-detail-header">
            <div class="detail-header-left">
              <button class="back-btn" @click="backToFolderList">
                <LeftOutlined />
                返回
              </button>
              <div class="detail-header-info">
                <h3>
                  {{ currentFolder.name }}
                  <a-tag v-if="currentFolder.isDefault" color="blue" :bordered="false" style="margin-left: 6px">默认</a-tag>
                </h3>
                <span v-if="currentFolder.description" class="detail-desc">{{ currentFolder.description }}</span>
              </div>
            </div>
            <div class="detail-header-right">
              <span class="detail-count">{{ folderTotal }} 条资源</span>
            </div>
          </section>

          <div class="records-filters">
            <a-select
              v-model:value="folderSearchParams.targetType"
              aria-label="资源类型"
              placeholder="全部类型"
              allow-clear
              :options="RESOURCE_TYPE_OPTIONS"
              @change="doFolderSearch"
            />
            <a-input-search
              v-model:value="folderSearchParams.searchText"
              aria-label="搜索资源名称"
              placeholder="搜索资源名称"
              enter-button="搜索"
              allow-clear
              @search="doFolderSearch"
            />
          </div>
          <ResourceListLayout :items="folderDataList" :loading="folderLoading" empty-description="该收藏夹暂无资源" waterfall>
            <template #default="{ item }">
              <InteractionResourceCard :item="item" />
            </template>
          </ResourceListLayout>
          <a-pagination
            v-if="folderTotal > 0"
            v-model:current="folderSearchParams.current"
            v-model:page-size="folderSearchParams.pageSize"
            :total="folderTotal"
            class="records-pagination"
            show-size-changer
            @change="fetchFolderData"
          />
        </template>
      </a-tab-pane>
    </a-tabs>

    <!-- 收藏夹管理弹窗 -->
    <a-modal
      v-model:open="showFolderModal"
      title="管理收藏夹"
      :footer="null"
      :width="440"
    >
      <div class="folder-manage">
        <div class="folder-create">
          <a-input
            v-model:value="newFolderName"
            placeholder="新建收藏夹名称"
            style="flex: 1"
            @press-enter="handleQuickCreate"
          />
          <a-button type="primary" :disabled="!newFolderName.trim()" @click="handleQuickCreate">
            新建
          </a-button>
        </div>
        <a-divider style="margin: 12px 0" />
        <div class="folder-list-manage">
          <div v-for="f in folderList" :key="f.id" class="folder-manage-item">
            <div class="folder-item-info">
              <FolderOutlined />
              <span>{{ f.name }}</span>
              <a-tag v-if="f.isDefault" color="blue" :bordered="false">默认</a-tag>
              <span class="folder-item-count">{{ f.resourceCount || 0 }} 条</span>
            </div>
            <div class="folder-item-actions">
              <a-button type="link" size="small" @click="handleEditFolder(f)">编辑</a-button>
              <a-popconfirm
                v-if="!f.isDefault"
                title="删除收藏夹后，其中的资源将移至默认收藏夹，确定删除吗？"
                ok-text="确定"
                cancel-text="取消"
                @confirm="handleDeleteFolder(f.id!)"
              >
                <a-button type="link" danger size="small">删除</a-button>
              </a-popconfirm>
            </div>
          </div>
          <a-empty v-if="!folderList.length" description="暂无收藏夹" :image-style="{ height: '40px' }" />
        </div>
      </div>
    </a-modal>

    <!-- 新建收藏夹弹窗 -->
    <a-modal
      v-model:open="showCreateModal"
      title="新建收藏夹"
      :width="440"
      @ok="handleCreateFolder()"
      ok-text="创建"
      cancel-text="取消"
      :ok-button-props="{ disabled: !createForm.name.trim() }"
    >
      <a-form layout="vertical" class="folder-form">
        <a-form-item label="名称" required>
          <a-input v-model:value="createForm.name" placeholder="收藏夹名称" :maxlength="128" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea v-model:value="createForm.description" placeholder="收藏夹描述（可选）" :rows="2" :maxlength="512" />
        </a-form-item>
        <a-form-item label="封面图">
          <a-input v-model:value="createForm.coverImage" placeholder="封面图 URL（可选）" />
        </a-form-item>
        <a-form-item label="可见性">
          <a-radio-group v-model:value="createForm.isPrivate">
            <a-radio :value="0">公开</a-radio>
            <a-radio :value="1">私有</a-radio>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>

    <!-- 编辑收藏夹弹窗 -->
    <a-modal
      v-model:open="showEditModal"
      title="编辑收藏夹"
      :width="440"
      @ok="handleUpdateFolder"
      ok-text="保存"
      cancel-text="取消"
    >
      <a-form layout="vertical" class="folder-form">
        <a-form-item label="名称" required>
          <a-input v-model:value="editForm.name" placeholder="收藏夹名称" :maxlength="128" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea v-model:value="editForm.description" placeholder="收藏夹描述" :rows="2" :maxlength="512" />
        </a-form-item>
        <a-form-item label="封面图">
          <a-input v-model:value="editForm.coverImage" placeholder="封面图 URL" />
        </a-form-item>
        <a-form-item label="可见性">
          <a-radio-group v-model:value="editForm.isPrivate">
            <a-radio :value="0">公开</a-radio>
            <a-radio :value="1">私有</a-radio>
          </a-radio-group>
        </a-form-item>
      </a-form>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import {
  FolderOutlined,
  LeftOutlined,
  PlusOutlined,
} from '@ant-design/icons-vue'
import { getMyFavorites } from '@/api/resourceInteractionController'
import ResourceListLayout from '@/components/resource/ResourceListLayout.vue'
import InteractionResourceCard from '@/components/resource/InteractionResourceCard.vue'
import { RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
import {
  listFolders,
  addFolder,
  updateFolder,
  deleteFolder,
} from '@/api/favoriteFolderController'
// ===== Tab 状态 =====
const activeTab = ref<'all' | 'folder'>('all')

// ===== 全部收藏 =====
const loading = ref(false)
const dataList = ref<API.MyFavoriteVO[]>([])
const total = ref(0)
const searchParams = reactive<API.MyFavoriteQueryRequest>({
  current: 1,
  pageSize: 12,
  targetType: undefined,
  folderId: undefined,
  searchText: undefined,
})

// ===== 收藏夹 =====
const folderList = ref<API.FavoriteFolderVO[]>([])
const currentFolder = ref<API.FavoriteFolderVO | null>(null)
const folderLoading = ref(false)
const folderDataList = ref<API.MyFavoriteVO[]>([])
const folderTotal = ref(0)
const folderSearchParams = reactive<API.MyFavoriteQueryRequest>({
  current: 1,
  pageSize: 12,
  targetType: undefined,
  folderId: undefined,
  searchText: undefined,
})

// ===== 收藏夹管理 =====
const showFolderModal = ref(false)
const showCreateModal = ref(false)
const showEditModal = ref(false)
const newFolderName = ref('')
const createForm = reactive<{ name: string; description: string; coverImage: string; isPrivate: number }>({
  name: '',
  description: '',
  coverImage: '',
  isPrivate: 1,
})
const editForm = reactive<{ id?: number; name: string; description: string; coverImage: string; isPrivate: number }>({
  name: '',
  description: '',
  coverImage: '',
  isPrivate: 1,
})

const getFolderName = (folderId?: number) => {
  if (!folderId) return ''
  return folderList.value.find((f) => f.id === folderId)?.name || ''
}

// ===== Tab 切换 =====
const handleTabChange = (key: string) => {
  if (key === 'all') {
    searchParams.current = 1
    searchParams.targetType = undefined
    searchParams.searchText = undefined
    fetchAllFavorites()
  } else {
    backToFolderList()
    fetchFolders()
  }
}

// ===== 全部收藏 =====
let latestRequest = 0
const fetchAllFavorites = async () => {
  const request = ++latestRequest
  loading.value = true
  try {
    const res = await getMyFavorites({ ...searchParams })
    if (request !== latestRequest) return
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取收藏列表失败，' + res.data.message)
    }
  } catch (e: any) {
    if (request !== latestRequest) return
    message.error('请求失败：' + e.message)
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

const doSearch = () => {
  searchParams.current = 1
  fetchAllFavorites()
}

// ===== 收藏夹列表 =====
const fetchFolders = async () => {
  try {
    const res = await listFolders()
    if (res.data.code === 0 && res.data.data) {
      folderList.value = res.data.data ?? []
    }
  } catch {
    // ignore
  }
}

// ===== 收藏夹详情 =====
const enterFolder = (folder: API.FavoriteFolderVO) => {
  currentFolder.value = folder
  folderDataList.value = []
  folderTotal.value = 0
  folderSearchParams.folderId = folder.id
  folderSearchParams.current = 1
  folderSearchParams.targetType = undefined
  folderSearchParams.searchText = undefined
  fetchFolderData()
}

const backToFolderList = () => {
  latestFolderRequest++
  folderLoading.value = false
  currentFolder.value = null
  folderDataList.value = []
  folderTotal.value = 0
}

let latestFolderRequest = 0
const fetchFolderData = async () => {
  const request = ++latestFolderRequest
  folderLoading.value = true
  try {
    const res = await getMyFavorites({ ...folderSearchParams })
    if (request !== latestFolderRequest) return
    if (res.data.code === 0 && res.data.data) {
      folderDataList.value = res.data.data.records ?? []
      folderTotal.value = res.data.data.total ?? 0
    } else {
      message.error('获取收藏列表失败，' + res.data.message)
    }
  } catch (e: any) {
    if (request !== latestFolderRequest) return
    message.error('请求失败：' + e.message)
  } finally {
    if (request === latestFolderRequest) folderLoading.value = false
  }
}

const doFolderSearch = () => {
  folderSearchParams.current = 1
  fetchFolderData()
}

// ===== 收藏夹管理 =====
const openCreateModal = () => {
  createForm.name = ''
  createForm.description = ''
  createForm.coverImage = ''
  createForm.isPrivate = 1
  showCreateModal.value = true
}

const handleQuickCreate = () => handleCreateFolder(true)

const handleCreateFolder = async (quick = false) => {
  const name = (quick ? newFolderName.value : createForm.name).trim()
  if (!name) return
  try {
    const res = await addFolder({
      name,
      description: quick ? undefined : createForm.description || undefined,
      coverImage: quick ? undefined : createForm.coverImage || undefined,
      isPrivate: quick ? 1 : createForm.isPrivate,
    })
    if (res.data.code === 0) {
      message.success('收藏夹创建成功')
      if (quick) newFolderName.value = ''
      else showCreateModal.value = false
      fetchFolders()
    } else {
      message.error('创建失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('创建失败：' + e.message)
  }
}

const handleEditFolder = (folder: API.FavoriteFolderVO) => {
  editForm.id = folder.id
  editForm.name = folder.name || ''
  editForm.description = folder.description || ''
  editForm.coverImage = folder.coverImage || ''
  editForm.isPrivate = folder.isPrivate ?? 1
  showEditModal.value = true
}

const handleUpdateFolder = async () => {
  if (!editForm.id || !editForm.name.trim()) return
  try {
    const res = await updateFolder({
      id: editForm.id,
      name: editForm.name,
      description: editForm.description || undefined,
      coverImage: editForm.coverImage || undefined,
      isPrivate: editForm.isPrivate,
    })
    if (res.data.code === 0) {
      message.success('收藏夹更新成功')
      showEditModal.value = false
      fetchFolders()
    } else {
      message.error('更新失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('更新失败：' + e.message)
  }
}

const handleDeleteFolder = async (folderId: number) => {
  try {
    const res = await deleteFolder({ id: folderId })
    if (res.data.code === 0) {
      message.success('收藏夹已删除')
      if (currentFolder.value?.id === folderId) {
        backToFolderList()
      }
      fetchFolders()
    } else {
      message.error('删除失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('删除失败：' + e.message)
  }
}

// ===== 初始化 =====
onMounted(() => {
  fetchAllFavorites()
  fetchFolders()
})
</script>

<style scoped src="@/styles/account-records.css"></style>

<style scoped>
.folder-section {
  padding-top: 8px;
}

.folder-section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.folder-section-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.folder-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(200px, 1fr));
  gap: 16px;
}

.folder-card {
  border-radius: var(--az-radius-lg);
  overflow: hidden;
  cursor: pointer;
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease,
    border-color var(--az-duration-base) ease;
}

.folder-card:hover {
  transform: translateY(-6px);
  box-shadow: var(--az-shadow-float);
  border-color: rgba(255, 255, 255, 0.86);
}

.folder-card-cover {
  position: relative;
  width: 100%;
  height: 84px;
  overflow: hidden;
  background: linear-gradient(135deg, rgba(127, 155, 138, 0.15), rgba(138, 168, 200, 0.12));
}

.folder-card-cover img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.folder-card-icon {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 36px;
  color: var(--az-accent-strong);
  opacity: 0.6;
}

/* + 新建收藏夹卡片 */
.folder-card-add {
  border: 2px dashed var(--az-border-subtle);
  background: rgba(255, 255, 255, 0.25);
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    border-color var(--az-duration-base) ease,
    background var(--az-duration-base) ease;
}

.folder-card-add:hover {
  transform: translateY(-6px);
  border-color: var(--az-accent-strong);
  background: rgba(255, 255, 255, 0.5);
}

.folder-add-cover {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 32px;
  color: var(--az-text-tertiary);
  background: transparent;
}

.folder-card-add:hover .folder-add-cover {
  color: var(--az-accent-strong);
}

.default-tag {
  position: absolute;
  top: 8px;
  right: 8px;
}

.folder-card-info {
  padding: 12px 14px;
}

.folder-card-info h4 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.folder-card-info span {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

/* ===== 收藏夹详情头部 ===== */
.folder-detail-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
  padding: 6px 0;
  gap: 8px;
}

.detail-header-left {
  display: flex;
  align-items: center;
  gap: 16px;
}

.back-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 14px;
  border-radius: var(--az-radius-pill);
  border: 1px solid var(--az-border-subtle);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  font-size: 13px;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.back-btn:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.72);
  transform: translateX(-2px);
}

.detail-header-info h3 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.detail-desc {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.detail-count {
  font-size: 14px;
  font-weight: 600;
  color: var(--az-accent-strong);
}

/* ===== 搜索筛选 ===== */
.folder-manage {
  padding: 4px 0;
}

.folder-create {
  display: flex;
  gap: 10px;
}

.folder-list-manage {
  max-height: 320px;
  overflow-y: auto;
}

.folder-manage-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 12px;
  transition: background 0.2s ease;
}

.folder-manage-item:hover {
  background: rgba(0, 0, 0, 0.02);
}

.folder-item-info {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--az-text-primary);
}

.folder-item-count {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.folder-item-actions {
  display: flex;
  gap: 4px;
}

.folder-form :deep(.ant-form-item) {
  margin-bottom: 10px;
}

.folder-form :deep(.ant-form-item-label) {
  padding-bottom: 3px;
}

@media (max-width: 640px) {
  .folder-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 10px;
  }

  .folder-manage-item {
    flex-wrap: wrap;
  }
}
</style>
