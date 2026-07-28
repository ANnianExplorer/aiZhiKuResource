<template>
  <div id="myWorkflowPage" class="az-page">
    <section class="page-heading az-glass">
      <div class="heading-left">
        <h2>我的审批申请</h2>
        <p class="heading-desc">查看和管理你提交的所有审核申请</p>
      </div>
      <div class="heading-stat">
        <span class="stat-number">{{ total }}</span>
        <span class="stat-label">条记录</span>
      </div>
    </section>

    <!-- Tab 切换状态 -->
    <a-tabs v-model:activeKey="activeQueryType" @change="handleTabChange" class="main-tabs">
      <a-tab-pane
        v-for="tab in WF_MY_TABS"
        :key="tab.key"
        :tab="tab.label"
      />
    </a-tabs>

    <!-- 资源类型筛选 -->
    <section class="filter-bar az-glass">
      <a-form layout="inline" :model="searchParams" @finish="doSearch">
        <a-form-item label="资源类型">
          <a-select
            v-model:value="searchParams.bizType"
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
        <a-form-item>
          <a-button type="primary" html-type="submit">搜索</a-button>
        </a-form-item>
      </a-form>
    </section>

    <!-- 卡片列表 -->
    <section class="list-container">
      <a-spin :spinning="loading" tip="加载中...">
        <div v-if="dataList.length > 0" class="workflow-grid">
          <div
            v-for="item in dataList"
            :key="item.id"
            class="wf-card az-glass az-card-hover"
            @click="openDetail(item)"
          >
            <!-- 封面 -->
            <div class="card-cover">
              <img
                v-if="item.resourceThumbnail && isBrowserLoadableUrl(item.resourceThumbnail)"
                :src="item.resourceThumbnail"
                :alt="item.resourceTitle || '资源封面'"
                loading="lazy"
                class="cover-img"
                @error="onCoverError"
              />
              <div v-else class="cover-placeholder">
                <FileOutlined />
              </div>
              <!-- 类型标签 -->
              <span class="type-badge">
                {{ WF_BIZ_TYPE_MAP[item.bizType || ''] || item.bizType }}
              </span>
            </div>

            <!-- 内容 -->
            <div class="card-body">
              <h4 class="card-title">{{ item.resourceTitle || '资源已删除' }}</h4>

              <div class="card-status-row">
                <WorkflowStatusTag :status="item.status || ''" />
                <span
                  v-if="item.status === 'pending' && item.currentStepName"
                  class="step-hint"
                >
                  {{ item.currentStepName }}
                </span>
              </div>

              <div class="card-footer">
                <span class="card-time">{{ formatTime(item.createTime) }}</span>
                <a-popconfirm
                  v-if="item.status === 'pending'"
                  title="确定撤回该申请吗？撤回后资源将恢复到申请前的可见性"
                  ok-text="确定撤回"
                  cancel-text="取消"
                  @confirm.stop="handleRevoke(item)"
                >
                  <a-button
                    type="link"
                    size="small"
                    danger
                    @click.stop
                  >撤回申请</a-button>
                </a-popconfirm>
              </div>
            </div>
          </div>
        </div>

        <!-- 空状态 -->
        <a-empty
          v-else-if="!loading"
          :description="emptyDescription"
        >
          <template v-if="activeQueryType === ''">
            <a-button type="primary" href="/add_picture">上传图片</a-button>
            <a-button style="margin-left: 8px" href="/add_document">上传文档</a-button>
            <a-button style="margin-left: 8px" href="/add_video">上传视频</a-button>
          </template>
        </a-empty>
      </a-spin>

      <!-- 分页 -->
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

    <!-- 详情 Drawer -->
    <WorkflowDetailDrawer
      :visible="detailVisible"
      :instance-id="detailInstanceId"
      viewer-role="applicant"
      @close="detailVisible = false"
      @refreshed="fetchData"
    />
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, computed } from 'vue'
import { message } from 'ant-design-vue'
import { FileOutlined } from '@ant-design/icons-vue'
import { listForApplicant, cancelPendingWorkflow } from '@/api/workflowController'
import { WF_MY_TABS, WF_STATUS_ENUM } from '@/constants/workflow'
import { RESOURCE_TYPE_LABEL } from '@/constants/resource'
import { isBrowserLoadableUrl } from '@/utils/documentCover'
import WorkflowStatusTag from '@/components/workflow/WorkflowStatusTag.vue'
import WorkflowDetailDrawer from '@/components/workflow/WorkflowDetailDrawer.vue'
import defaultLogo from '@/assets/logo.png'
import dayjs from 'dayjs'
import relativeTime from 'dayjs/plugin/relativeTime'
import 'dayjs/locale/zh-cn'

dayjs.extend(relativeTime)
dayjs.locale('zh-cn')

const WF_BIZ_TYPE_MAP: Record<string, string> = {
  picture: RESOURCE_TYPE_LABEL['picture'],
  document: RESOURCE_TYPE_LABEL['document'],
  video: RESOURCE_TYPE_LABEL['video'],
}

// 状态
const loading = ref(false)
const dataList = ref<API.WorkflowInstanceVO[]>([])
const total = ref(0)
const activeQueryType = ref('')

const searchParams = reactive<API.WorkflowMyListRequest>({
  current: 1,
  pageSize: 12,
  queryType: undefined,
  bizType: undefined,
})

// 详情 Drawer
const detailVisible = ref(false)
const detailInstanceId = ref<number>()

// 空状态文案
const emptyDescription = computed(() => {
  const map: Record<string, string> = {
    '': '你还没有提交过审核申请',
    pending: '暂无待审核的申请',
    approved: '暂无已通过的申请',
    rejected: '暂无已拒绝的申请',
    canceled: '暂无已取消的申请',
  }
  return map[activeQueryType.value] || '暂无记录'
})

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).fromNow()
}

const onCoverError = (e: Event) => {
  const img = e.target as HTMLImageElement
  if (!img) return
  img.onerror = null
  img.src = defaultLogo
}

// 数据加载
const fetchData = async () => {
  loading.value = true
  try {
    const params: API.WorkflowMyListRequest = {
      ...searchParams,
      queryType: activeQueryType.value || undefined,
    }
    const res = await listForApplicant(params)
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取申请列表失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const handleTabChange = (key: string) => {
  activeQueryType.value = key
  searchParams.current = 1
  searchParams.bizType = undefined
  fetchData()
}

// 详情
const openDetail = (item: API.WorkflowInstanceVO) => {
  detailInstanceId.value = item.id
  detailVisible.value = true
}

// 撤回
const handleRevoke = async (item: API.WorkflowInstanceVO) => {
  if (!item.bizType || !item.bizId) return
  try {
    const res = await cancelPendingWorkflow({
      bizType: item.bizType,
      bizId: item.bizId,
    })
    if (res.data.code === 0) {
      message.success('已撤回申请')
      fetchData()
    } else {
      message.error('撤回失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('撤回失败：' + (e.message || '网络错误'))
  }
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped>
#myWorkflowPage {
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

/* Tabs */
.main-tabs {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.54);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}

/* 筛选 */
.filter-bar {
  margin-bottom: 18px;
  padding: 18px;
  border-radius: var(--az-radius-lg);
}

/* 卡片网格 */
.list-container {
  min-height: 200px;
}

.workflow-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 16px;
}

.wf-card {
  border-radius: var(--az-radius-lg);
  overflow: hidden;
  cursor: pointer;
  transition:
    transform var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) ease,
    border-color var(--az-duration-base) ease;
}

.wf-card:hover {
  transform: translateY(-6px);
  box-shadow: var(--az-shadow-float);
  border-color: rgba(255, 255, 255, 0.86);
}

.card-cover {
  position: relative;
  width: 100%;
  height: 180px;
  overflow: hidden;
  background: rgba(255, 255, 255, 0.4);
}

.cover-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  background: var(--az-surface-muted);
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

.card-body {
  padding: 14px 16px;
}

.card-title {
  margin: 0 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.card-status-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.step-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.card-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.card-time {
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
  .workflow-grid {
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .page-heading {
    flex-direction: column;
    align-items: flex-start;
    gap: 12px;
  }

  .filter-bar :deep(.ant-form) {
    flex-direction: column;
  }
}
</style>
