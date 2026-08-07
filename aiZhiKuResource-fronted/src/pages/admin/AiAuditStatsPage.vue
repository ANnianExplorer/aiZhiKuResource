<template>
  <div id="aiAuditStatsPage" class="az-page">
    <a-flex justify="space-between" align="center">
      <h2>AI 审核统计</h2>
      <!-- 时间范围胶囊切换（az-pill 风格，选中主题绿滑块） -->
      <div class="days-pills">
        <button
          v-for="opt in daysOptions"
          :key="opt.value"
          class="days-pill"
          :class="{ active: String(days) === opt.value }"
          @click="onDaysChange(opt.value)"
        >
          {{ opt.label }}
        </button>
      </div>
    </a-flex>

    <!-- 阈值调优方法论（a-alert 形态 + 项目绿色系定制：antd 默认蓝底/12px 小字是丑的根源） -->
    <a-alert type="info" show-icon class="methodology-alert">
      <template #message>
        <span class="methodology-title">调阈值方法论</span>
        <span class="methodology-sub">上线运行 2 周后依据本面板数据决定是否调整阈值，不做 A/B 灰度</span>
      </template>
      <template #description>
        <ul class="methodology-list">
          <li>若 <code>转人工 / 总数 &gt; 40%</code> → 阈值可能过严（<code>0.85</code> 试跑）</li>
          <li>若 <code>自动拒绝 → 人工 override</code> 率 &gt; 10% → 阈值过松（<code>0.92</code> 试跑）</li>
          <li>若某 Agent 的 block 率显著高于其他两个 → 该 Agent prompt 需要迭代</li>
          <li>调整方式：改 <code>application.yml</code> 的 <code>aizhiku.ai.audit.auto-approve-threshold</code>（唯一接线键，同时覆盖 approve/reject 两个方向）→ 重启生效；本期不做动态配置</li>
        </ul>
      </template>
    </a-alert>

    <div class="chart-grid">
      <!-- 图1：每日 verdict 分布 stacked bar -->
      <a-card title="每日裁决分布" class="chart-card">
        <v-chart :option="verdictBarOption" style="height: 300px" :loading="loading" />
      </a-card>

      <!-- 图2：置信度分桶趋势 line -->
      <a-card title="置信度分桶趋势" class="chart-card">
        <v-chart :option="confidenceLineOption" style="height: 300px" :loading="loading" />
      </a-card>

      <!-- 图4：置信度 × 最终裁决交叉分析（窗口汇总 grouped bar，回答"阈值合不合理"） -->
      <a-card title="置信度 × 最终裁决交叉分析" class="chart-card">
        <v-chart :option="crossBarOption" style="height: 300px" :loading="loading" />
      </a-card>

      <!-- 图3：各 Agent 拦截统计 table（与图4 并排） -->
      <a-card title="各 Agent 结论统计" class="chart-card">
        <a-table
          :columns="agentColumns"
          :data-source="agentRows"
          :pagination="false"
          :loading="loading"
          size="small"
          row-key="agentName"
          :scroll="{ x: 'max-content' }"
        >
        <template #bodyCell="{ column, record }">
          <template v-if="column.dataIndex === 'agentName'">
            {{ AI_AGENT_NAME_MAP[record.agentName || ''] || record.agentName || '未知 Agent' }}
            <a-tag v-if="record.agentName === AI_DECISION_AGENT_NAME" color="purple" size="small" style="margin-left: 4px">最终裁决</a-tag>
          </template>
          <template v-else-if="column.dataIndex === 'total'">
            <b>{{ record.total ?? 0 }}</b>
          </template>
          <template v-else-if="column.dataIndex === 'passRate'">
            {{ record.total ? ((record.pass ?? 0) / record.total * 100).toFixed(1) + '%' : '-' }}
          </template>
        </template>
      </a-table>
      </a-card>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { message } from 'ant-design-vue'
import VChart from 'vue-echarts'
import 'echarts'
import { stats } from '@/api/adminAiAuditController'
import { AI_AGENT_NAME_MAP, AI_DECISION_AGENT_NAME } from '@/constants/aiAudit'

const days = ref(7)
const daysOptions = [
  { label: '近 7 天', value: '7' },
  { label: '近 14 天', value: '14' },
  { label: '近 30 天', value: '30' },
]

const loading = ref(false)
const dailyStats = ref<API.DailyStat[]>([])
const agentStats = ref<API.AgentStat[]>([])

// 裁决配色（与 WF_AI_VERDICT_MAP 语义一致）
const VERDICT_COLOR: Record<string, string> = {
  auto_approve: '#52c41a',
  auto_reject: '#ff4d4f',
  escalate: '#fa8c16',
}

const fetchStats = async () => {
  loading.value = true
  try {
    const res = await stats({ days: days.value })
    if (res.data.code === 0 && res.data.data) {
      dailyStats.value = res.data.data.dailyStats ?? []
      agentStats.value = res.data.data.agentStats ?? []
    } else {
      message.error('获取统计失败：' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + (e.message || '网络错误'))
  } finally {
    loading.value = false
  }
}

const onDaysChange = (v: string | number) => {
  days.value = Number(v)
  fetchStats()
}

// 图1：每日 verdict 分布 stacked bar
// 后端按 (day, finalVerdict) 分组，前端按日透视
const verdictBarOption = computed(() => {
  const dayOrder = [...new Set(dailyStats.value.map((d) => d.day))].sort().reverse()
  const series = Object.keys(VERDICT_COLOR).map((verdict) => ({
    name: verdictLabel(verdict),
    type: 'bar',
    stack: 'total',
    itemStyle: { color: VERDICT_COLOR[verdict] },
    data: dayOrder.map((day) => {
      const row = dailyStats.value.find((d) => d.day === day && d.finalVerdict === verdict)
      return row?.cnt ?? 0
    }),
  }))
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { data: Object.keys(VERDICT_COLOR).map((v) => verdictLabel(v)) },
    grid: { left: 40, right: 20, top: 40, bottom: 30 },
    xAxis: { type: 'category', data: dayOrder },
    yAxis: { type: 'value', minInterval: 1 },
    series,
  }
})

// 图2：置信度分桶趋势 line（每日各分桶计数 = 该日所有裁决行求和）
const confidenceLineOption = computed(() => {
  const dayOrder = [...new Set(dailyStats.value.map((d) => d.day))].sort().reverse()
  const buckets = [
    { key: 'highConfCnt', name: '高置信度 ≥0.9', color: '#52c41a' },
    { key: 'midConfCnt', name: '中置信度 0.7~0.9', color: '#fa8c16' },
    { key: 'lowConfCnt', name: '低置信度 <0.7', color: '#ff4d4f' },
  ] as const
  const series = buckets.map((b) => ({
    name: b.name,
    type: 'line',
    smooth: true,
    itemStyle: { color: b.color },
    data: dayOrder.map((day) =>
      dailyStats.value
        .filter((d) => d.day === day)
        .reduce((sum, d) => sum + (Number(d[b.key]) || 0), 0),
    ),
  }))
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: buckets.map((b) => b.name) },
    grid: { left: 40, right: 20, top: 40, bottom: 30 },
    xAxis: { type: 'category', data: dayOrder },
    yAxis: { type: 'value', minInterval: 1 },
    series,
  }
})

// 图4：置信度区间 × 最终裁决交叉分析（窗口汇总 grouped bar）
// 数据源：dailyStats 每行 (day, finalVerdict) 已含三桶计数（highConfCnt 等），按 finalVerdict 全窗口聚合即得交叉矩阵
// 解读：低置信度（<0.7）里不应出现 auto_approve（阈值 0.85 应拦住）；高置信度里 auto_reject 过多 → 阈值可收紧
// ⚠️ failed 记录（avgConfidence=NULL）不参与分桶，故各裁决的三桶之和可能小于图1 对应柱（转人工尤其明显）
const crossBarOption = computed(() => {
  const buckets = [
    { key: 'highConfCnt', name: '高置信度 ≥0.9' },
    { key: 'midConfCnt', name: '中置信度 0.7~0.9' },
    { key: 'lowConfCnt', name: '低置信度 <0.7' },
  ]
  const verdicts = Object.keys(VERDICT_COLOR)
  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: { data: verdicts.map((v) => verdictLabel(v)) },
    grid: { left: 40, right: 20, top: 40, bottom: 30 },
    xAxis: { type: 'category', data: buckets.map((b) => b.name) },
    yAxis: { type: 'value', minInterval: 1 },
    series: verdicts.map((verdict) => ({
      name: verdictLabel(verdict),
      type: 'bar',
      itemStyle: { color: VERDICT_COLOR[verdict] },
      data: buckets.map((b) =>
        dailyStats.value
          .filter((d) => d.finalVerdict === verdict)
          .reduce((sum, d) => sum + (Number(d[b.key]) || 0), 0),
      ),
    })),
  }
})

// 图3：Agent 拦截统计（agentStats 按 agentName × suggestion 分组，透视成行）
const agentRows = computed(() => {
  const map = new Map<string, { pass: number; review: number; block: number; total: number }>()
  for (const s of agentStats.value) {
    const name = s.agentName || 'unknown'
    const row = map.get(name) ?? { pass: 0, review: 0, block: 0, total: 0 }
    const cnt = s.cnt ?? 0
    // ⚠️ toLowerCase 容错：存量子 Agent 数据 suggestion 为 Pass/Block/Review（大写首字母，prompt 约定），
    // 后端已归一化小写 + 存量回填，此处双保险（2026-08-07 统计页子 Agent 行全 0 的根因）
    const suggestion = (s.suggestion || '').toLowerCase()
    if (suggestion === 'pass') row.pass += cnt
    else if (suggestion === 'review') row.review += cnt
    else if (suggestion === 'block') row.block += cnt
    row.total += cnt // 未知 suggestion 只计入总数（DB 子表仅 pass/review/block 三值，此处兜底）
    map.set(name, row)
  }
  return [...map.entries()].map(([agentName, v]) => ({ agentName, ...v }))
})

const agentColumns = [
  { title: 'Agent', dataIndex: 'agentName', key: 'agentName' },
  { title: '通过', dataIndex: 'pass', key: 'pass', width: 90 },
  { title: '复审', dataIndex: 'review', key: 'review', width: 90 },
  { title: '拦截', dataIndex: 'block', key: 'block', width: 90 },
  { title: '结论总数', dataIndex: 'total', key: 'total', width: 100 },
  { title: '通过率', dataIndex: 'passRate', key: 'passRate', width: 100 },
]

const verdictLabel = (v: string) =>
  v === 'auto_approve' ? '自动通过' : v === 'auto_reject' ? '自动拒绝' : '转人工'

onMounted(() => {
  fetchStats()
})
</script>

<style scoped>
#aiAuditStatsPage {
  padding-bottom: 24px;
}

/* 调阈值方法论：a-alert 形态 + 项目绿色系定制（antd 默认蓝底蓝边/12px 小字与主题不搭） */
.methodology-alert {
  margin-bottom: 16px;
}

.methodology-alert :deep(.ant-alert) {
  border-radius: var(--az-radius-md);
  border: 1px solid rgba(95, 127, 109, 0.18);
  background: rgba(255, 255, 255, 0.62);
  padding: 14px 18px;
}

.methodology-alert :deep(.ant-alert-info .ant-alert-icon) {
  color: var(--az-accent-strong);
  margin-top: 2px;
}

.methodology-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--az-text-primary);
  letter-spacing: -0.01em;
}

.methodology-sub {
  font-size: 12px;
  color: var(--az-text-tertiary);
  font-weight: 400;
  margin-left: 8px;
}

.methodology-list {
  margin: 4px 0 0;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.methodology-list li {
  font-size: 13px;
  line-height: 1.9;
  color: var(--az-text-secondary);
}

.methodology-list code {
  padding: 1px 6px;
  border-radius: 6px;
  background: rgba(95, 127, 109, 0.1);
  color: var(--az-accent-strong);
  font-size: 12px;
  font-family: 'SFMono-Regular', Consolas, 'Liberation Mono', Menlo, monospace;
}

/* days 切换：项目胶囊按钮组（az-pill 风格，无 antd 内部结构依赖） */
.days-pills {
  display: inline-flex;
  gap: 4px;
  padding: 4px;
  border-radius: var(--az-radius-pill);
  background: rgba(255, 255, 255, 0.55);
  border: 1px solid var(--az-border-subtle);
  box-shadow: var(--az-shadow-soft);
  backdrop-filter: blur(18px);
  -webkit-backdrop-filter: blur(18px);
}

.days-pill {
  min-width: 62px;
  padding: 6px 16px;
  border: none;
  border-radius: var(--az-radius-pill);
  background: transparent;
  font-size: 13px;
  color: var(--az-text-secondary);
  cursor: pointer;
  transition:
    background var(--az-duration-base) var(--az-ease-soft),
    color var(--az-duration-base) var(--az-ease-soft),
    box-shadow var(--az-duration-base) var(--az-ease-soft);
}

.days-pill:hover:not(.active) {
  color: var(--az-accent-strong);
}

.days-pill.active {
  background: var(--az-accent-strong);
  color: #fff;
  font-weight: 600;
  box-shadow: 0 8px 18px rgba(95, 127, 109, 0.28);
}

.chart-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
}

.chart-card {
  margin-bottom: 16px;
  border-radius: var(--az-radius-lg);
  border: 1px solid var(--az-border-subtle);
}

@media (max-width: 1100px) {
  .chart-grid {
    grid-template-columns: 1fr;
  }
}
</style>
