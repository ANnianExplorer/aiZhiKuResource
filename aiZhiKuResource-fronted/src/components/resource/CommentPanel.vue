<template>
  <section class="comment-section" :class="{ 'az-glass': !embedded, 'comment-embedded': embedded }">
    <div class="section-header">
      <h3 v-if="!embedded">评论</h3>
      <span class="comment-count">{{ total }} 条评论</span>
    </div>

    <!-- 顶部评论输入框 -->
    <CommentInputBox
      v-model="commentText"
      placeholder="说点什么..."
      :loading="submitting"
      submit-label="发表评论"
      @submit="handleSubmitComment"
    />

    <a-divider style="margin: 10px 0" />

    <!-- 评论列表 -->
    <div class="comment-list">
      <a-spin :spinning="loading" tip="加载中...">
        <template v-if="commentList.length">
          <div v-for="comment in commentList" :key="comment.id" class="comment-item">
            <CommentItem
              :comment="comment"
              :author-id="authorId"
              :editing-id="editingId"
              v-model:edit-text="editText"
              :edit-loading="editLoading"
              :reply-target="replyTarget"
              v-model:reply-text="replyText"
              :reply-loading="replyLoading"
              @reply="startReply"
              @like="handleLikeComment"
              @start-edit="startEdit"
              @confirm-edit="handleEditComment"
              @cancel-edit="editingId = null"
              @delete="handleDeleteComment"
              @submit-reply="handleSubmitReply"
              @cancel-reply="replyTarget = null; replyText = ''"
            >
              <!-- 子回复区域 -->
              <template v-if="(comment.replyCount ?? 0) > 0" #replies>
                <div class="replies-section">
                  <div
                    v-if="!expandedComments.has(comment.id!) && (comment.replyCount ?? 0) > 2"
                    class="expand-replies"
                    @click="loadReplies(comment)"
                  >
                    <DownOutlined />
                    展开 {{ comment.replyCount }} 条回复
                  </div>

                  <template v-if="expandedComments.has(comment.id!) || (comment.replyCount ?? 0) <= 2">
                    <div
                      v-for="reply in repliesMap[comment.id!] || []"
                      :key="reply.id"
                      class="comment-item reply-item"
                    >
                      <CommentItem
                        :comment="reply"
                        :is-reply="true"
                        :parent-comment="comment"
                        :author-id="authorId"
                        :editing-id="editingId"
                        v-model:edit-text="editText"
                        :edit-loading="editLoading"
                        :reply-target="replyTarget"
                        v-model:reply-text="replyText"
                        :reply-loading="replyLoading"
                        @reply="startReply"
                        @like="handleLikeComment"
                        @start-edit="startEdit"
                        @confirm-edit="handleEditComment"
                        @cancel-edit="editingId = null"
                        @delete="handleDeleteComment"
                        @submit-reply="handleSubmitReply"
                        @cancel-reply="replyTarget = null; replyText = ''"
                      />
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
                            <span class="reply-total">共 {{ repliesTotal[comment.id!] || 0 }} 条</span>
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
              </template>
            </CommentItem>
          </div>

          <!-- 顶级评论分页 -->
          <div v-if="total > pageSize" class="pagination-wrapper">
            <a-pagination
              v-model:current="current"
              :page-size="pageSize"
              :total="total"
              size="small"
              show-less-items
              :show-size-changer="false"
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
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { CommentOutlined, DownOutlined, UpOutlined } from '@ant-design/icons-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { addComment, deleteComment, editComment, getComments } from '@/api/commentController'
import { toggleCommentLike } from '@/api/commentLikeController'
import CommentInputBox from './CommentInputBox.vue'
import CommentItem from './CommentItem.vue'

const props = defineProps<{
  targetType: string
  targetId: string
  authorId?: number | string
  embedded?: boolean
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

// ===== 评论列表 =====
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
      total.value = Number(res.data.data.total) || 0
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
const startReply = (primaryComment: API.CommentVO, replyTo?: API.CommentVO) => {
  replyTarget.value = replyTo || primaryComment
  replyText.value = ''
}

const handleSubmitReply = async (parentComment: API.CommentVO, replyTo?: API.CommentVO) => {
  if (!replyText.value.trim()) return
  replyLoading.value = true
  try {
    const target = replyTo || replyTarget.value!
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
      if (replyTo) replyTo.replyCount = (replyTo.replyCount ?? 0) + 1
      parentComment.replyCount = (parentComment.replyCount ?? 0) + 1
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

// ===== 编辑（乐观更新） =====
const startEdit = (comment: API.CommentVO) => {
  editingId.value = comment.id!
  editText.value = comment.content || ''
}

const findComment = (commentId: number): API.CommentVO | undefined => {
  const inList = commentList.value.find((c) => c.id === commentId)
  if (inList) return inList
  for (const replies of Object.values(repliesMap)) {
    const inReplies = replies.find((r) => r.id === commentId)
    if (inReplies) return inReplies
  }
  return undefined
}

const handleEditComment = async (commentId: number) => {
  const newContent = editText.value.trim()
  if (!newContent) return
  const target = findComment(commentId)
  if (!target) return

  const prevContent = target.content
  const prevIsEdited = target.isEdited
  target.content = newContent
  target.isEdited = 1
  editingId.value = null
  editText.value = ''

  editLoading.value = true
  try {
    const res = await editComment({ id: commentId, content: newContent })
    if (res.data.code !== 0) {
      target.content = prevContent
      target.isEdited = prevIsEdited
      editingId.value = commentId
      editText.value = newContent
      message.error('编辑失败，' + res.data.message)
    } else {
      message.success('编辑成功')
    }
  } catch (e: any) {
    target.content = prevContent
    target.isEdited = prevIsEdited
    editingId.value = commentId
    editText.value = newContent
    message.error('编辑失败：' + e.message)
  } finally {
    editLoading.value = false
  }
}

// ===== 删除（乐观更新） =====
const handleDeleteComment = async (commentId: number) => {
  const rootIdx = commentList.value.findIndex((c) => c.id === commentId)
  if (rootIdx !== -1) {
    const [removed] = commentList.value.splice(rootIdx, 1)
    total.value = Math.max(0, total.value - 1)
    try {
      const res = await deleteComment({ id: commentId })
      if (res.data.code === 0) {
        message.success('删除成功')
      } else {
        commentList.value.splice(rootIdx, 0, removed)
        total.value += 1
        message.error('删除失败，' + res.data.message)
      }
    } catch (e: any) {
      commentList.value.splice(rootIdx, 0, removed)
      total.value += 1
      message.error('删除失败：' + e.message)
    }
    return
  }

  for (const [rootIdStr, replies] of Object.entries(repliesMap)) {
    const replyIdx = replies.findIndex((r) => r.id === commentId)
    if (replyIdx !== -1) {
      const rootId = Number(rootIdStr)
      const [removed] = replies.splice(replyIdx, 1)
      const parent = commentList.value.find((c) => c.id === rootId)
      if (parent) parent.replyCount = Math.max(0, (parent.replyCount ?? 1) - 1)
      try {
        const res = await deleteComment({ id: commentId })
        if (res.data.code === 0) {
          message.success('删除成功')
        } else {
          replies.splice(replyIdx, 0, removed)
          if (parent) parent.replyCount = (parent.replyCount ?? 0) + 1
          message.error('删除失败，' + res.data.message)
        }
      } catch (e: any) {
        replies.splice(replyIdx, 0, removed)
        if (parent) parent.replyCount = (parent.replyCount ?? 0) + 1
        message.error('删除失败：' + e.message)
      }
      return
    }
  }
}

// ===== 点赞（乐观更新） =====
const handleLikeComment = async (comment: API.CommentVO) => {
  if (!comment.id) return
  if (!loginUserStore.loginUser.id) {
    message.warning('请先登录')
    return
  }
  const prevLiked = comment.liked
  const prevCount = comment.likeCount ?? 0
  comment.liked = !prevLiked
  comment.likeCount = prevCount + (comment.liked ? 1 : -1)
  try {
    const res = await toggleCommentLike({ commentId: comment.id } as any)
    if (res.data.code !== 0) {
      comment.liked = prevLiked
      comment.likeCount = prevCount
      message.error('操作失败，' + res.data.message)
    }
  } catch (e: any) {
    comment.liked = prevLiked
    comment.likeCount = prevCount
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
      repliesTotal[comment.id] = Number(res.data.data.total) || 0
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

onMounted(() => {
  fetchComments()
})
</script>

<style scoped>
.comment-section {
  min-width: 0;
  padding: 12px;
  border-radius: 14px;
}

.comment-embedded {
  padding: 14px 16px;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 9px;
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

.comment-item {
  display: flex;
  min-width: 0;
  padding: 10px 0;
  border-bottom: 1px solid rgba(0, 0, 0, 0.04);
}

.comment-item:last-child {
  border-bottom: none;
}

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
  justify-content: center;
  flex-wrap: wrap;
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

.pagination-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 10px;
}

.pagination-wrapper :deep(.ant-pagination) {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 14px 6px;
  color: var(--az-text-secondary);
}

.empty-icon {
  width: 34px;
  height: 34px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 6px;
  border-radius: 50%;
  font-size: 16px;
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
