<template>
  <div id="myLikesPage" class="az-page">
    <section class="page-heading az-glass">
      <div class="heading-left">
        <h2>我的点赞</h2>
        <p class="heading-desc">浏览你点赞过的所有资源</p>
      </div>
      <div class="heading-stat">
        <span class="stat-number">{{ total }}</span>
        <span class="stat-label">条记录</span>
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
        <a-form-item label="关键词">
          <a-input
            v-model:value="searchParams.searchText"
            placeholder="搜索资源名称"
            allow-clear
            style="width: 220px"
          />
        </a-form-item>
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
        </a-form-item>
      </a-form>
    </section>

    <section class="list-container">
      <a-spin :spinning="loading" tip="加载中...">
        <div v-if="dataList.length" class="like-grid">
          <div
            v-for="item in dataList"
            :key="item.id"
            class="like-card az-glass az-card-hover"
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
        <a-empty v-else description="暂无点赞记录" />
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
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { FileImageOutlined } from '@ant-design/icons-vue'
import { getMyLikes } from '@/api/resourceInteractionController'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const router = useRouter()
const loading = ref(false)
const dataList = ref<API.MyLikeVO[]>([])
const total = ref(0)
const fallbackImg = 'data:image/svg+xml;base64,PHN2ZyB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgeG1sbnM9Imh0dHA6Ly93d3cudzMub3JnLzIwMDAvc3ZnIj48cmVjdCB3aWR0aD0iMjAwIiBoZWlnaHQ9IjIwMCIgZmlsbD0iI2Y1ZjVmNSIvPjx0ZXh0IHg9IjUwJSIgeT0iNTAlIiBkb21pbmFudC1iYXNlbGluZT0ibWlkZGxlIiB0ZXh0LWFuY2hvcj0ibWlkZGxlIiBmaWxsPSIjY2NjIiBmb250LXNpemU9IjE0Ij5ubyBpbWFnZTwvdGV4dD48L3N2Zz4='

const targetTypeMap: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

const searchParams = reactive<API.MyLikeQueryRequest>({
  current: 1,
  pageSize: 12,
  searchText: undefined,
  targetType: undefined,
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

const fetchData = async () => {
  loading.value = true
  try {
    const res = await getMyLikes({ ...searchParams })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取点赞列表失败，' + res.data.message)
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

const goToResource = (item: API.MyLikeVO) => {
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
#myLikesPage {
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

.like-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: 16px;
}

.like-card {
  border-radius: var(--az-radius-lg);
  overflow: hidden;
  cursor: pointer;
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease,
    border-color var(--az-duration-base) ease;
}

.like-card:hover {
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

@media (max-width: 640px) {
  .like-grid {
    grid-template-columns: repeat(2, 1fr);
    gap: 12px;
  }

  .page-heading {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }
}
</style>
