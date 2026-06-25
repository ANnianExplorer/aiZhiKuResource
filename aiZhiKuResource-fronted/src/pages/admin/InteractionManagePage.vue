<template>
  <div id="interactionManagePage">
    <a-flex justify="space-between">
      <h2>互动管理</h2>
      <a-space>
        <a-button type="primary" @click="handleSync" :loading="syncLoading">
          同步计数
        </a-button>
      </a-space>
    </a-flex>

    <div style="margin-bottom: 16px" />

    <a-tabs v-model:activeKey="activeTab" @change="handleTabChange">
      <!-- 互动记录 Tab -->
      <a-tab-pane key="records" tab="互动记录">
        <a-form layout="inline" :model="recordParams" @finish="fetchRecords">
          <a-form-item label="资源类型">
            <a-select
              v-model:value="recordParams.targetType"
              placeholder="全部类型"
              allow-clear
              style="min-width: 130px"
            >
              <a-select-option value="picture">图片</a-select-option>
              <a-select-option value="document">文档</a-select-option>
              <a-select-option value="video">视频</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="互动类型">
            <a-select
              v-model:value="recordParams.interactionType"
              placeholder="全部"
              allow-clear
              style="min-width: 120px"
            >
              <a-select-option value="like">点赞</a-select-option>
              <a-select-option value="favorite">收藏</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="用户ID">
            <a-input v-model:value="recordParams.userId" placeholder="用户ID" allow-clear style="width: 120px" />
          </a-form-item>
          <a-form-item label="资源ID">
            <a-input v-model:value="recordParams.targetId" placeholder="资源ID" allow-clear style="width: 120px" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- 资源统计 Tab -->
      <a-tab-pane key="stats" tab="资源统计">
        <!-- 单资源统计查询 -->
        <div class="single-stats-section">
          <a-form layout="inline" :model="singleStatsParams" @finish="fetchSingleStats">
            <a-form-item label="资源类型">
              <a-select
                v-model:value="singleStatsParams.targetType"
                placeholder="选择类型"
                style="min-width: 120px"
              >
                <a-select-option value="picture">图片</a-select-option>
                <a-select-option value="document">文档</a-select-option>
                <a-select-option value="video">视频</a-select-option>
              </a-select>
            </a-form-item>
            <a-form-item label="资源ID">
              <a-input v-model:value="singleStatsParams.targetId" placeholder="输入资源ID" allow-clear style="width: 160px" />
            </a-form-item>
            <a-form-item>
              <a-button type="primary" html-type="submit" :loading="singleStatsLoading">查询统计</a-button>
            </a-form-item>
          </a-form>
        </div>

        <a-divider style="margin: 16px 0" />

        <!-- 资源统计列表 -->
        <a-form layout="inline" :model="statsParams" @finish="fetchStats">
          <a-form-item label="资源类型">
            <a-select
              v-model:value="statsParams.targetType"
              placeholder="全部类型"
              allow-clear
              style="min-width: 130px"
            >
              <a-select-option value="picture">图片</a-select-option>
              <a-select-option value="document">文档</a-select-option>
              <a-select-option value="video">视频</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">查询列表</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- 热门排行 Tab -->
      <a-tab-pane key="top" tab="热门排行">
        <a-form layout="inline" :model="topParams" @finish="fetchTop">
          <a-form-item label="资源类型">
            <a-select
              v-model:value="topParams.targetType"
              placeholder="全部类型"
              allow-clear
              style="min-width: 130px"
            >
              <a-select-option value="picture">图片</a-select-option>
              <a-select-option value="document">文档</a-select-option>
              <a-select-option value="video">视频</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="时间范围">
            <a-select v-model:value="topParams.period" style="min-width: 120px">
              <a-select-option value="day">今日</a-select-option>
              <a-select-option value="week">本周</a-select-option>
              <a-select-option value="month">本月</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="数量">
            <a-input-number v-model:value="topParams.limit" :min="5" :max="50" style="width: 80px" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">查询</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- 趋势分析 Tab -->
      <a-tab-pane key="trend" tab="趋势分析">
        <a-form layout="inline" :model="trendParams" @finish="fetchTrend">
          <a-form-item label="资源类型">
            <a-select
              v-model:value="trendParams.targetType"
              placeholder="全部类型"
              allow-clear
              style="min-width: 130px"
            >
              <a-select-option value="picture">图片</a-select-option>
              <a-select-option value="document">文档</a-select-option>
              <a-select-option value="video">视频</a-select-option>
            </a-select>
          </a-form-item>
          <a-form-item label="开始日期">
            <a-date-picker v-model:value="trendParams.startDate" format="YYYY-MM-DD" style="width: 150px" />
          </a-form-item>
          <a-form-item label="结束日期">
            <a-date-picker v-model:value="trendParams.endDate" format="YYYY-MM-DD" style="width: 150px" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">查询</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
    </a-tabs>

    <div style="margin-bottom: 16px" />

    <!-- 互动记录表格 -->
    <div v-if="activeTab === 'records'">
      <a-table
        :columns="recordColumns"
        :data-source="recordList"
        :pagination="recordPagination"
        :scroll="{ x: 'max-content' }"
        @change="handleRecordTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'interactionType'">
            <a-tag :color="record.interactionType === 'like' ? 'blue' : 'orange'">
              {{ record.interactionType === 'like' ? '点赞' : '收藏' }}
            </a-tag>
          </template>
          <template v-if="column.dataIndex === 'targetType'">
            <a-tag>{{ targetTypeMap[record.targetType] || record.targetType }}</a-tag>
          </template>
          <template v-if="column.dataIndex === 'createTime'">
            {{ formatTime(record.createTime) }}
          </template>
        </template>
      </a-table>
    </div>

    <!-- 资源统计表格 -->
    <div v-if="activeTab === 'stats'">
      <a-table
        :columns="statsColumns"
        :data-source="statsList"
        :pagination="statsPagination"
        :scroll="{ x: 'max-content' }"
        @change="handleStatsTableChange"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'targetThumbnail'">
            <a-image v-if="record.targetThumbnail" :src="record.targetThumbnail" :width="60" />
            <span v-else>-</span>
          </template>
          <template v-if="column.dataIndex === 'targetType'">
            <a-tag>{{ targetTypeMap[record.targetType] || record.targetType }}</a-tag>
          </template>
          <template v-if="column.dataIndex === 'hotScore'">
            <span class="hot-score">{{ record.hotScore || 0 }}</span>
          </template>
        </template>
      </a-table>
    </div>

    <!-- 热门排行表格 -->
    <div v-if="activeTab === 'top'">
      <a-table
        :columns="topColumns"
        :data-source="topList"
        :pagination="false"
        :scroll="{ x: 'max-content' }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'rank'">
            <span class="rank-badge" :class="{ 'rank-top': (record.rank || 0) <= 3 }">
              {{ record.rank }}
            </span>
          </template>
          <template v-if="column.dataIndex === 'targetThumbnail'">
            <a-image v-if="record.targetThumbnail" :src="record.targetThumbnail" :width="60" />
            <span v-else>-</span>
          </template>
          <template v-if="column.dataIndex === 'targetType'">
            <a-tag>{{ targetTypeMap[record.targetType] || record.targetType }}</a-tag>
          </template>
          <template v-if="column.dataIndex === 'hotScore'">
            <span class="hot-score">{{ record.hotScore || 0 }}</span>
          </template>
        </template>
      </a-table>
    </div>

    <!-- 趋势分析 -->
    <div v-if="activeTab === 'trend'">
      <a-table
        :columns="trendColumns"
        :data-source="trendList"
        :pagination="false"
        :scroll="{ x: 'max-content' }"
      />
    </div>

    <!-- 单资源统计弹窗 -->
    <a-modal
      v-model:open="showStatsModal"
      title="资源互动统计详情"
      :footer="null"
      width="640px"
      @cancel="singleStats = null"
    >
      <template v-if="singleStats">
        <!-- 基本信息 -->
        <div class="stats-modal-section">
          <div class="stats-modal-section-title">基本信息</div>
          <div class="stats-modal-grid">
            <div class="stats-modal-item">
              <span class="stats-modal-label">资源ID</span>
              <span class="stats-modal-value">{{ singleStats.targetId }}</span>
            </div>
            <div class="stats-modal-item">
              <span class="stats-modal-label">资源类型</span>
              <span class="stats-modal-value">
                <a-tag>{{ targetTypeMap[singleStats.targetType] || singleStats.targetType }}</a-tag>
              </span>
            </div>
            <div class="stats-modal-item">
              <span class="stats-modal-label">资源标题</span>
              <span class="stats-modal-value">{{ singleStats.targetTitle || '-' }}</span>
            </div>
            <div class="stats-modal-item">
              <span class="stats-modal-label">作者ID</span>
              <span class="stats-modal-value">{{ singleStats.userId || '-' }}</span>
            </div>
          </div>
          <div v-if="singleStats.targetThumbnail" class="stats-modal-thumbnail">
            <a-image :src="singleStats.targetThumbnail" :width="120" />
          </div>
        </div>

        <!-- 互动计数 -->
        <div class="stats-modal-section">
          <div class="stats-modal-section-title">互动计数</div>
          <div class="stats-modal-counters">
            <div class="stats-counter-card">
              <LikeOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.likeCount ?? 0 }}</span>
              <span class="counter-label">点赞</span>
            </div>
            <div class="stats-counter-card">
              <StarOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.favoriteCount ?? 0 }}</span>
              <span class="counter-label">收藏</span>
            </div>
            <div class="stats-counter-card">
              <MessageOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.commentCount ?? 0 }}</span>
              <span class="counter-label">评论</span>
            </div>
            <div class="stats-counter-card hot">
              <FireOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.hotScore ?? 0 }}</span>
              <span class="counter-label">热度分</span>
            </div>
          </div>
        </div>

        <!-- 近期趋势 -->
        <div class="stats-modal-section">
          <div class="stats-modal-section-title">近 7 天趋势</div>
          <div class="stats-modal-counters">
            <div class="stats-counter-card trend">
              <RiseOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.recentLikeCount ?? 0 }}</span>
              <span class="counter-label">新增点赞</span>
            </div>
            <div class="stats-counter-card trend">
              <RiseOutlined class="counter-icon" />
              <span class="counter-value">{{ singleStats.recentFavoriteCount ?? 0 }}</span>
              <span class="counter-label">新增收藏</span>
            </div>
          </div>
        </div>
      </template>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { LikeOutlined, StarOutlined, MessageOutlined, FireOutlined, RiseOutlined } from '@ant-design/icons-vue'
import dayjs from 'dayjs'
import {
  getInteractionList,
  getResourceStats,
  getResourceStatsPage,
  getTopResources,
  getInteractionTrend,
  syncInteractionCount,
} from '@/api/adminResourceInteractionController'

const activeTab = ref('records')
const syncLoading = ref(false)

const targetTypeMap: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

const formatTime = (time?: string) => {
  if (!time) return '-'
  return dayjs(time).format('YYYY-MM-DD HH:mm:ss')
}

// ==================== 互动记录 ====================
const recordList = ref<API.AdminInteractionVO[]>([])
const recordTotal = ref(0)
const recordParams = reactive<API.InteractionQueryRequest>({
  current: 1,
  pageSize: 10,
  targetType: undefined,
  targetId: undefined,
  interactionType: undefined,
  userId: undefined,
})

const recordColumns = [
  { title: 'ID', dataIndex: 'id', width: 80 },
  { title: '用户ID', dataIndex: 'userId', width: 90 },
  { title: '资源类型', dataIndex: 'targetType', width: 90 },
  { title: '资源ID', dataIndex: 'targetId', width: 90 },
  { title: '互动类型', dataIndex: 'interactionType', width: 90 },
  { title: '来源', dataIndex: 'source', width: 80 },
  { title: 'IP', dataIndex: 'ip', width: 130 },
  { title: '收藏夹', dataIndex: 'folderName', width: 120 },
  { title: '时间', dataIndex: 'createTime', width: 170 },
]

const recordPagination = computed(() => ({
  current: recordParams.current,
  pageSize: recordParams.pageSize,
  total: recordTotal.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const fetchRecords = async () => {
  const res = await getInteractionList({ ...recordParams })
  if (res.data.code === 0 && res.data.data) {
    recordList.value = res.data.data.records ?? []
    recordTotal.value = res.data.data.total ?? 0
  } else {
    message.error('获取互动记录失败，' + res.data.message)
  }
}

const handleRecordTableChange = (page: any) => {
  recordParams.current = page.current
  recordParams.pageSize = page.pageSize
  fetchRecords()
}

// ==================== 资源统计 ====================
// 单资源查询
const showStatsModal = ref(false)
const singleStatsParams = reactive({
  targetType: 'picture' as string | undefined,
  targetId: '' as string,
})
const singleStats = ref<API.ResourceInteractionStatsVO | null>(null)
const singleStatsLoading = ref(false)

const fetchSingleStats = async () => {
  if (!singleStatsParams.targetType || !singleStatsParams.targetId.trim()) {
    message.warning('请选择资源类型并输入资源ID')
    return
  }
  singleStatsLoading.value = true
  try {
    const res = await getResourceStats({
      targetType: singleStatsParams.targetType,
      targetId: singleStatsParams.targetId.trim(),
    } as any)
    if (res.data.code === 0 && res.data.data) {
      singleStats.value = res.data.data
      showStatsModal.value = true
    } else {
      singleStats.value = null
      message.error('查询失败，' + res.data.message)
    }
  } catch (e: any) {
    singleStats.value = null
    message.error('查询失败：' + e.message)
  } finally {
    singleStatsLoading.value = false
  }
}

// 列表查询
const statsList = ref<API.ResourceInteractionStatsVO[]>([])
const statsTotal = ref(0)
const statsParams = reactive({
  current: 1,
  pageSize: 10,
  targetType: undefined as string | undefined,
})

const statsColumns = [
  { title: '缩略图', dataIndex: 'targetThumbnail', width: 80 },
  { title: '资源类型', dataIndex: 'targetType', width: 90 },
  { title: '资源ID', dataIndex: 'targetId', width: 90 },
  { title: '资源标题', dataIndex: 'targetTitle', width: 200, ellipsis: true },
  { title: '作者ID', dataIndex: 'userId', width: 100 },
  { title: '点赞数', dataIndex: 'likeCount', width: 90, sorter: true },
  { title: '收藏数', dataIndex: 'favoriteCount', width: 90, sorter: true },
  { title: '评论数', dataIndex: 'commentCount', width: 90, sorter: true },
  { title: '热度分', dataIndex: 'hotScore', width: 100, sorter: true },
  { title: '7天点赞', dataIndex: 'recentLikeCount', width: 100 },
  { title: '7天收藏', dataIndex: 'recentFavoriteCount', width: 100 },
]

const statsPagination = computed(() => ({
  current: statsParams.current,
  pageSize: statsParams.pageSize,
  total: statsTotal.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const fetchStats = async () => {
  const res = await getResourceStatsPage({
    current: statsParams.current,
    pageSize: statsParams.pageSize,
    targetType: statsParams.targetType,
    targetId: undefined,
  })
  if (res.data.code === 0 && res.data.data) {
    statsList.value = res.data.data.records ?? []
    statsTotal.value = res.data.data.total ?? 0
  } else {
    message.error('获取资源统计失败，' + res.data.message)
  }
}

const handleStatsTableChange = (page: any) => {
  statsParams.current = page.current
  statsParams.pageSize = page.pageSize
  fetchStats()
}

// ==================== 热门排行 ====================
const topList = ref<API.AdminTopResourceVO[]>([])
const topParams = reactive<API.TopResourceRequest>({
  targetType: undefined,
  period: 'week',
  limit: 10,
})

const topColumns = [
  { title: '排名', dataIndex: 'rank', width: 70 },
  { title: '缩略图', dataIndex: 'targetThumbnail', width: 80 },
  { title: '资源类型', dataIndex: 'targetType', width: 90 },
  { title: '资源ID', dataIndex: 'targetId', width: 90 },
  { title: '资源标题', dataIndex: 'targetTitle', width: 200, ellipsis: true },
  { title: '作者ID', dataIndex: 'userId', width: 100 },
  { title: '点赞', dataIndex: 'likeCount', width: 80 },
  { title: '收藏', dataIndex: 'favoriteCount', width: 80 },
  { title: '评论', dataIndex: 'commentCount', width: 80 },
  { title: '热度分', dataIndex: 'hotScore', width: 100 },
  { title: '周期点赞增量', dataIndex: 'periodLikeDelta', width: 120 },
  { title: '周期收藏增量', dataIndex: 'periodFavoriteDelta', width: 120 },
]

const fetchTop = async () => {
  const res = await getTopResources({ ...topParams })
  if (res.data.code === 0 && res.data.data) {
    topList.value = res.data.data ?? []
  } else {
    message.error('获取热门排行失败，' + res.data.message)
  }
}

// ==================== 趋势分析 ====================
const trendList = ref<API.AdminRITrendVO[]>([])
const trendParams = reactive({
  targetType: undefined as string | undefined,
  startDate: '',
  endDate: '',
})

const trendColumns = [
  { title: '日期', dataIndex: 'date', width: 120 },
  { title: '资源类型', dataIndex: 'targetType', width: 100 },
  { title: '当日点赞', dataIndex: 'likeCount', width: 100 },
  { title: '当日收藏', dataIndex: 'favoriteCount', width: 100 },
  { title: '当日评论', dataIndex: 'commentCount', width: 100 },
  { title: '累计点赞', dataIndex: 'totalLikeCount', width: 100 },
  { title: '累计收藏', dataIndex: 'totalFavoriteCount', width: 100 },
  { title: '累计评论', dataIndex: 'totalCommentCount', width: 100 },
]

const fetchTrend = async () => {
  if (!trendParams.startDate || !trendParams.endDate) {
    message.warning('请选择开始和结束日期')
    return
  }
  const res = await getInteractionTrend({
    targetType: trendParams.targetType,
    startDate: dayjs(trendParams.startDate).format('YYYY-MM-DD'),
    endDate: dayjs(trendParams.endDate).format('YYYY-MM-DD'),
  })
  if (res.data.code === 0 && res.data.data) {
    trendList.value = res.data.data ?? []
  } else {
    message.error('获取趋势数据失败，' + res.data.message)
  }
}

// ==================== 同步计数 ====================
const handleSync = async () => {
  syncLoading.value = true
  try {
    const res = await syncInteractionCount()
    if (res.data.code === 0) {
      message.success('计数同步成功')
    } else {
      message.error('同步失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('同步失败：' + e.message)
  } finally {
    syncLoading.value = false
  }
}

// ==================== Tab 切换 ====================
const handleTabChange = (key: string) => {
  if (key === 'records') fetchRecords()
  else if (key === 'stats') fetchStats()
  else if (key === 'top') fetchTop()
  // trend 需要手动选日期后查询
}

onMounted(() => {
  fetchRecords()
})
</script>

<style scoped>
#interactionManagePage {
  height: calc(100vh - 120px);
  overflow-y: auto;
  scrollbar-width: none;
  -ms-overflow-style: none;
}

#interactionManagePage::-webkit-scrollbar {
  display: none;
}

.hot-score {
  font-weight: 700;
  color: var(--az-accent-strong);
}

.rank-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  border-radius: 8px;
  font-weight: 700;
  font-size: 14px;
  color: var(--az-text-secondary);
  background: rgba(0, 0, 0, 0.04);
}

.rank-badge.rank-top {
  color: #fff;
  background: var(--az-accent-strong);
  box-shadow: 0 4px 12px rgba(95, 127, 109, 0.3);
}

.single-stats-section {
  margin-bottom: 4px;
}

/* ===== 资源统计弹窗 ===== */
.stats-modal-section {
  margin-bottom: 20px;
}

.stats-modal-section:last-child {
  margin-bottom: 0;
}

.stats-modal-section-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--az-text-primary);
  margin-bottom: 12px;
  padding-left: 10px;
  border-left: 3px solid var(--az-accent-strong);
}

.stats-modal-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.stats-modal-item {
  padding: 10px 14px;
  border-radius: 10px;
  background: rgba(0, 0, 0, 0.02);
}

.stats-modal-label {
  display: block;
  font-size: 11px;
  color: var(--az-text-tertiary);
  margin-bottom: 4px;
}

.stats-modal-value {
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  word-break: break-all;
}

.stats-modal-thumbnail {
  margin-top: 12px;
  border-radius: 10px;
  overflow: hidden;
}

.stats-modal-counters {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.stats-counter-card {
  flex: 1;
  min-width: 100px;
  padding: 16px 12px;
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid var(--az-border-subtle);
  text-align: center;
  transition: transform 0.2s ease;
}

.stats-counter-card:hover {
  transform: translateY(-2px);
}

.counter-icon {
  display: block;
  font-size: 20px;
  margin-bottom: 8px;
  color: var(--az-text-tertiary);
}

.counter-value {
  display: block;
  font-size: 24px;
  font-weight: 800;
  color: var(--az-text-primary);
  letter-spacing: -0.02em;
}

.counter-label {
  display: block;
  font-size: 11px;
  color: var(--az-text-tertiary);
  margin-top: 4px;
}

.stats-counter-card.hot {
  border-color: rgba(255, 100, 50, 0.2);
  background: rgba(255, 100, 50, 0.05);
}

.stats-counter-card.hot .counter-value {
  color: #e85d3a;
}

.stats-counter-card.hot .counter-icon {
  color: #e85d3a;
}

.stats-counter-card.trend {
  border-color: rgba(95, 127, 109, 0.2);
  background: rgba(95, 127, 109, 0.05);
}

.stats-counter-card.trend .counter-value {
  color: var(--az-accent-strong);
}

.stats-counter-card.trend .counter-icon {
  color: var(--az-accent-strong);
}
</style>
