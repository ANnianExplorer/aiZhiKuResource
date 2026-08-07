<template>
  <div id="contentViolationLogManagePage" class="az-page">
    <a-flex justify="space-between" align="center">
      <h2>违规日志</h2>
    </a-flex>

    <!-- 搜索表单（筛选维度对齐后端 ContentViolationLogQueryRequest） -->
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
          style="min-width: 180px"
          @press-enter="doSearch"
        />
      </a-form-item>

      <a-form-item label="风险等级">
        <a-select
          v-model:value="searchForm.riskLevel"
          placeholder="全部"
          allow-clear
          style="min-width: 110px"
          :options="RISK_LEVEL_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="扫描类型">
        <a-select
          v-model:value="searchForm.scanType"
          placeholder="全部"
          allow-clear
          style="min-width: 130px"
          :options="SCAN_TYPE_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="处置动作">
        <a-select
          v-model:value="searchForm.handledAction"
          placeholder="全部"
          allow-clear
          style="min-width: 120px"
          :options="HANDLED_ACTION_OPTIONS"
        />
      </a-form-item>

      <a-form-item label="恢复状态">
        <a-select
          v-model:value="searchForm.restored"
          placeholder="全部"
          allow-clear
          style="min-width: 110px"
          :options="RESTORED_OPTIONS"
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

    <!-- 违规日志表格 -->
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
            <a-tag size="small">{{ BIZ_TYPE_MAP[record.targetType || ''] || record.targetType }}</a-tag>
            <span>#{{ record.targetId }}</span>
          </span>
        </template>

        <!-- 属主 -->
        <template v-if="column.dataIndex === 'userName'">
          {{ record.userName || `用户#${record.userId}` }}
        </template>

        <!-- 风险等级 -->
        <template v-if="column.dataIndex === 'riskLevel'">
          <a-tag :color="record.riskLevel === 'block' ? 'error' : 'warning'" size="small">
            {{ RISK_LEVEL_MAP[record.riskLevel || ''] || record.riskLevel }}
          </a-tag>
        </template>

        <!-- 违规标签 -->
        <template v-if="column.dataIndex === 'riskLabels'">
          <a-space v-if="record.riskLabels?.length" wrap size="4">
            <a-tag
              v-for="(label, i) in record.riskLabels"
              :key="i"
              color="red"
              size="small"
            >{{ label }}</a-tag>
          </a-space>
          <span v-else>-</span>
        </template>

        <!-- 子标签（IMS 判定原因细节，如 WomenSexyLeg） -->
        <template v-if="column.dataIndex === 'subLabel'">
          <span v-if="record.subLabel" :title="`IMS 子标签：${record.subLabel}`">{{ record.subLabel }}</span>
          <span v-else>-</span>
        </template>

        <!-- 置信度（IMS 判定原因细节，0~1 → 百分比） -->
        <template v-if="column.dataIndex === 'score'">
          <span v-if="record.score != null">{{ (record.score * 100).toFixed(1) }}%</span>
          <span v-else>-</span>
        </template>

        <!-- 处置动作 -->
        <template v-if="column.dataIndex === 'handledAction'">
          <a-tag size="small" color="orange">
            {{ HANDLED_ACTION_MAP[record.handledAction || ''] || record.handledAction }}
          </a-tag>
        </template>

        <!-- 恢复状态 -->
        <template v-if="column.dataIndex === 'restored'">
          <a-tag v-if="record.restored" color="success" size="small" :title="`恢复时间：${formatTime(record.restoredAt)}`">
            已恢复
          </a-tag>
          <a-tag v-else color="default" size="small">未恢复</a-tag>
        </template>

        <!-- 处置时间 -->
        <template v-if="column.dataIndex === 'handledAt'">
          {{ formatTime(record.handledAt) }}
        </template>

        <!-- 操作：详情（所有记录）+ 恢复（仅审核不通过处置且未恢复的记录） -->
        <template v-if="column.dataIndex === 'actions'">
          <a-space>
            <a-button type="link" size="small" @click="openDetail(record)">详情</a-button>
            <a-popconfirm
              v-if="record.handledAction === 'reject_mark' && !record.restored"
              title="确定恢复该违规资源？恢复后资源重新上架。"
              ok-text="恢复"
              cancel-text="取消"
              @confirm="handleRestore(record)"
            >
              <a-button type="link" size="small" style="color: var(--az-accent-strong)">恢复</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>

    <!-- 详情抽屉（资源内容 + 判定明细 + 处置信息；VO 字段已带全，零额外请求） -->
    <a-drawer
      :open="detailVisible"
      :title="null"
      placement="right"
      :width="520"
      :destroy-on-close="true"
      @close="detailVisible = false"
    >
      <template v-if="detail">
        <div class="detail-header">
          <h3>违规日志 #{{ detail.id }}</h3>
          <div class="detail-meta">
            <a-tag size="small">{{ BIZ_TYPE_MAP[detail.targetType || ''] || detail.targetType }}</a-tag>
            <span>资源 #{{ detail.targetId }}</span>
            <span>{{ formatTime(detail.handledAt) }}</span>
          </div>
        </div>

        <!-- 资源内容（违规内容识别：缩略图 + 标题） -->
        <div class="detail-section-title">违规资源</div>
        <div class="resource-preview">
          <img
            v-if="detail.resourceThumbnail"
            :src="detail.resourceThumbnail"
            class="resource-preview-img"
            alt=""
          />
          <div v-else class="resource-preview-img placeholder">无预览</div>
          <div class="resource-preview-meta">
            <div class="resource-preview-title">{{ detail.resourceTitle || '未知资源' }}</div>
            <div class="resource-preview-sub">属主：{{ detail.userName || `用户#${detail.userId}` }}</div>
            <div class="resource-preview-sub">类型：{{ BIZ_TYPE_MAP[detail.targetType || ''] || detail.targetType }} #{{ detail.targetId }}</div>
          </div>
        </div>

        <!-- IMS 判定明细 -->
        <div class="detail-section-title">IMS 判定明细</div>
        <div class="detail-row"><span class="detail-label">风险等级</span>
          <a-tag :color="detail.riskLevel === 'block' ? 'error' : 'warning'" size="small">
            {{ RISK_LEVEL_MAP[detail.riskLevel || ''] || detail.riskLevel }}
          </a-tag>
        </div>
        <div class="detail-row"><span class="detail-label">违规标签</span>
          <a-space v-if="detail.riskLabels?.length" wrap size="4">
            <a-tag v-for="(label, i) in detail.riskLabels" :key="i" color="red" size="small">{{ label }}</a-tag>
          </a-space>
          <span v-else>-</span>
        </div>
        <div class="detail-row"><span class="detail-label">子标签</span><span>{{ detail.subLabel || '-' }}</span></div>
        <div class="detail-row"><span class="detail-label">置信度</span>
          <span>{{ detail.score != null ? (detail.score * 100).toFixed(1) + '%' : '-' }}</span>
        </div>
        <div class="detail-row"><span class="detail-label">扫描类型</span>
          <span>{{ SCAN_TYPE_MAP[detail.scanType || ''] || detail.scanType }}</span>
        </div>
        <div class="detail-row"><span class="detail-label">IMS 请求 ID</span>
          <span class="detail-request-id">{{ detail.imsRequestId || '-' }}</span>
        </div>

        <!-- 处置信息 -->
        <div class="detail-section-title">处置信息</div>
        <div class="detail-row"><span class="detail-label">处置动作</span>
          <a-tag size="small" color="orange">
            {{ HANDLED_ACTION_MAP[detail.handledAction || ''] || detail.handledAction }}
          </a-tag>
        </div>
        <div class="detail-row"><span class="detail-label">处置时间</span><span>{{ formatTime(detail.handledAt) }}</span></div>
        <div class="detail-row"><span class="detail-label">恢复状态</span>
          <a-tag v-if="detail.restored" color="success" size="small" :title="`恢复时间：${formatTime(detail.restoredAt)}`">已恢复</a-tag>
          <a-tag v-else color="default" size="small">未恢复</a-tag>
        </div>
      </template>
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { page, restore } from '@/api/adminContentViolationController'
import { RESOURCE_TYPE_OPTIONS, RESOURCE_TYPE_ADMIN_ROUTE_PREFIX } from '@/constants/resource'
import dayjs from 'dayjs'

const route = useRoute()
const router = useRouter()

// ── 常量（对齐后端枚举：ContentSafetyConstant / ContentViolationActionEnum）──
const BIZ_TYPE_MAP: Record<string, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
}

const RISK_LEVEL_MAP: Record<string, string> = {
  block: '违规封禁',
  review: '待人工复核',
}
const RISK_LEVEL_OPTIONS = Object.keys(RISK_LEVEL_MAP).map((value) => ({
  label: RISK_LEVEL_MAP[value],
  value,
}))

const SCAN_TYPE_MAP: Record<string, string> = {
  image: '图片扫描',
  video_cover: '视频封面',
  video_frame: '视频关键帧',
}
const SCAN_TYPE_OPTIONS = Object.keys(SCAN_TYPE_MAP).map((value) => ({
  label: SCAN_TYPE_MAP[value],
  value,
}))

const HANDLED_ACTION_MAP: Record<string, string> = {
  // ⚠️ 2026-08-07 处置语义变更（用户决策）：违规资源不再软删，改为标记"审核不通过"（reviewStatus=REJECT）
  reject_mark: '审核不通过',
  soft_delete: '软删下架', // 历史数据兼容（已回填 reject_mark）
  quarantine: '隔离',
  notify_only: '仅通知',
}
const HANDLED_ACTION_OPTIONS = Object.keys(HANDLED_ACTION_MAP).map((value) => ({
  label: HANDLED_ACTION_MAP[value],
  value,
}))

// 恢复状态筛选：默认"未恢复"——管理端主要处理待恢复违规
const RESTORED_OPTIONS = [
  { label: '未恢复', value: false },
  { label: '已恢复', value: true },
]

// ── 搜索表单 ──
const searchForm = reactive<API.ContentViolationLogQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  targetType: undefined,
  targetId: undefined, // 字符串（雪花 ID 精度保护），后端 Long 反序列化接受数字字符串
  riskLevel: undefined,
  scanType: undefined,
  handledAction: undefined,
  restored: undefined, // ⚠️ 2026-08-07 用户要求：无默认筛选，默认展示全部（含已恢复）
  startTime: undefined,
  endTime: undefined,
})

const timeRange = ref<[string, string] | null>(null)
const dataList = ref<API.ContentViolationLogVO[]>([])
const loading = ref(false)
const total = ref(0)

// ── 详情抽屉（VO 字段全量，无需额外请求）──
const detailVisible = ref(false)
const detail = ref<API.ContentViolationLogVO | null>(null)

const openDetail = (record: API.ContentViolationLogVO) => {
  detail.value = record
  detailVisible.value = true
}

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
  { title: '属主', dataIndex: 'userName', key: 'userName', width: 120 },
  { title: '扫描类型', dataIndex: 'scanType', key: 'scanType', width: 110 },
  { title: '风险等级', dataIndex: 'riskLevel', key: 'riskLevel', width: 100 },
  { title: '违规标签', dataIndex: 'riskLabels', key: 'riskLabels', width: 180 },
  { title: '子标签', dataIndex: 'subLabel', key: 'subLabel', width: 130 },
  { title: '置信度', dataIndex: 'score', key: 'score', width: 90 },
  { title: '处置动作', dataIndex: 'handledAction', key: 'handledAction', width: 110 },
  { title: '状态', dataIndex: 'restored', key: 'restored', width: 100 },
  { title: '处置时间', dataIndex: 'handledAt', key: 'handledAt', width: 160 },
  { title: '操作', dataIndex: 'actions', key: 'actions', width: 90, fixed: 'right' },
]

const formatTime = (time?: string) => {
  if (!time) return '-'
  return dayjs(time).format('YYYY-MM-DD HH:mm')
}

// ── 数据加载 ──
const fetchData = async () => {
  loading.value = true
  try {
    const res = await page({
      current: searchForm.current,
      pageSize: searchForm.pageSize,
      sortField: searchForm.sortField,
      sortOrder: searchForm.sortOrder,
      targetType: searchForm.targetType,
      targetId: searchForm.targetId as unknown as number, // 运行时为字符串（雪花 ID），断言仅过 TS
      riskLevel: searchForm.riskLevel,
      scanType: searchForm.scanType,
      handledAction: searchForm.handledAction,
      restored: searchForm.restored,
      startTime: searchForm.startTime,
      endTime: searchForm.endTime,
    })
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取违规日志失败：' + res.data.message)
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
    riskLevel: undefined,
    scanType: undefined,
    handledAction: undefined,
    restored: undefined,
    startTime: undefined,
    endTime: undefined,
  })
  timeRange.value = null
  doSearch()
}

const handleTableChange = (pag: { current: number; pageSize: number }) => {
  searchForm.current = pag.current
  searchForm.pageSize = pag.pageSize
  fetchData()
}

const onTimeRangeChange = (_: any, dateStrings: [string, string]) => {
  searchForm.startTime = dateStrings[0] ? dateStrings[0] + ' 00:00:00' : undefined
  searchForm.endTime = dateStrings[1] ? dateStrings[1] + ' 23:59:59' : undefined
}

// ── 误判恢复（后端校验：soft_delete 且未恢复过；恢复后资源重新上架）──
// 点击资源 → 跳对应资源管理页并按 ID 预筛（各页 onMounted 读 ?id=；雪花 ID 字符串直传防精度丢失）
// spaceId 非空时一并携带 → 管理页自动切"私有空间" tab 并限定该空间查询
const goResourceManage = (record: API.ContentViolationLogVO) => {
  if (!record.targetType || !record.targetId) return
  const path = RESOURCE_TYPE_ADMIN_ROUTE_PREFIX[record.targetType] || '/admin/videoManage'
  const query: Record<string, string> = { id: String(record.targetId) }
  if (record.spaceId != null) {
    query.spaceId = String(record.spaceId)
  }
  router.push({ path, query })
}

const handleRestore = async (record: API.ContentViolationLogVO) => {
  if (!record.id) return
  try {
    const res = await restore({ logId: record.id })
    if (res.data.code === 0) {
      message.success('已恢复该资源')
      fetchData()
    } else {
      message.error('恢复失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('操作失败：' + (e.message || '网络错误'))
  }
}

// 支持从其他页面跳转预筛（如 ?targetType=picture&targetId=xxx）
watch(
  () => route.query,
  () => {
    const qType = route.query.targetType
    const qId = route.query.targetId
    searchForm.targetType = typeof qType === 'string' && qType ? qType : undefined
    searchForm.targetId = typeof qId === 'string' && /^\d+$/.test(qId) ? qId : undefined
    fetchData()
  },
  { immediate: true },
)
</script>

<style scoped>
#contentViolationLogManagePage {
  padding-bottom: 24px;
}

.resource-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  color: var(--az-accent-strong);
  font-weight: 600;
}

.resource-link:hover {
  opacity: 0.75;
  text-decoration: underline;
}

/* ── 详情抽屉 ── */
.detail-header h3 {
  margin: 0 0 8px;
}

.detail-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  color: var(--az-text-tertiary);
  font-size: 13px;
}

.detail-section-title {
  margin: 20px 0 10px;
  font-size: 13px;
  font-weight: 800;
  color: var(--az-text-tertiary);
  letter-spacing: 0.06em;
}

.resource-preview {
  display: flex;
  gap: 14px;
  padding: 14px;
  border-radius: 16px;
  background: rgba(255, 255, 255, 0.6);
  border: 1px solid var(--az-border-subtle);
}

.resource-preview-img {
  width: 120px;
  height: 120px;
  border-radius: 12px;
  object-fit: cover;
  flex-shrink: 0;
  background: rgba(0, 0, 0, 0.05);
}

.resource-preview-img.placeholder {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  color: var(--az-text-tertiary);
}

.resource-preview-meta {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}

.resource-preview-title {
  font-size: 15px;
  font-weight: 700;
  line-height: 1.5;
}

.resource-preview-sub {
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.detail-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 0;
  border-bottom: 1px dashed var(--az-border-subtle);
}

.detail-label {
  width: 88px;
  flex-shrink: 0;
  color: var(--az-text-tertiary);
  font-size: 13px;
}

.detail-request-id {
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 12px;
  word-break: break-all;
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
</style>
