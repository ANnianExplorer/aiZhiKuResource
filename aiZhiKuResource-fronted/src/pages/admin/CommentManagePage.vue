<template>
  <div id="commentManagePage">
    <a-flex justify="space-between">
      <h2>评论管理</h2>
      <a-space>
        <span class="total-text">共 {{ total }} 条</span>
        <a-button style="color: #1677ff; border-color: #1677ff" @click="handleSyncReplyCount">
          <template #icon><SyncOutlined :spin="syncLoading" /></template>
          同步回复数
        </a-button>
        <a-button style="color: #fa8c16; border-color: #fa8c16" @click="handleSyncLikeCount">
          <template #icon><SyncOutlined :spin="likeSyncLoading" /></template>
          同步点赞数
        </a-button>
      </a-space>
    </a-flex>

    <!-- 资源类型 Tab -->
    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange" style="margin-bottom: 16px">
      <a-tab-pane key="picture" tab="图片" />
      <a-tab-pane key="document" tab="文档" />
      <a-tab-pane key="video" tab="视频" />
    </a-tabs>

    <!-- 筛选栏 -->
    <a-form layout="inline" :model="queryParams" @finish="doSearch" style="margin-bottom: 16px">
      <a-form-item label="审核状态">
        <a-select v-model:value="queryParams.status" placeholder="全部状态" allow-clear style="min-width: 120px">
          <a-select-option :value="0">待审核</a-select-option>
          <a-select-option :value="1">已通过</a-select-option>
          <a-select-option :value="2">已拒绝</a-select-option>
          <a-select-option :value="3">已隐藏</a-select-option>
        </a-select>
      </a-form-item>
      <a-form-item label="内容">
        <a-input v-model:value="queryParams.content" placeholder="关键词" allow-clear style="width: 150px" />
      </a-form-item>
      <a-form-item label="用户ID">
        <a-input v-model:value="queryParams.commentUserId" placeholder="用户ID" allow-clear style="width: 100px" />
      </a-form-item>
      <a-form-item label="资源ID">
        <a-input v-model:value="queryParams.targetId" placeholder="资源ID" allow-clear style="width: 100px" />
      </a-form-item>
      <a-form-item label="时间">
        <a-range-picker
          v-model:value="dateRange"
          format="YYYY-MM-DD"
          :placeholder="['开始', '结束']"
          style="width: 240px"
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
        <a-button style="margin-left: 8px" @click="resetQuery">重置</a-button>
      </a-form-item>
    </a-form>

    <!-- 评论表格 -->
    <a-table
      :columns="columns"
      :data-source="dataList"
      :loading="loading"
      :pagination="pagination"
      :scroll="{ x: 1700 }"
      row-key="id"
      @change="handleTableChange"
      size="middle"
    >
      <template #bodyCell="{ column, record }">
        <!-- ID：截断 + 悬浮显示 + 点击复制 -->
        <template v-if="column.key === 'id'">
          <a-tooltip title="点击复制">
            <span class="id-cell" @click="copyId(record.id)">{{ truncateId(record.id) }}</span>
          </a-tooltip>
        </template>

        <!-- 评论者 -->
        <template v-if="column.key === 'user'">
          <div class="user-cell">
            <a-avatar :size="28" :src="record.userAvatar" />
            <div class="user-info">
              <span class="user-name">{{ record.userName || '未知' }}</span>
              <span class="user-id">ID: {{ record.userId }}</span>
            </div>
          </div>
        </template>

        <!-- 内容 -->
        <template v-if="column.key === 'content'">
          <a-tooltip :title="record.content">
            <div class="content-cell">{{ record.content }}</div>
          </a-tooltip>
          <div v-if="record.replyToUserName" class="reply-hint-cell">
            回复 @{{ record.replyToUserName }}
          </div>
        </template>

        <!-- 资源 -->
        <template v-if="column.key === 'resource'">
          <div class="resource-cell">
            <a-image
              v-if="record.targetThumbnail"
              :src="record.targetThumbnail"
              :width="40"
              :height="40"
              :preview="false"
              :fallback="fallbackImg"
              style="border-radius: 6px; object-fit: cover"
            />
            <div class="resource-info">
              <a @click="goToResource(record)" class="resource-link">
                {{ record.targetTitle || (targetTypeMap[record.targetType] || record.targetType) + ' #' + record.targetId }}
              </a>
              <span class="resource-id">{{ record.targetType }} #{{ record.targetId }}</span>
            </div>
          </div>
        </template>

        <!-- 层级 -->
        <template v-if="column.key === 'depth'">
          <a-tag v-if="!record.depth || record.depth === 0" color="blue" :bordered="false">评论</a-tag>
          <a-tag v-else color="cyan" :bordered="false">回复</a-tag>
        </template>

        <!-- 审核状态：标签 + 悬浮详情 -->
        <template v-if="column.key === 'status'">
          <a-popover trigger="hover" placement="topLeft">
            <template #content>
              <div class="review-detail">
                <div><strong>状态：</strong>{{ statusTextMap[record.status] }}</div>
                <div v-if="record.reviewerName"><strong>审核人：</strong>{{ record.reviewerName }}</div>
                <div v-if="record.reviewMessage"><strong>审核信息：</strong>{{ record.reviewMessage }}</div>
                <div v-if="record.reviewTime"><strong>审核时间：</strong>{{ formatDateTime(record.reviewTime) }}</div>
              </div>
            </template>
            <a-tag :color="statusColorMap[record.status]" style="cursor: pointer">
              {{ statusTextMap[record.status] }}
            </a-tag>
          </a-popover>
          <div v-if="record.reviewMessage" class="review-msg-cell">
            {{ record.reviewMessage }}
          </div>
        </template>

        <!-- 互动 -->
        <template v-if="column.key === 'interaction'">
          <div class="stat-cell">
            <span>赞 {{ record.likeCount ?? 0 }}</span>
            <span>回复 {{ record.replyCount ?? 0 }}</span>
            <span v-if="record.reportCount" class="report-count">举报 {{ record.reportCount }}</span>
          </div>
        </template>

        <!-- 来源 -->
        <template v-if="column.key === 'source'">
          <div class="source-cell">
            <span>{{ record.source || '-' }}</span>
            <span class="ip-text">{{ record.ip || '' }}</span>
          </div>
        </template>

        <!-- 时间 -->
        <template v-if="column.key === 'createTime'">
          {{ formatDateTime(record.createTime) }}
        </template>

        <!-- 操作：统一弹窗 -->
        <template v-if="column.key === 'action'">
          <a-space direction="vertical" :size="2">
            <a-button v-if="record.status !== 1" type="link" size="small" @click="openReviewModal(record, 1)">
              通过
            </a-button>
            <a-button v-if="record.status !== 2" type="link" size="small" danger @click="openReviewModal(record, 2)">
              拒绝
            </a-button>
            <a-button v-if="record.status !== 3" type="link" size="small" @click="openReviewModal(record, 3)">
              隐藏
            </a-button>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 审核弹窗（通用） -->
    <a-modal
      v-model:open="reviewModalVisible"
      :title="reviewModalTitle"
      @ok="confirmReview"
      @cancel="reviewModalVisible = false"
      :ok-text="reviewModalOkText"
      cancel-text="取消"
    >
      <div v-if="reviewTarget" style="margin-bottom: 12px; color: var(--az-text-secondary); font-size: 13px">
        评论内容：{{ reviewTarget.content }}
      </div>
      <div style="margin-bottom: 8px; font-weight: 500">
        审核备注
        <span v-if="reviewAction === 1" style="font-weight: 400; color: var(--az-text-tertiary)">（可选）</span>
        <span v-else style="font-weight: 400; color: var(--az-text-tertiary)">（可选）</span>
      </div>
      <a-textarea
        v-model:value="reviewMessage"
        :placeholder="reviewPlaceholder"
        :rows="3"
        :maxlength="200"
        show-count
      />
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import {
  getComments1 as adminGetComments,
  deleteComment1 as adminReviewComment,
  syncReplyCount,
  updateLikeCount,
} from '@/api/adminCommentController'
import { SyncOutlined } from '@ant-design/icons-vue'
import dayjs from 'dayjs'
import type { Dayjs } from 'dayjs'

const router = useRouter()
const loading = ref(false)
const syncLoading = ref(false)
const likeSyncLoading = ref(false)
const dataList = ref<API.CommentAdminVO[]>([])
const total = ref(0)
const dateRange = ref<[Dayjs, Dayjs] | null>(null)
const activeTab = ref('picture')
const fallbackImg =
  'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iNDAiIGhlaWdodD0iNDAiIHhtbG5zPSJodHRwOi8vd3d3LnczLm9yZy8yMDAwL3N2ZyI+PHJlY3Qgd2lkdGg9IjQwIiBoZWlnaHQ9IjQwIiBmaWxsPSIjZjVmNWY1Ii8+PHRleHQgeD0iNTAlIiB5PSI1MCUiIGRvbWluYW50LWJhc2VsaW5lPSJtaWRkbGUiIHRleHQtYW5jaG9yPSJtaWRkbGUiIGZpbGw9IiNjY2MiIGZvbnQtc2l6ZT0iMTAiPm5vPC90ZXh0Pjwvc3ZnPg=='

const targetTypeMap: Record<string, string> = { picture: '图片', document: '文档', video: '视频' }
const adminPathMap: Record<string, string> = { picture: '/admin/pictureManage', document: '/admin/pictureManage', video: '/admin/pictureManage' }
const statusTextMap: Record<number, string> = { 0: '待审核', 1: '已通过', 2: '已拒绝', 3: '已隐藏' }
const statusColorMap: Record<number, string> = { 0: 'orange', 1: 'green', 2: 'red', 3: 'default' }

const queryParams = reactive({
  current: 1,
  pageSize: 15,
  targetType: 'picture' as string,
  status: undefined as number | undefined,
  content: undefined as string | undefined,
  commentUserId: undefined as number | undefined,
  targetId: undefined as number | undefined,
  startTime: undefined as string | undefined,
  endTime: undefined as string | undefined,
})

const pagination = computed(() => ({
  current: queryParams.current,
  pageSize: queryParams.pageSize,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const columns = [
  { title: 'ID', key: 'id', width: 80, sorter: true },
  { title: '评论者', key: 'user', width: 140 },
  { title: '内容', key: 'content', width: 200, ellipsis: true },
  { title: '资源', key: 'resource', width: 200 },
  { title: '层级', key: 'depth', width: 70 },
  { title: '审核状态', key: 'status', width: 130 },
  { title: '互动', key: 'interaction', width: 100 },
  { title: '来源', key: 'source', width: 100 },
  { title: '时间', key: 'createTime', width: 120, sorter: true },
  { title: '操作', key: 'action', width: 100, fixed: 'right' as const },
]

// ===== 工具函数 =====
const truncateId = (id?: number) => {
  if (!id) return ''
  const s = String(id)
  return s.length > 8 ? s.slice(0, 4) + '...' + s.slice(-4) : s
}

const copyId = async (id?: number) => {
  if (!id) return
  try {
    await navigator.clipboard.writeText(String(id))
    message.success('已复制 ID')
  } catch {
    message.error('复制失败')
  }
}

const formatDateTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

const buildParams = () => {
  if (dateRange.value) {
    queryParams.startTime = dateRange.value[0].startOf('day').toISOString()
    queryParams.endTime = dateRange.value[1].endOf('day').toISOString()
  } else {
    queryParams.startTime = undefined
    queryParams.endTime = undefined
  }
}

const handleSyncReplyCount = async () => {
  syncLoading.value = true
  try {
    const res = await syncReplyCount()
    if (res.data.code === 0) {
      message.success('回复数同步完成')
      fetchData()
    } else {
      message.error('同步失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('同步失败：' + e.message)
  } finally {
    syncLoading.value = false
  }
}

const handleSyncLikeCount = async () => {
  likeSyncLoading.value = true
  try {
    const res = await updateLikeCount()
    if (res.data.code === 0) {
      message.success('点赞数同步完成')
      fetchData()
    } else {
      message.error('同步失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('同步失败：' + e.message)
  } finally {
    likeSyncLoading.value = false
  }
}

// ===== 数据加载 =====
const fetchData = async () => {
  loading.value = true
  buildParams()
  try {
    const res = await adminGetComments({ ...queryParams } as any)
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取评论列表失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  queryParams.current = 1
  fetchData()
}

const handleTabChange = (key: string) => {
  queryParams.targetType = key
  queryParams.current = 1
  fetchData()
}

const resetQuery = () => {
  queryParams.status = undefined
  queryParams.content = undefined
  queryParams.commentUserId = undefined
  queryParams.targetId = undefined
  queryParams.startTime = undefined
  queryParams.endTime = undefined
  dateRange.value = null
  queryParams.current = 1
  fetchData()
}

const handleTableChange = (pag: any) => {
  queryParams.current = pag.current
  queryParams.pageSize = pag.pageSize
  fetchData()
}

const goToResource = (record: API.CommentAdminVO) => {
  const basePath = adminPathMap[record.targetType || '']
  if (basePath && record.targetId) {
    router.push({ path: basePath, query: { id: String(record.targetId) } })
  }
}

// ===== 审核弹窗（统一） =====
const reviewModalVisible = ref(false)
const reviewTarget = ref<API.CommentAdminVO | null>(null)
const reviewAction = ref<number>(1)
const reviewMessage = ref('')

const reviewModalTitle = computed(() => {
  const map: Record<number, string> = { 1: '通过评论', 2: '拒绝评论', 3: '隐藏评论' }
  return map[reviewAction.value] || '审核评论'
})

const reviewModalOkText = computed(() => {
  const map: Record<number, string> = { 1: '确认通过', 2: '确认拒绝', 3: '确认隐藏' }
  return map[reviewAction.value] || '确认'
})

const reviewPlaceholder = computed(() => {
  const map: Record<number, string> = { 1: '通过备注（可选）', 2: '请输入拒绝原因', 3: '隐藏原因（可选）' }
  return map[reviewAction.value] || ''
})

const openReviewModal = (record: API.CommentAdminVO, action: number) => {
  reviewTarget.value = record
  reviewAction.value = action
  reviewMessage.value = ''
  reviewModalVisible.value = true
}

const confirmReview = async () => {
  if (!reviewTarget.value) return
  try {
    const res = await adminReviewComment({
      commentId: reviewTarget.value.id,
      status: reviewAction.value,
      reviewMessage: reviewMessage.value || undefined,
    } as any)
    if (res.data.code === 0) {
      message.success('操作成功')
      reviewModalVisible.value = false
      fetchData()
    } else {
      message.error('操作失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + e.message)
  }
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
#commentManagePage {
  padding: 24px;
}

.total-text {
  font-size: 14px;
  color: var(--az-text-secondary);
}

/* ID */
.id-cell {
  font-family: monospace;
  font-size: 12px;
  color: var(--az-accent-strong);
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 4px;
  transition: background 0.2s;
}

.id-cell:hover {
  background: rgba(0, 0, 0, 0.04);
}

/* 评论者 */
.user-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.user-info {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.user-name {
  font-size: 13px;
  font-weight: 500;
  color: var(--az-text-primary);
}

.user-id {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

/* 内容 */
.content-cell {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 13px;
  line-height: 1.5;
}

.reply-hint-cell {
  font-size: 11px;
  color: var(--az-text-tertiary);
  margin-top: 2px;
}

/* 资源 */
.resource-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.resource-info {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.resource-link {
  color: var(--az-accent-strong);
  cursor: pointer;
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.resource-link:hover {
  text-decoration: underline;
}

.resource-id {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

/* 审核详情弹出层 */
.review-detail {
  font-size: 12px;
  line-height: 1.8;
  max-width: 260px;
}

.review-detail strong {
  color: var(--az-text-primary);
}

.review-msg-cell {
  font-size: 11px;
  color: var(--az-text-tertiary);
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 互动 */
.stat-cell {
  display: flex;
  flex-direction: column;
  font-size: 12px;
  gap: 2px;
}

.report-count {
  color: #e85d3a;
}

/* 来源 */
.source-cell {
  display: flex;
  flex-direction: column;
  font-size: 12px;
  gap: 2px;
}

.ip-text {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

/* 时间 */

</style>
