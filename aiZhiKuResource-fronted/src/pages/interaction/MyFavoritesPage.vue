<template>
  <div id="myFavoritesPage" class="az-page">
    <section class="page-heading az-glass">
      <div class="heading-left">
        <h2>我的收藏</h2>
        <p class="heading-desc">管理你收藏的所有资源</p>
      </div>
      <div class="heading-stat">
        <span class="stat-number">{{ total }}</span>
        <span class="stat-label">条记录</span>
      </div>
    </section>

    <!-- Tab 切换：全部收藏 / 收藏夹 -->
    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange" class="main-tabs">
      <!-- ===== 全部收藏 Tab ===== -->
      <a-tab-pane key="all" tab="全部收藏">
        <section class="filter-bar az-glass">
          <a-form layout="inline" :model="searchParams" @finish="doSearch">
            <a-form-item label="资源类型">
              <a-select
                v-model:value="searchParams.targetType"
                placeholder="全部类型"
                allow-clear
                style="min-width: 140px"
                @change="doSearch"
              >
                <a-select-option value="picture">图片</a-select-option>
                <a-select-option value="document">文档</a-select-option>
                <a-select-option value="video">视频</a-select-option>
              </a-select>
            </a-form-item>
            <a-form-item label="关键词">
              <a-input
                v-model:value="searchParams.searchText"
                placeholder="搜索资源名称"
                allow-clear
                style="width: 200px"
              />
            </a-form-item>
            <a-form-item>
              <a-button type="primary" html-type="submit">搜索</a-button>
            </a-form-item>
          </a-form>
        </section>

        <section class="list-container">
          <a-spin :spinning="loading" tip="加载中...">
            <div v-if="dataList.length" class="favorite-grid">
              <div
                v-for="item in dataList"
                :key="item.id"
                class="favorite-card az-glass az-card-hover"
                @click="goToResource(item)"
              >
                <div class="card-cover">
                  <a-image
                    v-if="item.targetThumbnail"
                    :src="item.targetThumbnail"
                    :preview="false"
                    :fallback="fallbackImg"
                  />
                  <div v-else class="cover-placeholder">
                    <FileImageOutlined />
                  </div>
                  <span class="type-badge">{{ targetTypeMap[item.targetType || ''] || item.targetType }}</span>
                  <span v-if="item.folderId" class="folder-badge">
                    <FolderOutlined />
                    {{ getFolderName(item.folderId) }}
                  </span>
                </div>
                <div class="card-info">
                  <h4 class="card-title">{{ item.targetTitle || '未命名资源' }}</h4>
                  <span class="card-time">{{ formatTime(item.createTime) }}</span>
                </div>
              </div>
            </div>
            <a-empty v-else description="暂无收藏记录" />
          </a-spin>

          <div class="pagination-wrapper" v-if="total > 0">
            <a-pagination
              v-model:current="searchParams.current"
              v-model:pageSize="searchParams.pageSize"
              :total="total"
              :show-size-changer="true"
              :show-total="(t: number) => `共 ${t} 条`"
              @change="fetchAllFavorites"
            />
          </div>
        </section>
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
              <div class="folder-card az-glass folder-card-add" @click="openCreateModal">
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
          <section class="folder-detail-header az-glass">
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

          <section class="filter-bar az-glass">
            <a-form layout="inline" :model="folderSearchParams" @finish="doFolderSearch">
              <a-form-item label="资源类型">
                <a-select
                  v-model:value="folderSearchParams.targetType"
                  placeholder="全部类型"
                  allow-clear
                  style="min-width: 140px"
                  @change="doFolderSearch"
                >
                  <a-select-option value="picture">图片</a-select-option>
                  <a-select-option value="document">文档</a-select-option>
                  <a-select-option value="video">视频</a-select-option>
                </a-select>
              </a-form-item>
              <a-form-item label="关键词">
                <a-input
                  v-model:value="folderSearchParams.searchText"
                  placeholder="搜索资源名称"
                  allow-clear
                  style="width: 200px"
                />
              </a-form-item>
              <a-form-item>
                <a-button type="primary" html-type="submit">搜索</a-button>
              </a-form-item>
            </a-form>
          </section>

          <section class="list-container">
            <a-spin :spinning="folderLoading" tip="加载中...">
              <div v-if="folderDataList.length" class="favorite-grid">
                <div
                  v-for="item in folderDataList"
                  :key="item.id"
                  class="favorite-card az-glass az-card-hover"
                  @click="goToResource(item)"
                >
                  <div class="card-cover">
                    <a-image
                      v-if="item.targetThumbnail"
                      :src="item.targetThumbnail"
                      :preview="false"
                      :fallback="fallbackImg"
                    />
                    <div v-else class="cover-placeholder">
                      <FileImageOutlined />
                    </div>
                    <span class="type-badge">{{ targetTypeMap[item.targetType || ''] || item.targetType }}</span>
                  </div>
                  <div class="card-info">
                    <h4 class="card-title">{{ item.targetTitle || '未命名资源' }}</h4>
                    <span class="card-time">{{ formatTime(item.createTime) }}</span>
                  </div>
                </div>
              </div>
              <a-empty v-else description="该收藏夹暂无资源" />
            </a-spin>

            <div class="pagination-wrapper" v-if="folderTotal > 0">
              <a-pagination
                v-model:current="folderSearchParams.current"
                v-model:pageSize="folderSearchParams.pageSize"
                :total="folderTotal"
                :show-size-changer="true"
                :show-total="(t: number) => `共 ${t} 条`"
                @change="fetchFolderData"
              />
            </div>
          </section>
        </template>
      </a-tab-pane>
    </a-tabs>

    <!-- 收藏夹管理弹窗 -->
    <a-modal
      v-model:open="showFolderModal"
      title="管理收藏夹"
      :footer="null"
      width="520px"
    >
      <div class="folder-manage">
        <div class="folder-create">
          <a-input
            v-model:value="newFolderName"
            placeholder="新建收藏夹名称"
            style="flex: 1"
            @press-enter="handleCreateFolder"
          />
          <a-button type="primary" :disabled="!newFolderName.trim()" @click="handleCreateFolder">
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
      @ok="handleCreateFolder"
      ok-text="创建"
      cancel-text="取消"
      :ok-button-props="{ disabled: !createForm.name.trim() }"
    >
      <a-form layout="vertical">
        <a-form-item label="名称" required>
          <a-input v-model:value="createForm.name" placeholder="收藏夹名称" :maxlength="128" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea v-model:value="createForm.description" placeholder="收藏夹描述（可选）" :rows="3" :maxlength="512" />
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
      @ok="handleUpdateFolder"
      ok-text="保存"
      cancel-text="取消"
    >
      <a-form layout="vertical">
        <a-form-item label="名称" required>
          <a-input v-model:value="editForm.name" placeholder="收藏夹名称" :maxlength="128" />
        </a-form-item>
        <a-form-item label="描述">
          <a-textarea v-model:value="editForm.description" placeholder="收藏夹描述" :rows="3" :maxlength="512" />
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
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  FileImageOutlined,
  FolderOutlined,
  LeftOutlined,
  PlusOutlined,
} from '@ant-design/icons-vue'
import { getMyFavorites } from '@/api/resourceInteractionController'
import {
  listFolders,
  addFolder,
  updateFolder,
  deleteFolder,
} from '@/api/favoriteFolderController'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const router = useRouter()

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

const fallbackImg = 'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj48cmVjdCB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgZmlsbD0iI2Y1ZjVmNSIvPjx0ZXh0IHg9IjUwJSIgeT0iNTAlIiBkb21pbmFudC1iYXNlbGluZT0ibWlkZGxlIiB0ZXh0LWFuY2hvcj0ibWlkZGxlIiBmaWxsPSIjY2NjIiBmb250LXNpemU9IjE0Ij5ubyBpbWFnZTwvdGV4dD48L3N2Zz4='

const targetTypeMap: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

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
    currentFolder.value = null
    fetchFolders()
  }
}

// ===== 全部收藏 =====
const fetchAllFavorites = async () => {
  loading.value = true
  try {
    const res = await getMyFavorites({ ...searchParams })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取收藏列表失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    loading.value = false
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
  folderSearchParams.folderId = folder.id
  folderSearchParams.current = 1
  folderSearchParams.targetType = undefined
  folderSearchParams.searchText = undefined
  fetchFolderData()
}

const backToFolderList = () => {
  currentFolder.value = null
  folderDataList.value = []
  folderTotal.value = 0
}

const fetchFolderData = async () => {
  folderLoading.value = true
  try {
    const res = await getMyFavorites({ ...folderSearchParams })
    if (res.data.code === 0 && res.data.data) {
      folderDataList.value = res.data.data.records ?? []
      folderTotal.value = res.data.data.total ?? 0
    } else {
      message.error('获取收藏列表失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    folderLoading.value = false
  }
}

const doFolderSearch = () => {
  folderSearchParams.current = 1
  fetchFolderData()
}

// ===== 资源跳转 =====
const goToResource = (item: API.MyFavoriteVO) => {
  if (item.targetType === 'picture' && item.targetId) {
    router.push(`/picture/${item.targetId}`)
  }
}

// ===== 收藏夹管理 =====
const openCreateModal = () => {
  createForm.name = ''
  createForm.description = ''
  createForm.coverImage = ''
  createForm.isPrivate = 1
  showCreateModal.value = true
}

const handleCreateFolder = async () => {
  const name = createForm.name.trim()
  if (!name) return
  try {
    const res = await addFolder({
      name: createForm.name,
      description: createForm.description || undefined,
      coverImage: createForm.coverImage || undefined,
      isPrivate: createForm.isPrivate,
    })
    if (res.data.code === 0) {
      message.success('收藏夹创建成功')
      showCreateModal.value = false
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

<style scoped>
#myFavoritesPage {
  padding-bottom: 44px;
}

.page-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 18px;
  padding: 22px 24px;
  border-radius: var(--az-radius-xl);
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease;
}

.page-heading:hover {
  transform: translateY(-4px);
  box-shadow: var(--az-shadow-float);
}

.heading-left h2 {
  margin: 0;
  color: var(--az-text-primary);
  font-size: 26px;
  font-weight: 800;
  letter-spacing: -0.03em;
}

.heading-desc {
  margin: 6px 0 0;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.heading-stat {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.stat-number {
  font-size: 36px;
  font-weight: 800;
  color: var(--az-accent-strong);
  letter-spacing: -0.04em;
}

.stat-label {
  font-size: 13px;
  color: var(--az-text-tertiary);
}

/* ===== Tabs ===== */
.main-tabs {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}

/* ===== 收藏夹网格 ===== */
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
  height: 120px;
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
  margin-bottom: 18px;
  padding: 18px 22px;
  border-radius: var(--az-radius-xl);
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease;
}

.folder-detail-header:hover {
  transform: translateY(-4px);
  box-shadow: var(--az-shadow-float);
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
.filter-bar {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
}

/* ===== 资源列表 ===== */
.list-container {
  min-height: 200px;
}

.favorite-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}

.favorite-card {
  border-radius: var(--az-radius-lg);
  overflow: hidden;
  cursor: pointer;
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease,
    border-color var(--az-duration-base) ease;
}

.favorite-card:hover {
  transform: translateY(-6px);
  box-shadow: var(--az-shadow-float);
  border-color: rgba(255, 255, 255, 0.86);
}

.card-cover {
  position: relative;
  width: 100%;
  height: 160px;
  overflow: hidden;
  background: rgba(255, 255, 255, 0.4);
}

.card-cover :deep(.ant-image) {
  width: 100%;
  height: 100%;
}

.card-cover :deep(.ant-image img) {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.cover-placeholder {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 36px;
  color: var(--az-text-tertiary);
  background: rgba(255, 255, 255, 0.3);
}

.type-badge {
  position: absolute;
  top: 10px;
  right: 10px;
  padding: 2px 10px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  font-weight: 600;
  color: var(--az-accent-strong);
  background: rgba(255, 255, 255, 0.85);
  backdrop-filter: blur(8px);
  border: 1px solid var(--az-border-subtle);
}

.folder-badge {
  position: absolute;
  bottom: 10px;
  left: 10px;
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 10px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.85);
  backdrop-filter: blur(8px);
  border: 1px solid var(--az-border-subtle);
}

.card-info {
  padding: 14px 16px;
}

.card-title {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-time {
  display: block;
  margin-top: 6px;
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.pagination-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 24px;
  padding: 16px;
}

/* ===== 收藏夹管理弹窗 ===== */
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

@media (max-width: 640px) {
  .folder-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 12px;
  }

  .favorite-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 12px;
  }

  .page-heading {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }

  .filter-bar :deep(.ant-form) {
    flex-direction: column;
  }

  .filter-bar :deep(.ant-form-item) {
    width: 100%;
  }

  .filter-bar :deep(.ant-select),
  .filter-bar :deep(.ant-input) {
    width: 100% !important;
  }
}
</style>
