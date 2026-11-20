<template>
  <div id="myCommentsPage" class="az-page account-records">
    <header class="records-heading">
      <h1>我的评论</h1>
      <span class="records-count">{{ total }} 条</span>
    </header>
    <div class="records-filters">
      <a-select
        v-model:value="searchParams.targetType"
        aria-label="资源类型"
        placeholder="全部类型"
        allow-clear
        :options="RESOURCE_TYPE_OPTIONS"
        @change="doSearch"
      />
      <a-button :type="dateRange.start || dateRange.end ? 'primary' : 'default'" @click="openDateFilter">日期筛选</a-button>
    </div>
    <ResourceListLayout :items="dataList" :loading="loading" empty-description="暂无评论记录" waterfall>
      <template #default="{ item }">
        <component
          :is="getResourceDetailPath(item) ? RouterLink : 'article'"
          :to="getResourceDetailPath(item)"
          class="comment-card"
        >
          <div class="comment-meta">
            <span>{{ RESOURCE_TYPE_LABEL[item.targetType ?? ''] ?? item.targetType }}</span>
            <a-tag :color="COMMENT_STATUS_COLOR[item.status ?? COMMENT_STATUS.APPROVED]" :bordered="false">
              {{ COMMENT_STATUS_LABEL[item.status ?? COMMENT_STATUS.APPROVED] }}
            </a-tag>
          </div>
          <p v-if="item.replyToUserName" class="reply-to">回复 @{{ item.replyToUserName }}</p>
          <p v-else-if="(item.depth ?? 0) > 0" class="reply-to">回复</p>
          <p class="comment-text">{{ item.content }}</p>
          <p v-if="item.status === COMMENT_STATUS.REJECTED && item.reviewMessage" class="review-message">
            审核备注 {{ item.reviewMessage }}
          </p>
          <div class="comment-meta">
            <time v-if="item.createTime" :datetime="item.createTime">{{ formatTime(item.createTime) }}</time>
            <span v-if="item.id">#{{ item.id }}</span>
          </div>
        </component>
      </template>
    </ResourceListLayout>
    <a-pagination
      v-if="total > 0"
      v-model:current="searchParams.current"
      v-model:page-size="searchParams.pageSize"
      :total="total"
      class="records-pagination"
      show-size-changer
      @change="fetchData"
    />
    <a-modal
      v-model:open="dateDialogOpen"
      title="评论日期"
      :width="380"
      ok-text="应用筛选"
      :ok-button-props="{ disabled: !!dateDraft.start && !!dateDraft.end && dateDraft.start > dateDraft.end }"
      @ok="applyDates"
    >
      <div class="comment-dates">
        <label>开始日期<input v-model="dateDraft.start" type="date" :max="dateDraft.end || undefined" /></label>
        <label>结束日期<input v-model="dateDraft.end" type="date" :min="dateDraft.start || undefined" /></label>
      </div>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { onMounted, reactive, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { message } from 'ant-design-vue'
import { getMyComments } from '@/api/commentController'
import { getResourceDetailPath } from '@/utils/resourceNavigation'
import ResourceListLayout from '@/components/resource/ResourceListLayout.vue'
import {
  COMMENT_STATUS,
  COMMENT_STATUS_COLOR,
  COMMENT_STATUS_LABEL,
  RESOURCE_TYPE_LABEL,
} from '@/constants/comment'
import { RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const loading = ref(false)
const dataList = ref<API.MyCommentVO[]>([])
const total = ref(0)
const dateRange = reactive({ start: '', end: '' })
const dateDraft = reactive({ start: '', end: '' })
const dateDialogOpen = ref(false)

const openDateFilter = () => {
  Object.assign(dateDraft, dateRange)
  dateDialogOpen.value = true
}

const applyDates = () => {
  Object.assign(dateRange, dateDraft)
  dateDialogOpen.value = false
  doSearch()
}

const searchParams = reactive({
  current: 1,
  pageSize: 10,
  targetType: undefined as string | undefined,
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

let latestRequest = 0
const fetchData = async () => {
  const request = ++latestRequest
  loading.value = true
  try {
    const res = await getMyComments({
      ...searchParams,
      startTime: dateRange.start ? dayjs(dateRange.start).startOf('day').toISOString() : undefined,
      endTime: dateRange.end ? dayjs(dateRange.end).endOf('day').toISOString() : undefined,
    })
    if (request !== latestRequest) return
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取评论列表失败，' + res.data.message)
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
  fetchData()
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped src="@/styles/account-records.css"></style>

<style scoped>
.comment-card {
  display: block;
  padding: 12px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 10px;
  background: var(--az-surface-strong);
  color: var(--az-text-primary);
  overflow-wrap: anywhere;
}

a.comment-card:hover {
  border-color: var(--az-accent);
}

.comment-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 4px;
  color: var(--az-text-secondary);
  font-size: 12px;
}

.comment-meta :deep(.ant-tag) {
  margin-inline-end: 0;
}

.comment-text {
  margin: 8px 0;
  white-space: pre-wrap;
  line-height: 1.55;
}

.reply-to,
.review-message {
  margin: 6px 0;
  font-size: 12px;
}

.reply-to {
  color: var(--az-text-secondary);
}

.review-message {
  color: #883f3f;
}

.comment-dates {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 130px), 1fr));
  gap: 10px;
}

.comment-dates label {
  display: grid;
  gap: 4px;
}

.comment-dates input {
  min-width: 0;
  width: 100%;
  padding: 5px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 6px;
  font: inherit;
}
</style>
