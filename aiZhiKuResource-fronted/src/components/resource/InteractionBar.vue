<template>
  <section class="interaction-bar az-glass">
    <button
      class="action-btn"
      :class="{ active: status.liked }"
      @click="handleLike"
    >
      <LikeOutlined />
      <strong>{{ status.likeCount ?? 0 }}</strong>
    </button>
    <button
      class="action-btn"
      :class="{ active: status.favorited }"
      @click="handleFavoriteClick"
    >
      <StarOutlined />
      <strong>{{ status.favoriteCount ?? 0 }}</strong>
    </button>
    <button class="action-btn" @click="scrollToComments">
      <CommentOutlined />
      <strong>评论</strong>
    </button>
    <button class="action-btn" @click="handleShare">
      <ShareAltOutlined />
      <strong>分享</strong>
    </button>

    <!-- 收藏夹选择弹窗 -->
    <a-modal
      v-model:open="showFolderModal"
      title="收藏资源"
      @ok="confirmFavorite"
      @cancel="showFolderModal = false"
      ok-text="确认收藏"
      cancel-text="取消"
      :confirm-loading="favoriteLoading"
    >
      <div class="folder-select">
        <div class="folder-select-hint">
          选择收藏夹（不选择则收藏到默认收藏夹）
        </div>
        <div class="folder-list">
          <div
            v-for="f in folderList"
            :key="f.id"
            class="folder-option"
            :class="{ selected: selectedFolderId === f.id }"
            @click="selectedFolderId = f.id"
          >
            <div class="folder-option-icon">
              <FolderOutlined v-if="!f.isDefault" />
              <InboxOutlined v-else />
            </div>
            <div class="folder-option-info">
              <span class="folder-option-name">
                {{ f.name }}
                <a-tag v-if="f.isDefault" color="blue" :bordered="false" style="margin-left: 6px">默认</a-tag>
              </span>
              <span class="folder-option-count">{{ f.resourceCount || 0 }} 条资源</span>
            </div>
            <CheckCircleFilled v-if="selectedFolderId === f.id" class="folder-option-check" />
          </div>
          <a-empty v-if="!folderList.length" description="暂无收藏夹，将自动创建默认收藏夹" :image-style="{ height: '32px' }" />
        </div>

        <a-divider style="margin: 12px 0">
          <span style="font-size: 12px; color: var(--az-text-tertiary)">新建收藏夹</span>
        </a-divider>

        <div class="folder-create-row">
          <a-input
            v-model:value="newFolderName"
            placeholder="输入新收藏夹名称"
            allow-clear
            @press-enter="handleCreateAndSelect"
          />
          <a-button
            type="primary"
            :disabled="!newFolderName.trim()"
            :loading="createLoading"
            @click="handleCreateAndSelect"
          >
            新建并收藏
          </a-button>
        </div>
      </div>
    </a-modal>
  </section>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import {
  CheckCircleFilled,
  CommentOutlined,
  FolderOutlined,
  InboxOutlined,
  LikeOutlined,
  ShareAltOutlined,
  StarOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { getStatus, toggleLike, toggleFavorite } from '@/api/resourceInteractionController'
import { listFolders, addFolder } from '@/api/favoriteFolderController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

const props = defineProps<{
  targetType: string
  targetId: number
}>()

const loginUserStore = useLoginUserStore()

const status = reactive<API.InteractionStatusVO>({
  liked: false,
  favorited: false,
  likeCount: 0,
  favoriteCount: 0,
})

// 收藏夹相关
const showFolderModal = ref(false)
const folderList = ref<API.FavoriteFolderVO[]>([])
const selectedFolderId = ref<number | undefined>(undefined)
const newFolderName = ref('')
const favoriteLoading = ref(false)
const createLoading = ref(false)

const fetchStatus = async () => {
  if (!loginUserStore.loginUser.id) return
  try {
    const res = await getStatus({ targetType: props.targetType, targetId: props.targetId })
    if (res.data.code === 0 && res.data.data) {
      Object.assign(status, res.data.data)
    }
  } catch {
    // ignore
  }
}

const handleLike = async () => {
  if (!loginUserStore.loginUser.id) {
    message.warning('请先登录')
    return
  }
  try {
    const res = await toggleLike({ targetType: props.targetType, targetId: props.targetId })
    if (res.data.code === 0) {
      status.liked = !status.liked
      status.likeCount = (status.likeCount ?? 0) + (status.liked ? 1 : -1)
    } else {
      message.error(res.data.message || '操作失败')
    }
  } catch (e: any) {
    message.error('操作失败：' + e.message)
  }
}

// 点击收藏按钮
const handleFavoriteClick = async () => {
  if (!loginUserStore.loginUser.id) {
    message.warning('请先登录')
    return
  }
  // 如果已收藏，直接取消收藏
  if (status.favorited) {
    await doToggleFavorite()
    return
  }
  // 未收藏，弹出收藏夹选择弹窗
  await loadFolders()
  // 默认选中第一个（默认收藏夹）
  if (folderList.value.length > 0) {
    const defaultFolder = folderList.value.find((f) => f.isDefault)
    selectedFolderId.value = defaultFolder?.id || folderList.value[0].id
  }
  showFolderModal.value = true
}

// 加载收藏夹列表
const loadFolders = async () => {
  try {
    const res = await listFolders()
    if (res.data.code === 0 && res.data.data) {
      folderList.value = res.data.data ?? []
    }
  } catch {
    folderList.value = []
  }
}

// 确认收藏
const confirmFavorite = async () => {
  // selectedFolderId 为空时，后端 ensureFolder 会自动使用默认收藏夹
  await doToggleFavorite(selectedFolderId.value)
  showFolderModal.value = false
}

// 执行收藏/取消收藏
const doToggleFavorite = async (folderId?: number) => {
  favoriteLoading.value = true
  try {
    const res = await toggleFavorite({
      targetType: props.targetType,
      targetId: props.targetId,
      folderId,
    })
    if (res.data.code === 0) {
      status.favorited = !status.favorited
      status.favoriteCount = (status.favoriteCount ?? 0) + (status.favorited ? 1 : -1)
      if (status.favorited) {
        message.success('收藏成功')
      } else {
        message.info('已取消收藏')
      }
    } else {
      message.error(res.data.message || '操作失败')
    }
  } catch (e: any) {
    message.error('操作失败：' + e.message)
  } finally {
    favoriteLoading.value = false
  }
}

// 新建收藏夹并直接收藏
const handleCreateAndSelect = async () => {
  const name = newFolderName.value.trim()
  if (!name) return
  createLoading.value = true
  try {
    const res = await addFolder({ name })
    if (res.data.code === 0 && res.data.data) {
      message.success(`收藏夹「${name}」创建成功`)
      // 刷新收藏夹列表
      await loadFolders()
      // 选中新创建的收藏夹
      selectedFolderId.value = res.data.data.id
      newFolderName.value = ''
      // 直接执行收藏
      await doToggleFavorite(selectedFolderId.value)
      showFolderModal.value = false
    } else {
      message.error('创建失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('创建失败：' + e.message)
  } finally {
    createLoading.value = false
  }
}

const scrollToComments = () => {
  const commentSection = document.querySelector('.comment-section')
  if (commentSection) {
    commentSection.scrollIntoView({ behavior: 'smooth' })
  }
}

const handleShare = () => {
  if (navigator.clipboard) {
    navigator.clipboard.writeText(window.location.href)
    message.success('链接已复制到剪贴板')
  }
}

onMounted(() => {
  fetchStatus()
})
</script>

<style scoped>
.interaction-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0;
  background: transparent;
  border: none;
  box-shadow: none;
  backdrop-filter: none;
}

.action-btn {
  height: 36px;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 0 12px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.46);
  cursor: pointer;
  font-size: 13px;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.action-btn:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-1px);
}

.action-btn.active {
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.12);
  border-color: var(--az-accent);
}

.action-btn strong {
  font-size: 12px;
  font-weight: 500;
}

.action-btn.active strong {
  color: var(--az-accent-strong);
}

/* 收藏夹选择弹窗 */
.folder-select {
  padding: 4px 0;
}

.folder-select-hint {
  font-size: 13px;
  color: var(--az-text-secondary);
  margin-bottom: 12px;
}

.folder-list {
  max-height: 260px;
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.folder-option {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 12px;
  border: 1px solid var(--az-border-subtle);
  background: rgba(255, 255, 255, 0.45);
  cursor: pointer;
  transition: all 0.2s ease;
}

.folder-option:hover {
  background: rgba(255, 255, 255, 0.72);
  border-color: rgba(127, 155, 138, 0.3);
}

.folder-option.selected {
  background: rgba(127, 155, 138, 0.1);
  border-color: var(--az-accent-strong);
}

.folder-option-icon {
  width: 32px;
  height: 32px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  font-size: 16px;
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.12);
}

.folder-option-info {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.folder-option-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--az-text-primary);
}

.folder-option-count {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.folder-option-check {
  font-size: 18px;
  color: var(--az-accent-strong);
}

.folder-create-row {
  display: flex;
  gap: 10px;
}
</style>
