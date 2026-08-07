<template>
  <div id="aiAuditRecordManagePage" class="az-page">
    <a-flex justify="space-between" align="center">
      <h2>AI 审核记录</h2>
      <a-button type="primary" shape="round" @click="goStats">
        <template #icon><BarChartOutlined /></template>
        审核统计
      </a-button>
    </a-flex>

    <!-- 搜索表单 -->
    <a-form
      layout="inline"
      :model="searchForm"
      @finish="doSearch"
      class="search-form"
    >
      <a-form-item label="资源类型">
        <a-select
          v-model:value="searchForm.targetType"
          placeholder="全部"
          allow-clear
          style="min-width: 100px"
          :options="RESOURCE_TYPE_OPTIONS"
        />
      </a-form-item>

      <!-- 资源 ID 筛选：雪花 ID 超 JS 安全整数（2^53），保持字符串传输（Number() 精度丢失），Spring 反序列化 Long 接受数字字符串 -->
      <a-form-item label="资源 ID">
        <a-input
          v-model:value="searchForm.targetId"
          placeholder="资源 ID（精确匹配）"
          allow-clear
          style="width: 170px"
        />
      </a-form-item>

      <a-form-item label="最终裁决">
        <a-select
          v-model:value="searchForm.finalVerdict"
          placeholder="全部"
          allow-clear
          style="min-width: 120px"
          :options="AI_VERDICT_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="预审阶段">
        <a-select
          v-model:value="searchForm.auditPhase"
          placeholder="全部"
          allow-clear
          style="min-width: 120px"
          :options="AI_PHASE_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="状态">
        <a-select
          v-model:value="searchForm.status"
          placeholder="全部"
          allow-clear
          style="min-width: 100px"
          :options="AI_RECORD_STATUS_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="空间范围">
        <a-select
          v-model:value="searchForm.spaceScope"
          placeholder="不限"
          allow-clear
          style="min-width: 120px"
          :options="AI_SPACE_SCOPE_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="关键词">
        <a-input
          v-model:value="searchForm.searchText"
          placeholder="AI 预审报告全文"
          allow-clear
          style="width: 180px"
        />
      </a-form-item>

      <a-form-item label="时间范围">
        <a-range-picker
          v-model:value="timeRange"
          format="YYYY-MM-DD"
          :placeholder="['开始日期', '结束日期']"
          @change="onTimeRangeChange"
          style="min-width: 220px"
        />
      </a-form-item>

      <a-form-item>
        <a-button type="primary" html-type="submit">搜索</a-button>
        <a-button style="margin-left: 8px" @click="doReset">重置</a-button>
      </a-form-item>
    </a-form>

    <!-- 记录表格 -->
    <a-table
      :columns="tableColumns"
      :data-source="dataList"
      :pagination="pagination"
      :loading="loading"
      :scroll="{ x: 'max-content' }"
      @change="handleTableChange"
      row-key="id"
    >
      <template #bodyCell="{ column, record }">
        <!-- 资源（点击跳转对应资源管理页并按 ID 预筛） -->
        <template v-if="column.dataIndex === 'resource'">
          <span class="resource-link" title="跳转到对应资源管理页" @click="goResourceManage(record)">
            <a-tag size="small">{{ AI_BIZ_TYPE_MAP[record.bizType || ''] || record.bizType }}</a-tag>
            <span>#{{ record.bizId }}</span>
          </span>
        </template>

        <!-- 最终裁决 -->
        <template v-if="column.dataIndex === 'finalVerdict'">
          <a-tag v-if="record.finalVerdict" :color="AI_VERDICT_COLOR_MAP[record.finalVerdict] || 'default'">
            {{ AI_VERDICT_MAP[record.finalVerdict] || record.finalVerdict }}
          </a-tag>
          <a-tag v-if="record.avgConfidence != null" color="purple" size="small">
            置信度 {{ record.avgConfidence }}
          </a-tag>
        </template>

        <!-- 预审阶段 -->
        <template v-if="column.dataIndex === 'auditPhase'">
          {{ AI_PHASE_MAP[record.auditPhase || ''] || record.auditPhase || '-' }}
        </template>

        <!-- 空间归属 -->
        <template v-if="column.dataIndex === 'spaceName'">
          <a-tag v-if="record.spaceName" color="blue">{{ record.spaceName }}</a-tag>
          <a-tag v-else color="default">公共库</a-tag>
        </template>

        <!-- 状态 -->
        <template v-if="column.dataIndex === 'status'">
          <a-tag :color="record.status === 'failed' ? 'error' : 'success'" size="small">
            {{ AI_RECORD_STATUS_MAP[record.status || ''] || record.status }}
          </a-tag>
        </template>

        <!-- 审核时间 -->
        <template v-if="column.dataIndex === 'createTime'">
          {{ formatTime(record.createTime) }}
        </template>

        <!-- 操作 -->
        <template v-if="column.dataIndex === 'actions'">
          <a-button type="link" size="small" @click="openDetail(record)">详情</a-button>
        </template>
      </template>
    </a-table>

    <!-- 详情抽屉（完整记录 + Agent 明细，列表接口列裁剪后全文走 getDetail） -->
    <a-drawer
      :open="detailVisible"
      :title="null"
      placement="right"
      :width="640"
      :destroy-on-close="true"
      @close="detailVisible = false"
    >
      <a-spin :spinning="detailLoading">
        <template v-if="detail">
          <div class="detail-header">
            <h3>AI 审核记录 #{{ detail.id }}</h3>
            <div class="detail-meta">
              <a-tag size="small">{{ AI_BIZ_TYPE_MAP[detail.bizType || ''] || detail.bizType }}</a-tag>
              <span>资源 #{{ detail.bizId }}</span>
              <a-tag v-if="detail.spaceName" color="blue" size="small">{{ detail.spaceName }}</a-tag>
              <a-tag v-else color="default" size="small">公共库</a-tag>
              <span>{{ AI_PHASE_MAP[detail.auditPhase || ''] || detail.auditPhase }}</span>
              <span>{{ formatTime(detail.createTime) }}</span>
            </div>
          </div>

          <div class="detail-verdict">
            <a-tag v-if="detail.finalVerdict" :color="AI_VERDICT_COLOR_MAP[detail.finalVerdict] || 'default'">
              {{ AI_VERDICT_MAP[detail.finalVerdict] || detail.finalVerdict }}
            </a-tag>
            <a-tag v-if="detail.avgConfidence != null" color="purple">平均置信度 {{ detail.avgConfidence }}</a-tag>
            <a-tag :color="detail.status === 'failed' ? 'error' : 'success'" size="small">
              {{ AI_RECORD_STATUS_MAP[detail.status || ''] || detail.status }}
            </a-tag>
          </div>

          <!-- 风险点 -->
          <template v-if="detail.riskPoints?.length">
            <div class="detail-section-title">风险点</div>
            <div class="risk-points">
              <a-tag
                v-for="(p, i) in detail.riskPoints"
                :key="i"
                color="red"
                style="margin-bottom: 4px"
              >{{ p }}</a-tag>
            </div>
          </template>

          <!-- AI 预审报告全文 -->
          <template v-if="detail.aiSummary">
            <div class="detail-section-title">AI 预审报告</div>
            <pre class="detail-summary">{{ detail.aiSummary }}</pre>
          </template>

          <!-- Agent 明细 -->
          <div class="detail-section-title">Agent 结论明细</div>
          <AiAuditAgentCards :details="detail.details || []" />
        </template>
      </a-spin>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed, watch } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { BarChartOutlined } from '@ant-design/icons-vue'
import { listByPage, detail as getDetail } from '@/api/adminAiAuditController'
import { AI_VERDICT_MAP, AI_VERDICT_COLOR_MAP, AI_VERDICT_OPTIONS, AI_PHASE_MAP, AI_PHASE_OPTIONS, AI_RECORD_STATUS_MAP, AI_RECORD_STATUS_OPTIONS } from '@/constants/aiAudit'
import { RESOURCE_TYPE_OPTIONS, RESOURCE_TYPE_ADMIN_ROUTE_PREFIX } from '@/constants/resource'
import AiAuditAgentCards from '@/components/aiAudit/AiAuditAgentCards.vue'
import dayjs from 'dayjs'

const router = useRouter()
const route = useRoute()

// 空间范围筛选（复用工作流空间范围语义：public=公共库 space=团队空间）
const AI_SPACE_SCOPE_OPTIONS = [
  { label: '不限', value: undefined },
  { label: '公共库', value: 'public' },
  { label: '团队空间', value: 'space' },
]

const AI_BIZ_TYPE_MAP: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

// ⚠️ 雪花 ID 超 JS Number.MAX_SAFE_INTEGER（2^53），必须字符串传输——targetId 覆盖为 string（后端 Long 接受数字字符串）
type AuditRecordSearchForm = Omit<API.AiAuditRecordQueryRequest, 'targetId'> & { targetId?: string }

// 搜索表单（对齐 AiAuditRecordQueryRequest；排序白名单仅 createTime/updateTime）
const searchForm = reactive<AuditRecordSearchForm>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  targetType: undefined,
  targetId: undefined,
  finalVerdict: undefined,
  auditPhase: undefined,
  status: undefined,
  spaceScope: undefined,
  searchText: undefined,
  startTime: undefined,
  endTime: undefined,
})

const timeRange = ref<[string, string] | null>(null)
const dataList = ref<API.AiAuditRecordVO[]>([])
const loading = ref(false)
const total = ref(0)

const pagination = computed(() => ({
  current: searchForm.current ?? 1,
  pageSize: searchForm.pageSize ?? 10,
  total: total.value,
  showSizeChanger: true,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const tableColumns = [
  { title: 'ID', dataIndex: 'id', key: 'id', width: 90 },
  { title: '资源', dataIndex: 'resource', key: 'resource', width: 140 },
  { title: '预审阶段', dataIndex: 'auditPhase', key: 'auditPhase', width: 110 },
  { title: '最终裁决', dataIndex: 'finalVerdict', key: 'finalVerdict', width: 170 },
  { title: '所属空间', dataIndex: 'spaceName', key: 'spaceName', width: 130 },
  { title: '用户 ID', dataIndex: 'userId', key: 'userId', width: 90 },
  { title: '状态', dataIndex: 'status', key: 'status', width: 90 },
  { title: '审核时间', dataIndex: 'createTime', key: 'createTime', width: 160 },
  { title: '操作', dataIndex: 'actions', key: 'actions', width: 80, fixed: 'right' },
]

const formatTime = (time?: string) => {
  if (!time) return ''
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

const fetchData = async () => {
  loading.value = true
  try {
    const res = await listByPage({
      current: searchForm.current,
      pageSize: searchForm.pageSize,
      sortField: searchForm.sortField,
      sortOrder: searchForm.sortOrder,
      targetType: searchForm.targetType,
      // 运行时为字符串（雪花 ID 精度），断言仅过 TS 类型；Spring 反序列化 Long 接受数字字符串
      targetId: searchForm.targetId as unknown as number,
      finalVerdict: searchForm.finalVerdict,
      auditPhase: searchForm.auditPhase,
      status: searchForm.status,
      spaceScope: searchForm.spaceScope,
      searchText: searchForm.searchText,
      startTime: searchForm.startTime,
      endTime: searchForm.endTime,
    })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取记录失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const doSearch = () => {
  // 资源 ID 输入校验：仅接受纯数字（避免非数字字符串隐式转换为 0 查空）
  if (searchForm.targetId && !/^\d+$/.test(searchForm.targetId)) {
    message.warning('资源 ID 必须为数字')
    return
  }
  searchForm.current = 1
  fetchData()
}

const doReset = () => {
  Object.assign(searchForm, {
    targetType: undefined,
    targetId: undefined,
    finalVerdict: undefined,
    auditPhase: undefined,
    status: undefined,
    spaceScope: undefined,
    searchText: undefined,
    startTime: undefined,
    endTime: undefined,
  })
  timeRange.value = null
  doSearch()
}

const handleTableChange = (pag: { current: number; pageSize: number }, _filter: unknown, sorter: { field?: string; order?: string }) => {
  searchForm.current = pag.current
  searchForm.pageSize = pag.pageSize
  // 排序切换（排序白名单 createTime/updateTime，后端校验兜底）
  if (sorter?.field && typeof sorter.field === 'string') {
    searchForm.sortField = sorter.field
    searchForm.sortOrder = sorter.order === 'ascend' ? 'ascend' : 'descend'
  }
  fetchData()
}

const onTimeRangeChange = (_: any, dateStrings: [string, string]) => {
  searchForm.startTime = dateStrings[0] ? dateStrings[0] + ' 00:00:00' : undefined
  searchForm.endTime = dateStrings[1] ? dateStrings[1] + ' 23:59:59' : undefined
}

// 详情抽屉
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<API.AiAuditRecordVO | null>(null)

const openDetail = async (record: API.AiAuditRecordVO) => {
  detailVisible.value = true
  if (record.id == null) return
  detailLoading.value = true
  try {
    const res = await getDetail({ recordId: record.id })
    if (res.data.code === 0 && res.data.data) {
      detail.value = res.data.data
    } else {
      message.error('获取详情失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    detailLoading.value = false
  }
}

const goStats = () => {
  router.push('/admin/aiAudit/stats')
}

// 点击资源 → 跳对应资源管理页并按 ID 预筛（各页 onMounted 读 ?id=；雪花 ID 字符串直传防精度丢失）
// spaceId 非空时一并携带 → 管理页自动切"私有空间" tab 并限定该空间查询
const goResourceManage = (record: API.AiAuditRecordVO) => {
  if (!record.bizType || !record.bizId) return
  const path = RESOURCE_TYPE_ADMIN_ROUTE_PREFIX[record.bizType] || '/admin/videoManage'
  const query: Record<string, string> = { id: String(record.bizId) }
  if (record.spaceId != null) {
    query.spaceId = String(record.spaceId)
  }
  router.push({ path, query })
}

// 支持从工作流 AI 预审列跳转预筛：?targetType=picture&targetId=xxx
// ⚠️ 必须 watch 而非 onMounted：记录页组件已挂载后再次从工作流跳转（同路由不同 query）时 onMounted 不触发，
// 预筛会失效。watch immediate 同时覆盖首次挂载与后续跳转。
watch(
  () => route.query,
  () => {
    const qType = route.query.targetType
    const qId = route.query.targetId
    searchForm.targetType = typeof qType === 'string' && qType ? qType : undefined
    // ⚠️ 雪花 ID（如 2085595395973128193）超 JS Number.MAX_SAFE_INTEGER（2^53）——
    // Number() 转换会精度丢失，后端按错误 ID 查不到记录。保持字符串直传（Spring 反序列化 Long 接受数字字符串）
    searchForm.targetId = typeof qId === 'string' && /^\d+$/.test(qId) ? qId : undefined
    fetchData()
  },
  { immediate: true },
)
</script>

<style scoped>
#aiAuditRecordManagePage {
  padding-bottom: 24px;
}

.search-form {
  padding: 16px;
  margin-bottom: 16px;
  border-radius: var(--az-radius-lg);
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  flex-wrap: wrap;
  gap: 8px 0;
}

.detail-header h3 {
  margin: 0 0 6px;
}

/* 资源列可点击跳转 */
.resource-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: var(--az-accent-strong);
  font-weight: 600;
  transition: opacity 0.15s;
}
.resource-link:hover {
  opacity: 0.75;
  text-decoration: underline;
}

.detail-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12.5px;
  color: var(--az-text-secondary);
}

.detail-verdict {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin: 12px 0 0;
}

.detail-section-title {
  font-size: 13px;
  font-weight: 700;
  color: var(--az-text-primary);
  margin: 14px 0 6px;
  padding-left: 8px;
  border-left: 3px solid var(--az-accent-strong);
}

.risk-points {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.detail-summary {
  margin: 0;
  padding: 10px 12px;
  border-radius: var(--az-radius-md, 8px);
  background: rgba(0, 0, 0, 0.03);
  border: 1px solid var(--az-border-subtle);
  font-size: 12.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 260px;
  overflow: auto;
  color: var(--az-text-secondary);
}
</style>
