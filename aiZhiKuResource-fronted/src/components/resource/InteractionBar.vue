<template>
  <div class="interaction-bar">
    <button
      ref="likeBtnRef"
      type="button"
      class="action-btn like-action"
      :class="{ active: status.liked }"
      :disabled="likeBusy"
      :aria-pressed="!!status.liked"
      :aria-label="(status.liked ? '取消点赞' : '点赞') + ' ' + (status.likeCount ?? 0)"
      @click="handleLike"
    >
      <LoadingOutlined v-if="likeBusy" class="action-icon" aria-hidden="true" />
      <LikeFilled v-else-if="status.liked" class="action-icon" aria-hidden="true" />
      <LikeOutlined v-else class="action-icon" aria-hidden="true" />
      <strong class="action-value">{{ status.likeCount ?? 0 }}</strong>
      <span class="action-label" aria-hidden="true">{{ status.liked ? '取消点赞' : '点赞' }}</span>
    </button>
    <button
      v-if="likeAwaitingResult"
      type="button"
      class="action-btn utility-action pending-action"
      :disabled="likeBusy"
      aria-label="查询点赞结果"
      @click="handleQueryLikePending"
    >
      <SyncOutlined class="action-icon" aria-hidden="true" />
      <span class="action-label" aria-hidden="true">查询点赞结果</span>
    </button>
    <button
      ref="favBtnRef"
      type="button"
      class="action-btn favorite-action"
      :class="{ active: status.favorited }"
      :disabled="favoriteLoading"
      :aria-pressed="!!status.favorited"
      :aria-label="(status.favorited ? '取消收藏' : '收藏') + ' ' + (status.favoriteCount ?? 0)"
      @click="handleFavoriteClick"
    >
      <StarFilled v-if="status.favorited" class="action-icon" aria-hidden="true" />
      <StarOutlined v-else class="action-icon" aria-hidden="true" />
      <strong class="action-value">{{ status.favoriteCount ?? 0 }}</strong>
      <span class="action-label" aria-hidden="true">{{ status.favorited ? '取消收藏' : '收藏' }}</span>
    </button>
    <button
      type="button"
      class="action-btn comment-action"
      :class="{ active: commentsOpen }"
      :aria-expanded="commentsOpen"
      aria-label="打开评论"
      @click="emit('open-comments')"
    >
      <CommentOutlined class="action-icon" aria-hidden="true" />
      <span class="action-value">评论</span>
      <span class="action-label" aria-hidden="true">打开评论</span>
    </button>
    <button
      v-if="isAuthor"
      type="button"
      class="action-btn utility-action"
      aria-label="查看点赞用户"
      @click="openLikersModal"
    >
      <UserOutlined class="action-icon" aria-hidden="true" />
      <span class="action-label" aria-hidden="true">查看点赞用户</span>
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

    <!-- 点赞用户列表弹窗 -->
    <a-modal
      v-model:open="showLikersModal"
      title="点赞用户"
      :footer="null"
      width="400px"
    >
      <div class="likers-list">
        <div v-if="likersLoading" class="likers-loading">
          <a-spin />
        </div>
        <template v-else>
          <div v-for="item in likersList" :key="item.id" class="liker-item">
            <a-avatar :size="32" :src="item.userAvatar" />
            <span class="liker-name">{{ item.userName || '匿名用户' }}</span>
            <span class="liker-time">{{ item.createTime?.slice(0, 10) }}</span>
          </div>
          <a-empty v-if="!likersList.length" description="暂无点赞" :image-style="{ height: '32px' }" />
        </template>
        <div v-if="likersTotal > 10" class="likers-pagination">
          <a-pagination
            size="small"
            :current="likersCurrent"
            :total="likersTotal"
            :page-size="10"
            show-less-items
            @change="loadLikers"
          />
        </div>
      </div>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  CheckCircleFilled,
  CommentOutlined,
  FolderOutlined,
  InboxOutlined,
  LikeOutlined,
  LikeFilled,
  LoadingOutlined,
  StarOutlined,
  StarFilled,
  SyncOutlined,
  UserOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { getStatus, toggleLike, toggleFavorite, getLikers } from '@/api/resourceInteractionController'
import { listFolders, addFolder } from '@/api/favoriteFolderController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { useLikeCommand } from '@/utils/useLikeCommand'

const props = defineProps<{
  targetType: string
  targetId: number | string
  authorId?: number | string
  commentsOpen?: boolean
}>()

const emit = defineEmits<{ 'open-comments': [] }>()

// 后端将 Long 序列化为字符串，提交时保留原始 ID 精度。
const apiTargetId = computed(() => props.targetId as number)
const loginUserStore = useLoginUserStore()
const isAuthor = computed(() => {
  const uid = loginUserStore.loginUser.id
  return uid != null && props.authorId != null && String(uid) === String(props.authorId)
})
const likeBtnRef = ref<HTMLButtonElement>()
const favBtnRef = ref<HTMLButtonElement>()

// 花开绽放动效
const PETAL_COLORS = [
  'rgba(255,120,150,0.85)', 'rgba(255,160,180,0.8)', 'rgba(255,200,120,0.8)',
  'rgba(180,130,255,0.8)', 'rgba(120,200,255,0.75)', 'rgba(255,140,100,0.8)',
  'rgba(255,100,140,0.85)', 'rgba(200,160,255,0.8)', 'rgba(255,180,160,0.8)',
  'rgba(160,220,255,0.75)', 'rgba(255,130,170,0.8)', 'rgba(255,210,140,0.8)',
]
const triggerSparkle = (btn?: HTMLButtonElement) => {
  if (!btn || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
  btn.classList.remove('spark-active')
  void btn.offsetWidth
  btn.classList.add('spark-active')
  setTimeout(() => btn.classList.remove('spark-active'), 800)

  btn.style.position = 'relative'
  btn.style.overflow = 'visible'
  const cx = btn.offsetWidth / 2
  const cy = btn.offsetHeight / 2
  const petalCount = 12

  for (let i = 0; i < petalCount; i++) {
    const el = document.createElement('span')
    el.className = 'spark-petal'
    const angle = (360 / petalCount) * i
    el.style.setProperty('--angle', `${angle}deg`)
    el.style.left = `${cx}px`
    el.style.top = `${cy}px`
    el.style.background = PETAL_COLORS[i % PETAL_COLORS.length]
    btn.appendChild(el)
    setTimeout(() => el.remove(), 900)
  }
}

const status = reactive<API.InteractionStatusVO>({
  liked: false,
  favorited: false,
  likeCount: 0,
  favoriteCount: 0,
})

/** 统一提取异常文案，避免 catch 参数退化为 any */
const errorText = (error: unknown): string =>
  error instanceof Error ? error.message : String(error)

// Stage 4 新点赞协议：managed 资源走 命令 → pending → 回执轮询；
// managed=false（未接入新计数表）时回退下面的旧 toggleLike。
const {
  isManaged: likeManaged,
  canUseLegacy,
  isBusy: likeBusy,
  awaitingResult: likeAwaitingResult,
  initialize: initLikeCommand,
  submit: submitLikeCommand,
  queryPending: queryPendingLike,
} = useLikeCommand({
  targetType: () => props.targetType,
  targetId: () => props.targetId,
  userId: () => loginUserStore.loginUser.id,
  onSync: (snapshot) => {
    status.liked = snapshot.liked
    status.likeCount = snapshot.likeCount
  },
})

// 收藏夹相关
const showFolderModal = ref(false)
const folderList = ref<API.FavoriteFolderVO[]>([])
const selectedFolderId = ref<number | undefined>(undefined)
const newFolderName = ref('')
const favoriteLoading = ref(false)
const createLoading = ref(false)

// 点赞用户列表
const showLikersModal = ref(false)
const likersList = ref<API.LikerVO[]>([])
const likersTotal = ref(0)
const likersLoading = ref(false)
const likersCurrent = ref(1)

const loadLikers = async (page = 1) => {
  likersLoading.value = true
  try {
    const res = await getLikers({
      targetType: props.targetType,
      targetId: apiTargetId.value,
      current: page,
      pageSize: 10,
    })
    if (res.data.code === 0 && res.data.data) {
      likersList.value = res.data.data.records ?? []
      likersTotal.value = res.data.data.total ?? 0
      likersCurrent.value = page
    }
  } catch {
    likersList.value = []
  } finally {
    likersLoading.value = false
  }
}

const openLikersModal = () => {
  if (!isAuthor.value) return
  showLikersModal.value = true
  loadLikers(1)
}

const fetchStatus = async () => {
  if (!loginUserStore.loginUser.id) return
  try {
    const res = await getStatus({ targetType: props.targetType, targetId: apiTargetId.value })
    if (res.data.code === 0 && res.data.data) {
      const data = res.data.data
      // 收藏状态只有旧接口提供
      status.favorited = data.favorited ?? false
      status.favoriteCount = Number(data.favoriteCount) || 0
      // 点赞字段以 /like/state 为准；initialize 返回前先用旧接口兜底
      if (!likeManaged.value) {
        status.liked = data.liked ?? false
        status.likeCount = Number(data.likeCount) || 0
      }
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
  // 命令结果待确认时保留原请求号，避免一次点击生成多条写命令。
  if (likeManaged.value) {
    if (likeBusy.value) {
      message.info('点赞结果确认中，请稍候')
      return
    }
    // 结果未知时点击 = 原请求重试，不产生新的 requestId
    if (!likeAwaitingResult.value) {
      triggerSparkle(likeBtnRef.value)
    }
    await submitLikeCommand()
    return
  }
  if (!canUseLegacy.value) {
    await initLikeCommand()
    if (!canUseLegacy.value) {
      message.info(likeManaged.value ? '点赞状态已恢复，请再次点击' : '暂时无法读取点赞状态')
      return
    }
  }
  // 仅在状态接口明确返回 managed=false 时回退旧协议。
  const prevLiked = status.liked
  const prevCount = status.likeCount ?? 0
  status.liked = !prevLiked
  status.likeCount = prevCount + (status.liked ? 1 : -1)
  triggerSparkle(likeBtnRef.value)
  try {
    const res = await toggleLike({ targetType: props.targetType, targetId: apiTargetId.value })
    if (res.data.code !== 0) {
      status.liked = prevLiked
      status.likeCount = prevCount
      message.error(res.data.message || '操作失败')
    }
  } catch (e) {
    status.liked = prevLiked
    status.likeCount = prevCount
    message.error('操作失败：' + errorText(e))
  }
}

const handleQueryLikePending = async () => {
  if (likeBusy.value) return
  await queryPendingLike()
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
  // 乐观更新
  const prevFavorited = status.favorited
  const prevCount = status.favoriteCount ?? 0
  status.favorited = !prevFavorited
  status.favoriteCount = prevCount + (status.favorited ? 1 : -1)
  triggerSparkle(favBtnRef.value)
  try {
    const res = await toggleFavorite({
      targetType: props.targetType,
      targetId: apiTargetId.value,
      folderId,
    })
    if (res.data.code === 0) {
      if (status.favorited) {
        message.success('收藏成功')
      } else {
        message.info('已取消收藏')
      }
    } else {
      status.favorited = prevFavorited
      status.favoriteCount = prevCount
      message.error(res.data.message || '操作失败')
    }
  } catch (e) {
    status.favorited = prevFavorited
    status.favoriteCount = prevCount
    message.error('操作失败：' + errorText(e))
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
  } catch (e) {
    message.error('创建失败：' + errorText(e))
  } finally {
    createLoading.value = false
  }
}

onMounted(() => {
  fetchStatus()
  // 读取 managed 判定，并恢复刷新前的 pending 命令
  initLikeCommand()
})

// 组件可能先于登录用户信息挂载；拿到用户 ID 后重新判定 managed
watch(
  () => loginUserStore.loginUser.id,
  (id, oldId) => {
    if (id && id !== oldId) {
      fetchStatus()
      initLikeCommand()
    }
  },
)
</script>

<style scoped>
.interaction-bar {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
}

.action-btn {
  position: relative;
  display: grid;
  justify-items: center;
  align-content: center;
  gap: 3px;
  width: 46px;
  min-height: 48px;
  padding: 4px 1px;
  border: 1px solid #d7e0d9;
  border-radius: 15px;
  background: #f9fbf8;
  color: #4b6256;
  cursor: pointer;
  transition: background-color 160ms, border-color 160ms, color 160ms;
}

.action-icon {
  font-size: 19px;
  transition: transform 180ms cubic-bezier(0.2, 0.75, 0.35, 1.35);
}

.action-btn:is(:hover, :focus-visible) {
  z-index: 1;
  border-color: #9db4a7;
  background: #eaf1eb;
  color: #254f3d;
}

.action-btn:is(:hover, :focus-visible) .action-icon {
  transform: translateY(-2px) scale(1.17);
}

.action-btn:focus-visible {
  outline: 2px solid #42715a;
  outline-offset: 2px;
}

.like-action.active {
  border-color: #e2aab5;
  background: #fff0f3;
  color: #a73551;
}

.favorite-action.active {
  border-color: #dfc78f;
  background: #fff6dd;
  color: #805c14;
}

.comment-action.active {
  border-color: #9db4a7;
  background: #dfece3;
  color: #254f3d;
}

.action-btn:disabled {
  opacity: 0.68;
  cursor: wait;
}

.action-value {
  width: 100%;
  overflow: hidden;
  color: inherit;
  font-size: 11px;
  font-weight: 650;
  line-height: 1.15;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.action-label {
  position: absolute;
  inset: 50% auto auto calc(100% + 7px);
  padding: 4px 7px;
  border-radius: 5px;
  background: #23362e;
  color: #fff;
  opacity: 0;
  font-size: 12px;
  font-weight: 500;
  pointer-events: none;
  white-space: nowrap;
  transform: translate(-4px, -50%);
  transition: opacity 140ms, transform 140ms;
}

.action-btn:is(:hover, :focus-visible) .action-label {
  opacity: 1;
  transform: translate(0, -50%);
}

.utility-action {
  width: 36px;
  min-height: 36px;
  border-radius: 11px;
}

.utility-action .action-icon {
  font-size: 15px;
}

.pending-action {
  border-style: dashed;
  color: #805c14;
}

.action-btn.spark-active .action-icon {
  animation: iconPop 400ms ease-out;
}

@keyframes iconPop {
  0%, 100% { transform: scale(1); }
  35% { transform: scale(1.28); }
}

@media (max-width: 620px) {
  .interaction-bar {
    flex-direction: row;
    flex-wrap: wrap;
    gap: 8px;
  }

  .action-btn {
    width: 40px;
    min-height: 40px;
    gap: 2px;
    border-radius: 11px;
  }

  .action-icon {
    font-size: 16px;
  }

  .action-label {
    display: none;
  }
}

@media (prefers-reduced-motion: reduce) {
  .action-btn,
  .action-icon,
  .action-label {
    transition: none;
  }

  .action-btn:is(:hover, :focus-visible) .action-icon {
    transform: none;
  }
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

.clickable-count {
  cursor: pointer;
  text-decoration: underline;
  text-underline-offset: 2px;
}

.clickable-count:hover {
  color: var(--az-accent-strong);
}

.likers-list {
  max-height: 360px;
  overflow-y: auto;
}

.likers-loading {
  display: flex;
  justify-content: center;
  padding: 24px 0;
}

.liker-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 0;
  border-bottom: 1px solid var(--az-border-subtle);
}

.liker-item:last-child {
  border-bottom: none;
}

.liker-name {
  flex: 1;
  font-size: 13px;
  color: var(--az-text-primary);
}

.liker-time {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.likers-pagination {
  display: flex;
  justify-content: center;
  margin-top: 12px;
}
</style>

<!-- 非 scoped：动态创建的花瓣元素需要全局选择器 -->
<style>
.spark-petal {
  position: absolute;
  width: 7px;
  height: 14px;
  border-radius: 50% 50% 50% 50% / 70% 70% 30% 30%;
  pointer-events: none;
  z-index: 10;
  transform-origin: 50% 100%;
  animation: petalBloom 0.8s cubic-bezier(0.22, 1, 0.36, 1) forwards;
}

@keyframes petalBloom {
  0% {
    transform: translate(-50%, -100%) rotate(var(--angle)) scale(0) translateY(0);
    opacity: 0;
  }
  25% {
    opacity: 1;
  }
  100% {
    transform: translate(-50%, -100%) rotate(var(--angle)) scale(1) translateY(-20px);
    opacity: 0;
  }
}
</style>
