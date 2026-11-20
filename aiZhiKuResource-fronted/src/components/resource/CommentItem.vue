<template>
  <div class="comment-main">
    <a-avatar :size="isReply ? 28 : 36" :src="comment.userAvatar" />
    <div class="comment-body">
      <!-- 元信息 -->
      <div class="comment-meta">
        <span class="comment-author">{{ comment.userName || '匿名用户' }}</span>
        <a-tag v-if="showAuthorBadge" color="blue" :bordered="false" size="small">作者</a-tag>
        <span v-if="comment.replyToUserName && isReply" class="reply-inline">
          回复 <span class="reply-target">@{{ comment.replyToUserName }}</span>
        </span>
        <span class="comment-time">{{ formatTime(comment.createTime) }}</span>
        <a-tag v-if="comment.isEdited" size="small" :bordered="false" class="edited-tag">已编辑</a-tag>
      </div>

      <!-- 回复提示（仅根评论，replyToUserName 有时也可能有值） -->
      <div v-if="comment.replyToUserName && !isReply" class="reply-hint">
        回复 <span class="reply-target">@{{ comment.replyToUserName }}</span>
      </div>

      <!-- 内容 / 编辑区 -->
      <div v-if="editingId !== comment.id" class="comment-content">{{ comment.content }}</div>
      <div v-else class="edit-area">
        <a-textarea v-model:value="editTextModel" :rows="2" :maxlength="2000" show-count />
        <div class="edit-actions">
          <a-button size="small" @click="$emit('cancelEdit')">取消</a-button>
          <a-button
            type="primary"
            size="small"
            :disabled="!editTextModel.trim()"
            :loading="editLoading"
            @click="$emit('confirmEdit', comment.id!)"
          >
            保存
          </a-button>
        </div>
      </div>

      <!-- 图片 -->
      <div v-if="comment.images?.length" class="comment-images">
        <a-image-preview-group>
          <a-image
            v-for="(img, idx) in comment.images"
            :key="idx"
            :src="img"
            :width="80"
          />
        </a-image-preview-group>
      </div>

      <!-- 操作栏 -->
      <div class="comment-actions">
        <button class="action-link" @click="onReplyClick">
          <MessageOutlined />
          <span>回复</span>
        </button>
        <button
          class="action-link"
          :class="{ liked: comment.liked }"
          @click="$emit('like', comment)"
        >
          <LikeOutlined />
          <span>{{ comment.likeCount ?? 0 }}</span>
        </button>
        <template v-if="checkIsOwner(comment.userId)">
          <button v-if="checkCanEdit(comment)" class="action-link" @click="$emit('startEdit', comment)">
            <EditOutlined />
            <span>编辑</span>
          </button>
          <a-popconfirm
            title="确定删除这条评论吗？"
            ok-text="确定"
            cancel-text="取消"
            @confirm="$emit('delete', comment.id!)"
          >
            <button class="action-link danger">
              <DeleteOutlined />
              <span>删除</span>
            </button>
          </a-popconfirm>
        </template>
      </div>

      <!-- 回复输入框（当 replyTarget 指向本条评论时显示） -->
      <div v-if="replyTarget?.id === comment.id" class="reply-input-area">
        <a-textarea
          v-model:value="replyTextModel"
          :placeholder="`回复 @${comment.userName}...`"
          :rows="2"
          :maxlength="2000"
          show-count
        />
        <div class="reply-actions">
          <a-button size="small" @click="$emit('cancelReply')">取消</a-button>
          <a-button
            type="primary"
            size="small"
            :disabled="!replyTextModel.trim()"
            :loading="replyLoading"
            @click="onSubmitReplyClick"
          >
            回复
          </a-button>
        </div>
      </div>

      <!-- 子回复区域（通过 slot 注入，仅根评论使用） -->
      <slot name="replies" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import {
  DeleteOutlined,
  EditOutlined,
  LikeOutlined,
  MessageOutlined,
} from '@ant-design/icons-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const props = defineProps<{
  comment: API.CommentVO
  /** 是子回复（影响头像大小、作者徽章、回复 slot） */
  isReply?: boolean
  /** 子回复所属的根评论（用于 submitReply 时传递 parentComment） */
  parentComment?: API.CommentVO
  /** 资源作者 ID，用于显示"作者"徽章 */
  authorId?: string | number
  /** 面板级共享状态 */
  editingId: number | null
  editText: string
  editLoading: boolean
  replyTarget: API.CommentVO | null
  replyText: string
  replyLoading: boolean
}>()

const emit = defineEmits<{
  (e: 'reply', primaryComment: API.CommentVO, replyTo?: API.CommentVO): void
  (e: 'like', comment: API.CommentVO): void
  (e: 'startEdit', comment: API.CommentVO): void
  (e: 'confirmEdit', commentId: number): void
  (e: 'cancelEdit'): void
  (e: 'delete', commentId: number): void
  (e: 'submitReply', primaryComment: API.CommentVO, replyTo?: API.CommentVO): void
  (e: 'cancelReply'): void
  (e: 'update:editText', value: string): void
  (e: 'update:replyText', value: string): void
}>()

const loginUserStore = useLoginUserStore()

const editTextModel = computed({
  get: () => props.editText,
  set: (v) => emit('update:editText', v),
})

const replyTextModel = computed({
  get: () => props.replyText,
  set: (v) => emit('update:replyText', v),
})

const showAuthorBadge = computed(
  () => props.authorId != null && props.comment.userId != null &&
    String(props.comment.userId) === String(props.authorId),
)

const checkIsOwner = (userId?: number | string) => {
  const uid = loginUserStore.loginUser.id
  return uid != null && userId != null && String(userId) === String(uid)
}

const checkCanEdit = (comment: API.CommentVO) => {
  if (!comment.createTime) return false
  return dayjs().diff(dayjs(comment.createTime), 'minute') <= 2
}

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

const onReplyClick = () => {
  if (props.isReply) {
    emit('reply', props.parentComment!, props.comment)
  } else {
    emit('reply', props.comment)
  }
}

const onSubmitReplyClick = () => {
  if (props.isReply) {
    emit('submitReply', props.parentComment!, props.comment)
  } else {
    emit('submitReply', props.comment)
  }
}
</script>

<style scoped>
.comment-main {
  display: flex;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.comment-main > :deep(.ant-avatar) {
  flex-shrink: 0;
}

.comment-body {
  flex: 1;
  min-width: 0;
}

.comment-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  flex-wrap: wrap;
  overflow-wrap: anywhere;
}

.comment-author {
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
}

.comment-time {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.edited-tag {
  font-size: 11px;
}

.reply-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
  margin-bottom: 4px;
  overflow-wrap: anywhere;
}

.reply-target {
  color: var(--az-accent-strong);
  font-weight: 500;
}

.reply-inline {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.comment-content {
  font-size: 14px;
  line-height: 1.6;
  color: var(--az-text-primary);
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.comment-images {
  margin-top: 8px;
  display: flex;
  gap: 8px;
  flex-wrap: wrap;
}

.comment-images :deep(.ant-image) {
  border-radius: 8px;
  overflow: hidden;
}

.comment-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-top: 8px;
}

.action-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 0;
  border: none;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  color: var(--az-text-tertiary);
  transition: color 0.2s ease;
}

.action-link:hover {
  color: var(--az-accent-strong);
}

.action-link.liked {
  color: var(--az-accent-strong);
}

.action-link.danger:hover {
  color: #e85d3a;
}

.edit-area {
  margin-top: 8px;
}

.edit-area :deep(.ant-input-textarea) {
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.5);
}

.edit-actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
  margin-top: 6px;
}

.reply-input-area {
  margin-top: 10px;
  padding: 12px;
  border-radius: 12px;
  background: rgba(0, 0, 0, 0.02);
}

.reply-input-area :deep(.ant-input-textarea) {
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.6);
}

.reply-actions {
  display: flex;
  gap: 8px;
  justify-content: flex-end;
  margin-top: 6px;
}
</style>
