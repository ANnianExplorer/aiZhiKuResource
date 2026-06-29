<template>
  <div id="myCommentsPage" class="az-page">
    <section class="page-heading az-glass">
      <div class="heading-left">
        <h2>我的评论</h2>
        <p class="heading-desc">查看你发表过的所有评论</p>
      </div>
      <div class="heading-stat">
        <span class="stat-number">{{ total }}</span>
        <span class="stat-label">条评论</span>
      </div>
    </section>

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
        <a-form-item label="时间">
          <a-range-picker
            v-model:value="dateRange"
            format="YYYY-MM-DD"
            :placeholder="['开始日期', '结束日期']"
            @change="doSearch"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
        </a-form-item>
      </a-form>
    </section>

    <section class="list-container">
      <a-spin :spinning="loading" tip="加载中...">
        <div v-if="dataList.length" class="comment-list">
          <div
            v-for="item in dataList"
            :key="item.id"
            class="comment-card az-glass az-card-hover"
            @click="goToResource(item)"
          >
            <div class="card-body">
              <div class="card-top">
                <span class="type-tag">{{
                  targetTypeMap[item.targetType || ''] || item.targetType
                }}</span>
                <span v-if="item.depth && item.depth > 0" class="reply-tag">回复</span>
                <a-tag :color="statusColorMap[item.status ?? 1]" :bordered="false" size="small">
                  {{ statusTextMap[item.status ?? 1] }}
                </a-tag>
              </div>
              <p class="card-content">{{ item.content }}</p>
              <div v-if="item.replyToUserName" class="reply-to">
                回复 @{{ item.replyToUserName }}
              </div>
              <div v-if="item.status === 2 && item.reviewMessage" class="review-msg">
                <CloseCircleOutlined /> 审核备注：{{ item.reviewMessage }}
              </div>
              <div class="card-bottom">
                <span class="card-time">{{ formatTime(item.createTime) }}</span>
                <span class="card-id"># {{ item.id }}</span>
              </div>
            </div>
            <div class="card-arrow">
              <RightOutlined />
            </div>
          </div>
        </div>
        <a-empty v-else description="暂无评论记录" />
      </a-spin>

      <div class="pagination-wrapper" v-if="total > 0">
        <a-pagination
          v-model:current="searchParams.current"
          v-model:pageSize="searchParams.pageSize"
          :total="total"
          :show-size-changer="true"
          :show-total="(t: number) => `共 ${t} 条`"
          @change="fetchData"
        />
      </div>
    </section>
  </div>
</template>

<script lang="ts" setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { CloseCircleOutlined, RightOutlined } from '@ant-design/icons-vue'
import { getMyComments } from '@/api/commentController'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'
import type { Dayjs } from 'dayjs'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const router = useRouter()
const loading = ref(false)
const dataList = ref<API.MyCommentVO[]>([])
const total = ref(0)
const dateRange = ref<[Dayjs, Dayjs] | null>(null)

const targetTypeMap: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

const statusTextMap: Record<number, string> = {
  0: '待审核',
  1: '已通过',
  2: '已拒绝',
  3: '已隐藏',
}

const statusColorMap: Record<number, string> = {
  0: 'orange',
  1: 'green',
  2: 'red',
  3: 'default',
}

const searchParams = reactive({
  current: 1,
  pageSize: 10,
  targetType: undefined as string | undefined,
  startTime: undefined as string | undefined,
  endTime: undefined as string | undefined,
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

const fetchData = async () => {
  loading.value = true
  try {
    // 同步日期到 searchParams（ISO 格式，Jackson 可直接解析）
    if (dateRange.value) {
      searchParams.startTime = dateRange.value[0].startOf('day').toISOString()
      searchParams.endTime = dateRange.value[1].endOf('day').toISOString()
    } else {
      searchParams.startTime = undefined
      searchParams.endTime = undefined
    }
    const res = await getMyComments({ ...searchParams } as any)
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
  searchParams.current = 1
  fetchData()
}

const goToResource = (item: API.MyCommentVO) => {
  if (item.targetType === 'picture' && item.targetId) {
    router.push(`/picture/${item.targetId}`)
  }
  // 后续扩展 document / video 跳转
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
#myCommentsPage {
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

.filter-bar {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
}

.list-container {
  min-height: 300px;
}

/* ===== 评论列表 ===== */
.comment-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.comment-card {
  display: flex;
  align-items: center;
  padding: 16px 20px;
  border-radius: var(--az-radius-lg);
  cursor: pointer;
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease,
    border-color var(--az-duration-base) ease;
}

.comment-card:hover {
  transform: translateY(-3px);
  box-shadow: var(--az-shadow-float);
  border-color: rgba(255, 255, 255, 0.86);
}

.card-body {
  flex: 1;
  min-width: 0;
}

.card-top {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.type-tag {
  padding: 1px 8px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  font-weight: 600;
  color: var(--az-accent-strong);
  background: rgba(255, 255, 255, 0.7);
  border: 1px solid var(--az-border-subtle);
}

.reply-tag {
  padding: 1px 8px;
  border-radius: var(--az-radius-pill);
  font-size: 11px;
  font-weight: 500;
  color: var(--az-text-secondary);
  background: rgba(0, 0, 0, 0.04);
}

.card-content {
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  color: var(--az-text-primary);
  word-break: break-word;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.reply-to {
  margin-top: 4px;
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.review-msg {
  margin-top: 6px;
  font-size: 12px;
  color: #e85d3a;
}

.card-bottom {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
}

.card-time {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.card-id {
  font-size: 11px;
  color: var(--az-text-tertiary);
  opacity: 0.6;
}

.card-arrow {
  margin-left: 12px;
  font-size: 14px;
  color: var(--az-text-tertiary);
  transition: transform 0.2s ease;
}

.comment-card:hover .card-arrow {
  transform: translateX(3px);
  color: var(--az-accent-strong);
}

/* ===== 分页 ===== */
.pagination-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 24px;
  padding: 16px;
}

@media (max-width: 640px) {
  .page-heading {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }

  .comment-card {
    padding: 12px 14px;
  }
}
</style>
