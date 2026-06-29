<template>
  <section class="comment-section az-glass">
    <div class="section-header">
      <h3>评论</h3>
      <span class="comment-count">{{ total }} 条评论</span>
    </div>

    <!-- 评论输入框 -->
    <div class="comment-input-area">
      <a-avatar :size="36" :src="loginUserStore.loginUser.userAvatar" />
      <div class="input-wrapper">
        <a-textarea
          v-model:value="commentText"
          placeholder="说点什么..."
          :rows="2"
          :maxlength="2000"
          show-count
        />
        <div class="input-actions">
          <span class="input-hint">{{ commentText.length }}/2000</span>
          <a-button
            type="primary"
            size="small"
            :disabled="!commentText.trim()"
            :loading="submitting"
            @click="handleSubmitComment"
          >
            发表评论
          </a-button>
        </div>
      </div>
    </div>

    <a-divider style="margin: 16px 0" />

    <!-- 评论列表 -->
    <div class="comment-list">
      <a-spin :spinning="loading" tip="加载中...">
        <template v-if="commentList.length">
          <div v-for="comment in commentList" :key="comment.id" class="comment-item">
            <!-- 主评论 -->
            <div class="comment-main">
              <a-avatar :size="36" :src="comment.userAvatar" />
              <div class="comment-body">
                <div class="comment-meta">
                  <span class="comment-author">{{ comment.userName || '匿名用户' }}</span>
                  <a-tag
                    v-if="comment.userId === Number(targetId)"
                    color="blue"
                    :bordered="false"
                    size="small"
                    >作者</a-tag
                  >
                  <span class="comment-time">{{ formatTime(comment.createTime) }}</span>
                  <a-tag v-if="comment.isEdited" size="small" :bordered="false" class="edited-tag"
                    >已编辑</a-tag
                  >
                </div>

                <!-- 回复目标提示 -->
                <div v-if="comment.replyToUserName" class="reply-hint">
                  回复 <span class="reply-target">@{{ comment.replyToUserName }}</span>
                </div>

                <!-- 评论内容 -->
                <div v-if="editingId !== comment.id" class="comment-content">
                  {{ comment.content }}
                </div>
                <!-- 编辑模式 -->
                <div v-else class="edit-area">
                  <a-textarea v-model:value="editText" :rows="2" :maxlength="2000" show-count />
                  <div class="edit-actions">
                    <a-button size="small" @click="editingId = null">取消</a-button>
                    <a-button
                      type="primary"
                      size="small"
                      :disabled="!editText.trim()"
                      :loading="editLoading"
                      @click="handleEditComment(comment.id!)"
                    >
                      保存
                    </a-button>
                  </div>
                </div>

                <!-- 评论图片 -->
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
                  <button class="action-link" @click="startReply(comment)">
                    <MessageOutlined />
                    <span>回复</span>
                  </button>
                  <button
                    class="action-link"
                    :class="{ liked: comment.liked }"
                    @click="handleLikeComment(comment)"
                  >
                    <LikeOutlined />
                    <span>{{ comment.likeCount ?? 0 }}</span>
                  </button>
                  <template v-if="isOwner(comment.userId)">
                    <button v-if="canEdit(comment)" class="action-link" @click="startEdit(comment)">
                      <EditOutlined />
                      <span>编辑</span>
                    </button>
                    <a-popconfirm
                      title="确定删除这条评论吗？"
                      ok-text="确定"
                      cancel-text="取消"
                      @confirm="handleDeleteComment(comment.id!)"
                    >
                      <button class="action-link danger">
                        <DeleteOutlined />
                        <span>删除</span>
                      </button>
                    </a-popconfirm>
                  </template>
                </div>

                <!-- 回复输入框 -->
                <div v-if="replyTarget?.id === comment.id" class="reply-input-area">
                  <a-textarea
                    v-model:value="replyText"
                    :placeholder="`回复 @${comment.userName}...`"
                    :rows="2"
                    :maxlength="2000"
                    show-count
                  />
                  <div class="reply-actions">
                    <a-button size="small" @click="replyTarget = null; replyText = ''">取消</a-button>
                    <a-button
                      type="primary"
                      size="small"
                      :disabled="!replyText.trim()"
                      :loading="replyLoading"
                      @click="handleSubmitReply(comment)"
                    >
                      回复
                    </a-button>
                  </div>
                </div>

                <!-- 子回复列表 -->
                <div v-if="(comment.replyCount ?? 0) > 0" class="replies-section">
                  <!-- replyCount <= 2 时自动展示初始回复，> 2 时需要手动展开 -->
                  <div
                    v-if="!expandedComments.has(comment.id!) && (comment.replyCount ?? 0) > 2"
                    class="expand-replies"
                    @click="loadReplies(comment)"
                  >
                    <DownOutlined />
                    展开 {{ comment.replyCount }} 条回复
                  </div>

                  <template
                    v-if="expandedComments.has(comment.id!) || (comment.replyCount ?? 0) <= 2"
                  >
                    <div
                      v-for="reply in repliesMap[comment.id!] || []"
                      :key="reply.id"
                      class="comment-item reply-item"
                    >
                      <a-avatar :size="28" :src="reply.userAvatar" />
                      <div class="comment-body">
                        <div class="comment-meta">
                          <span class="comment-author">{{ reply.userName || '匿名用户' }}</span>
                          <span v-if="reply.replyToUserName" class="reply-inline">
                            回复 <span class="reply-target">@{{ reply.replyToUserName }}</span>
                          </span>
                          <span class="comment-time">{{ formatTime(reply.createTime) }}</span>
                        </div>
                        <div v-if="editingId !== reply.id" class="comment-content">
                          {{ reply.content }}
                        </div>
                        <div v-else class="edit-area">
                          <a-textarea
                            v-model:value="editText"
                            :rows="2"
                            :maxlength="2000"
                            show-count
                          />
                          <div class="edit-actions">
                            <a-button size="small" @click="editingId = null">取消</a-button>
                            <a-button
                              type="primary"
                              size="small"
                              :disabled="!editText.trim()"
                              :loading="editLoading"
                              @click="handleEditComment(reply.id!)"
                            >
                              保存
                            </a-button>
                          </div>
                        </div>
                        <div class="comment-actions">
                          <button class="action-link" @click="startReply(comment, reply)">
                            <MessageOutlined />
                            <span>回复</span>
                          </button>
                          <button
                            class="action-link"
                            :class="{ liked: reply.liked }"
                            @click="handleLikeComment(reply)"
                          >
                            <LikeOutlined />
                            <span>{{ reply.likeCount ?? 0 }}</span>
                          </button>
                          <template v-if="isOwner(reply.userId)">
                            <button
                              v-if="canEdit(reply)"
                              class="action-link"
                              @click="startEdit(reply)"
                            >
                              <EditOutlined />
                              <span>编辑</span>
                            </button>
                            <a-popconfirm
                              title="确定删除这条评论吗？"
                              ok-text="确定"
                              cancel-text="取消"
                              @confirm="handleDeleteComment(reply.id!)"
                            >
                              <button class="action-link danger">
                                <DeleteOutlined />
                                <span>删除</span>
                              </button>
                            </a-popconfirm>
                          </template>
                        </div>

                        <!-- 子回复的回复输入框 -->
                        <div v-if="replyTarget?.id === reply.id" class="reply-input-area">
                          <a-textarea
                            v-model:value="replyText"
                            :placeholder="`回复 @${reply.userName}...`"
                            :rows="2"
                            :maxlength="2000"
                            show-count
                          />
                          <div class="reply-actions">
                            <a-button size="small" @click="replyTarget = null; replyText = ''">取消</a-button>
                            <a-button
                              type="primary"
                              size="small"
                              :disabled="!replyText.trim()"
                              :loading="replyLoading"
                              @click="handleSubmitReply(comment, reply)"
                            >
                              回复
                            </a-button>
                          </div>
                        </div>
                      </div>
                    </div>

                    <!-- 子回复分页器 -->
                    <div
                      v-if="expandedComments.has(comment.id!) && (comment.replyCount ?? 0) > 2"
                      class="reply-pagination"
                    >
                      <a-spin :spinning="!!repliesLoading[comment.id!]">
                        <div class="reply-pagination-inner">
                          <a-button
                            size="small"
                            :disabled="(repliesCurrent[comment.id!] || 1) <= 1"
                            @click="loadReplies(comment, (repliesCurrent[comment.id!] || 1) - 1)"
                          >
                            上一页
                          </a-button>
                          <span class="reply-page-info">
                            {{ repliesCurrent[comment.id!] || 1 }} /
                            {{ Math.ceil((repliesTotal[comment.id!] || 0) / repliesPageSize) || 1 }}
                            <span class="reply-total"
                              >共 {{ repliesTotal[comment.id!] || 0 }} 条</span
                            >
                          </span>
                          <a-button
                            size="small"
                            :disabled="
                              (repliesCurrent[comment.id!] || 1) >=
                              Math.ceil((repliesTotal[comment.id!] || 0) / repliesPageSize)
                            "
                            @click="loadReplies(comment, (repliesCurrent[comment.id!] || 1) + 1)"
                          >
                            下一页
                          </a-button>
                        </div>
                      </a-spin>
                      <div class="collapse-replies" @click="collapseReplies(comment.id!)">
                        <UpOutlined />
                        收起回复
                      </div>
                    </div>
                  </template>
                </div>
              </div>
            </div>
          </div>

          <!-- 分页 -->
          <div v-if="total > pageSize" class="pagination-wrapper">
            <a-pagination
              v-model:current="current"
              :page-size="pageSize"
              :total="total"
              :show-total="(t: number) => `共 ${t} 条`"
              @change="fetchComments"
            />
          </div>
        </template>
        <div v-else-if="!loading" class="empty-state">
          <div class="empty-icon">
            <CommentOutlined />
          </div>
          <strong>还没有评论</strong>
          <span>来发表第一条评论吧</span>
        </div>
      </a-spin>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import {
  CommentOutlined,
  DeleteOutlined,
  DownOutlined,
  EditOutlined,
  LikeOutlined,
  MessageOutlined,
  UpOutlined,
} from '@ant-design/icons-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { addComment, deleteComment, editComment, getComments } from '@/api/commentController'
import { toggleCommentLike } from '@/api/commentLikeController'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const props = defineProps<{
  targetType: string
  targetId: string
}>()

const loginUserStore = useLoginUserStore()

// ===== 状态 =====
const loading = ref(false)
const submitting = ref(false)
const commentText = ref('')
const commentList = ref<API.CommentVO[]>([])
const total = ref(0)
const current = ref(1)
const pageSize = 10

// 回复
const replyTarget = ref<API.CommentVO | null>(null)
const replyText = ref('')
const replyLoading = ref(false)

// 编辑
const editingId = ref<number | null>(null)
const editText = ref('')
const editLoading = ref(false)

// 子回复
const expandedComments = ref<Set<number>>(new Set())
const repliesMap = reactive<Record<number, API.CommentVO[]>>({})
const repliesCurrent = reactive<Record<number, number>>({})
const repliesTotal = reactive<Record<number, number>>({})
const repliesLoading = reactive<Record<number, boolean>>({})
const repliesPageSize = 5

// ===== 工具 =====
const isOwner = (userId?: number) => {
  return (
    userId && loginUserStore.loginUser.id && Number(userId) === Number(loginUserStore.loginUser.id)
  )
}

const canEdit = (comment: API.CommentVO) => {
  if (!comment.createTime) return false
  return dayjs().diff(dayjs(comment.createTime), 'minute') <= 2
}

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

// ===== 获取评论列表 =====
const fetchComments = async () => {
  loading.value = true
  try {
    const res = await getComments({
      targetType: props.targetType,
      targetId: props.targetId as any,
      current: current.value,
      pageSize,
    } as any)
    if (res.data.code === 0 && res.data.data) {
      commentList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
      // 将后端返回的初始回复填入 repliesMap（replyCount <= 2 的评论直接展示）
      for (const c of commentList.value) {
        if (c.id && c.replies?.length) {
          repliesMap[c.id] = c.replies
          repliesCurrent[c.id] = 1
        }
      }
    } else {
      message.error('获取评论失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('获取评论失败：' + e.message)
  } finally {
    loading.value = false
  }
}

// ===== 发表评论 =====
const handleSubmitComment = async () => {
  if (!commentText.value.trim()) return
  submitting.value = true
  try {
    const res = await addComment({
      targetType: props.targetType,
      targetId: props.targetId as any,
      content: commentText.value.trim(),
    })
    if (res.data.code === 0) {
      message.success('评论成功')
      commentText.value = ''
      current.value = 1
      fetchComments()
    } else {
      message.error('评论失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('评论失败：' + e.message)
  } finally {
    submitting.value = false
  }
}

// ===== 回复 =====
const startReply = (comment: API.CommentVO, replyTo?: API.CommentVO) => {
  replyTarget.value = replyTo || comment
  replyText.value = ''
}

const handleSubmitReply = async (parentComment: API.CommentVO, replyTo?: API.CommentVO) => {
  if (!replyText.value.trim()) return
  replyLoading.value = true
  try {
    const target = replyTo || replyTarget.value!
    // parentId: 回复谁就挂在谁下面（顶级评论 or 子回复），后端 depth>2 会自动平铺
    const parentId = replyTo ? replyTo.id : parentComment.id
    const res = await addComment({
      targetType: props.targetType,
      targetId: props.targetId as any,
      content: replyText.value.trim(),
      parentId,
      replyToUserId: target.userId,
      replyToCommentId: target.id,
    })
    if (res.data.code === 0) {
      message.success('回复成功')
      replyText.value = ''
      replyTarget.value = null
      // 更新被回复评论 + 顶级评论的回复数
      if (replyTo) {
        replyTo.replyCount = (replyTo.replyCount ?? 0) + 1
      }
      parentComment.replyCount = (parentComment.replyCount ?? 0) + 1
      // 刷新回复列表（回到第1页）
      await loadReplies(parentComment, 1)
    } else {
      message.error('回复失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('回复失败：' + e.message)
  } finally {
    replyLoading.value = false
  }
}

// ===== 编辑 =====
const startEdit = (comment: API.CommentVO) => {
  editingId.value = comment.id!
  editText.value = comment.content || ''
}

const handleEditComment = async (commentId: number) => {
  if (!editText.value.trim()) return
  editLoading.value = true
  try {
    const res = await editComment({
      id: commentId,
      content: editText.value.trim(),
    })
    if (res.data.code === 0) {
      message.success('编辑成功')
      editingId.value = null
      editText.value = ''
      fetchComments()
    } else {
      message.error('编辑失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('编辑失败：' + e.message)
  } finally {
    editLoading.value = false
  }
}

// ===== 删除 =====
const handleDeleteComment = async (commentId: number) => {
  try {
    const res = await deleteComment({ id: commentId })
    if (res.data.code === 0) {
      message.success('删除成功')
      fetchComments()
    } else {
      message.error('删除失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('删除失败：' + e.message)
  }
}

// ===== 点赞 =====
const handleLikeComment = async (comment: API.CommentVO) => {
  if (!comment.id) return
  try {
    const res = await toggleCommentLike({ commentId: comment.id } as any)
    if (res.data.code === 0) {
      const liked = res.data.data
      comment.liked = liked
      comment.likeCount = (comment.likeCount ?? 0) + (liked ? 1 : -1)
    } else {
      message.error('操作失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + e.message)
  }
}

// ===== 子回复 =====
const loadReplies = async (comment: API.CommentVO, page = 1) => {
  if (!comment.id) return
  expandedComments.value.add(comment.id)
  repliesCurrent[comment.id] = page
  repliesLoading[comment.id] = true
  try {
    const res = await getComments({
      targetType: props.targetType,
      targetId: props.targetId as any,
      rootId: comment.id,
      current: page,
      pageSize: repliesPageSize,
    } as any)
    if (res.data.code === 0 && res.data.data) {
      repliesMap[comment.id] = res.data.data.records ?? []
      repliesTotal[comment.id] = res.data.data.total ?? 0
    }
  } catch {
    // ignore
  } finally {
    repliesLoading[comment.id] = false
  }
}

const collapseReplies = (commentId: number) => {
  expandedComments.value.delete(commentId)
}

// ===== 初始化 =====
onMounted(() => {
  fetchComments()
})
</script>

<style scoped>
.comment-section {
  padding: 20px;
  border-radius: 24px;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.section-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.comment-count {
  font-size: 13px;
  color: var(--az-text-tertiary);
}

/* ===== 评论输入框 ===== */
.comment-input-area {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.input-wrapper {
  flex: 1;
  min-width: 0;
}

.input-wrapper :deep(.ant-input-textarea) {
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  transition: all 0.2s ease;
}

.input-wrapper :deep(.ant-input-textarea:hover),
.input-wrapper :deep(.ant-input-textarea-focused) {
  border-color: var(--az-accent);
  background: rgba(255, 255, 255, 0.72);
}

.input-wrapper :deep(.ant-input-textarea textarea) {
  border: none;
  box-shadow: none;
  background: transparent;
}

.input-wrapper :deep(.ant-input-textarea-count) {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.input-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

/* ===== 评论列表 ===== */
.comment-list {
  min-height: 120px;
}

.comment-item {
  display: flex;
  gap: 12px;
  padding: 14px 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.04);
}

.comment-item:last-child {
  border-bottom: none;
}

.comment-main {
  display: flex;
  gap: 12px;
  width: 100%;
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
  word-break: break-word;
  white-space: pre-wrap;
}

/* ===== 评论图片 ===== */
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

/* ===== 操作栏 ===== */
.comment-actions {
  display: flex;
  gap: 16px;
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

/* ===== 编辑区 ===== */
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

/* ===== 回复输入框 ===== */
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

/* ===== 子回复 ===== */
.replies-section {
  margin-top: 10px;
  padding-left: 4px;
}

.reply-item {
  padding: 10px 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.03);
}

.expand-replies,
.collapse-replies {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 6px 0;
  font-size: 12px;
  color: var(--az-accent-strong);
  cursor: pointer;
  transition: opacity 0.2s ease;
}

.expand-replies:hover,
.collapse-replies:hover {
  opacity: 0.8;
}

.load-more-replies {
  padding: 4px 0;
}

/* ===== 子回复分页器 ===== */
.reply-pagination {
  padding: 8px 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.reply-pagination-inner {
  display: flex;
  align-items: center;
  gap: 12px;
}

.reply-page-info {
  font-size: 12px;
  color: var(--az-text-secondary);
}

.reply-total {
  color: var(--az-text-tertiary);
  margin-left: 4px;
}

/* ===== 分页 ===== */
.pagination-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 20px;
  padding: 12px;
}

/* ===== 空状态 ===== */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  color: var(--az-text-secondary);
}

.empty-icon {
  width: 56px;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12px;
  border-radius: 50%;
  font-size: 24px;
  color: var(--az-text-tertiary);
  background: rgba(255, 255, 255, 0.45);
  border: 1px solid var(--az-border-subtle);
}

.empty-state strong {
  font-size: 15px;
  color: var(--az-text-primary);
}

.empty-state span {
  margin-top: 4px;
  font-size: 13px;
  color: var(--az-text-tertiary);
}
</style>
