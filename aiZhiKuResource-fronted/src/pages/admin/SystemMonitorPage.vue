<template>
  <div id="systemMonitorPage">
    <a-flex justify="space-between" align="center">
      <div>
        <h2 style="margin: 0">系统监控</h2>
        <span class="subtitle">点赞链路：MQ 消费、实时计数与 Prometheus 运行时指标</span>
      </div>
      <a-space>
        <span class="refresh-hint">自动刷新</span>
        <a-switch v-model:checked="autoRefresh" />
        <a-button type="primary" :loading="loading" @click="refresh()">刷新</a-button>
      </a-space>
    </a-flex>

    <div style="margin-bottom: 16px" />

    <a-row :gutter="[16, 16]">
      <a-col :xs="24" :lg="12">
        <a-card title="MQ 消费链路" size="small" class="monitor-card">
          <template #extra>
            <a-tag :color="mq?.healthy ? 'green' : 'red'">
              {{ mq?.healthy ? '健康' : '异常' }}
            </a-tag>
          </template>
          <a-descriptions :column="2" size="small">
            <a-descriptions-item label="入口开关">
              <a-tag :color="mq?.enabled ? 'green' : 'default'">
                {{ mq?.enabled ? '开启' : '关闭' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="消费者">
              <a-tag :color="mq?.consumerEnabled ? 'green' : 'default'">
                {{ mq?.consumerEnabled ? '开启' : '关闭' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="在线连接">
              <a-tag :color="mq?.online ? 'green' : 'red'">
                {{ mq?.online ? '在线' : '离线' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="健康采样">
              <a-tag :color="mq?.monitorEnabled ? 'green' : 'default'">
                {{ mq?.monitorEnabled ? '开启' : '关闭' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="主队列积压">{{ mq?.lag ?? '-' }}</a-descriptions-item>
            <a-descriptions-item label="重试队列积压">{{ mq?.retryLag ?? '-' }}</a-descriptions-item>
            <a-descriptions-item label="积压阈值">{{ mq?.maxLag ?? '-' }}</a-descriptions-item>
            <a-descriptions-item label="采样时间">{{ formatTime(mq?.sampledAt) }}</a-descriptions-item>
            <a-descriptions-item label="Topic" :span="2">{{ mq?.topic ?? '-' }}</a-descriptions-item>
            <a-descriptions-item label="消费组" :span="2">
              {{ mq?.consumerGroup ?? '-' }}
            </a-descriptions-item>
          </a-descriptions>
        </a-card>
      </a-col>

      <a-col :xs="24" :lg="12">
        <a-card title="实时计数与维护" size="small" class="monitor-card">
          <template #extra>
            <a-tag :color="count?.enabled ? 'green' : 'default'">
              {{ count?.enabled ? '实时计数开启' : '实时计数关闭' }}
            </a-tag>
          </template>
          <a-descriptions :column="2" size="small">
            <a-descriptions-item label="自动排水">
              <a-tag :color="count?.drainEnabled ? 'green' : 'default'">
                {{ count?.drainEnabled ? '开启' : '关闭' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="自动对账">
              <a-tag :color="count?.reconcileEnabled ? 'green' : 'default'">
                {{ count?.reconcileEnabled ? '开启' : '关闭' }}
              </a-tag>
            </a-descriptions-item>
            <a-descriptions-item label="待排水字段">
              {{ count?.pendingFields ?? '-' }}
            </a-descriptions-item>
            <a-descriptions-item label="WAL 积压">
              <a-tag :color="count?.walPending ? 'orange' : 'green'">
                {{ count?.walPending ? '有待确认 WAL' : '无' }}
              </a-tag>
            </a-descriptions-item>
          </a-descriptions>
          <a-space style="margin-top: 16px">
            <a-button :loading="drainLoading" @click="handleDrain">立即排水</a-button>
            <a-button :loading="reconcileLoading" @click="handleReconcile">立即对账</a-button>
          </a-space>
          <div class="hint-text">
            排水把 Redis delta 写回 MySQL 检查点；对账先排水，再按关系事实值修复检查点。
          </div>
        </a-card>
      </a-col>
    </a-row>

    <a-card v-if="report" title="最近一次对账结果" size="small" style="margin-top: 16px">
      <template #extra>
        <a-tag :color="reportColor(report.status)">{{ report.status ?? '-' }}</a-tag>
      </template>
      <a-descriptions :column="4" size="small">
        <a-descriptions-item label="扫描资源">{{ report.scanned ?? 0 }}</a-descriptions-item>
        <a-descriptions-item label="不一致">{{ report.mismatched ?? 0 }}</a-descriptions-item>
        <a-descriptions-item label="修复写回">{{ report.updated ?? 0 }}</a-descriptions-item>
        <a-descriptions-item label="在途跳过">{{ report.skippedPending ?? 0 }}</a-descriptions-item>
        <a-descriptions-item label="修复前绝对差">{{ report.diffAbsSum ?? 0 }}</a-descriptions-item>
        <a-descriptions-item label="耗时">{{ report.durationMs ?? 0 }} ms</a-descriptions-item>
        <a-descriptions-item label="开始">{{ formatDateTime(report.startedAt) }}</a-descriptions-item>
        <a-descriptions-item label="结束">{{ formatDateTime(report.finishedAt) }}</a-descriptions-item>
      </a-descriptions>
    </a-card>

    <a-card title="运行时指标（Prometheus）" size="small" style="margin-top: 16px">
      <template #extra>
        <span class="refresh-hint">
          来源 /api/actuator/prometheus · 更新于 {{ formatTime(lastRefreshAt) }}
        </span>
      </template>
      <a-alert
        v-if="metricsError"
        type="warning"
        show-icon
        :message="metricsError"
        style="margin-bottom: 12px"
      />
      <a-table
        :data-source="metrics"
        :columns="metricColumns"
        size="small"
        row-key="key"
        :pagination="false"
        :scroll="{ y: 360 }"
        :locale="{ emptyText: '暂无 like 指标（产生点赞流量后出现）' }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'name'">
            <div class="metric-label">{{ record.label }}</div>
            <div class="metric-name">{{ record.name }}</div>
          </template>
          <template v-else-if="column.key === 'tags'">
            <span v-if="record.tags" class="metric-tags">{{ record.tags }}</span>
            <span v-else class="metric-muted">-</span>
          </template>
          <template v-else-if="column.key === 'value'">
            <strong>{{ record.value }}</strong>
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { getLikeMqStatus } from '@/api/adminLikeMqController'
import {
  drainLikeCount,
  getLikeCountStatus,
  reconcileLikeCount,
} from '@/api/adminLikeCountController'

interface MetricRow {
  key: string
  name: string
  label: string
  tags: string
  value: string
}

/** 指标中文名；未收录的指标直接显示原始名称。 */
const METRIC_LABELS: Record<string, string> = {
  like_command_total: '写命令数',
  like_command_duration_seconds: '写命令耗时分位值（秒）',
  like_command_duration_seconds_count: '写命令耗时样本数',
  like_command_duration_seconds_sum: '写命令耗时合计（秒）',
  like_command_duration_seconds_max: '写命令最大耗时（秒）',
  like_admission_total: '限流判定',
  like_cache_access_total: '缓存访问',
  like_count_access_total: '计数访问',
  like_count_drain_total: '计数排水',
  like_count_reconcile_total: '计数对账',
  like_count_pending: '待排水字段数',
  like_mq_send_total: 'MQ 发送',
  like_mq_consume_total: 'MQ 消费',
  like_mq_batch_seconds_count: 'MQ 批次数',
  like_mq_batch_seconds_sum: 'MQ 批次耗时合计（秒）',
  like_mq_batch_seconds_max: 'MQ 单批最大耗时（秒）',
  like_mq_lag: 'MQ 消费积压',
}

const loading = ref(false)
const autoRefresh = ref(true)
const drainLoading = ref(false)
const reconcileLoading = ref(false)
const mq = ref<API.LikeMqStatusVO | null>(null)
const count = ref<API.LikeCountStatusVO | null>(null)
const report = ref<API.LikeCountReconcileVO | null>(null)
const metrics = ref<MetricRow[]>([])
const metricsError = ref('')
const lastRefreshAt = ref(0)

let timer: ReturnType<typeof setInterval> | undefined

const metricColumns = [
  { title: '指标', key: 'name', dataIndex: 'label', width: 280 },
  { title: '标签', key: 'tags', dataIndex: 'tags' },
  { title: '数值', key: 'value', dataIndex: 'value', width: 150, align: 'right' as const },
]

/** 统一提取异常文案，避免 catch 参数退化为 any。 */
const errorText = (error: unknown) => (error instanceof Error ? error.message : String(error))

/**
 * epoch 毫秒格式化为本地时间；0 表示尚未采样。
 *
 * <p>后端 JsonConfig 把 Long 序列化为字符串（防前端精度丢失），
 * sampledAt 实际是 "1763..." 这样的字符串，必须先转 Number，否则 new Date 得到 Invalid Date。
 */
const formatTime = (timestamp?: number | string) => {
  const value = Number(timestamp)
  return Number.isFinite(value) && value > 0
    ? new Date(value).toLocaleString('zh-CN', { hour12: false })
    : '尚未采样'
}

/** 后端 LocalDateTime 序列化为 ISO 字符串；展示时去掉 T 与纳秒。 */
const formatDateTime = (value?: string) =>
  value ? value.replace('T', ' ').replace(/\.\d+$/, '') : '-'

/** 对账终态的标签颜色。 */
const reportColor = (status?: string) => {
  if (status === 'CLEAN') return 'green'
  if (status === 'FIXED') return 'blue'
  if (status === 'SKIPPED' || status === 'BUSY') return 'orange'
  return 'red'
}

/** Prometheus 数值展示：计数取整，耗时保留三位小数。 */
const formatValue = (name: string, raw: string) => {
  const value = Number(raw)
  if (!Number.isFinite(value)) return raw
  if (name.endsWith('_count') || name === 'like_count_pending' || name === 'like_mq_lag') {
    return String(Math.round(value))
  }
  return Number.isInteger(value) ? String(value) : value.toFixed(3)
}

/**
 * 解析 /actuator/prometheus 文本中 like_ 开头的指标。
 *
 * @param text Prometheus 文本格式
 * @return 排序后的指标行
 */
const parseMetrics = (text: string): MetricRow[] => {
  const rows: MetricRow[] = []
  for (const rawLine of text.split('\n')) {
    const line = rawLine.trim()
    if (!line || !line.startsWith('like_')) continue
    const match = /^([a-zA-Z_:][a-zA-Z0-9_:]*)(?:\{(.*)\})?\s+(\S+)$/.exec(line)
    if (!match) continue
    const name = match[1]
    const tags = (match[2] ?? '')
      .match(/[a-zA-Z_]+="[^"]*"/g)
      ?.map((item) => item.replace(/"/g, ''))
      .filter((item) => !item.startsWith('application='))
      .join(' ')
    rows.push({
      key: `${name}|${tags ?? ''}`,
      name,
      label: METRIC_LABELS[name] ?? name,
      tags: tags ?? '',
      value: formatValue(name, match[3]),
    })
  }
  return rows.sort((a, b) => a.name.localeCompare(b.name) || a.tags.localeCompare(b.tags))
}

/**
 * 拉取监控数据。
 *
 * @param silent 自动刷新时静默失败，避免每 5 秒弹一次错误
 */
const refresh = async (silent = false) => {
  if (loading.value) return
  loading.value = true
  try {
    const [mqRes, countRes, metricsText] = await Promise.all([
      getLikeMqStatus().catch(() => null),
      getLikeCountStatus().catch(() => null),
      fetch('/api/actuator/prometheus')
        .then((response) => (response.ok ? response.text() : ''))
        .catch(() => ''),
    ])

    if (mqRes?.data?.code === 0) {
      mq.value = mqRes.data.data ?? null
    }
    if (countRes?.data?.code === 0) {
      count.value = countRes.data.data ?? null
    }
    if (metricsText) {
      metrics.value = parseMetrics(metricsText)
      metricsError.value = ''
    } else {
      metricsError.value = '运行时指标获取失败；请确认后端已暴露 /api/actuator/prometheus'
    }
    if (!mqRes && !countRes && !metricsText && !silent) {
      message.error('监控数据获取失败，请确认后端与登录状态')
    }
    lastRefreshAt.value = Date.now()
  } finally {
    loading.value = false
  }
}

/** 手动排水：把 Redis delta 立即写回 MySQL 检查点。 */
const handleDrain = async () => {
  drainLoading.value = true
  try {
    const res = await drainLikeCount()
    if (res.data.code === 0) {
      message.success(res.data.data ? '排水完成，无遗留 WAL' : '排水结束，但仍有 WAL 或维护锁被占用')
      await refresh(true)
    } else {
      message.error(res.data.message || '排水失败')
    }
  } catch (error) {
    message.error('排水失败：' + errorText(error))
  } finally {
    drainLoading.value = false
  }
}

/** 手动对账：先排水，再按关系事实值修复检查点。 */
const handleReconcile = async () => {
  reconcileLoading.value = true
  try {
    const res = await reconcileLikeCount()
    if (res.data.code === 0 && res.data.data) {
      report.value = res.data.data
      const item = res.data.data
      message.success(
        `对账完成：${item.status ?? '-'}，修复 ${item.updated ?? 0} 条，绝对差和 ${item.diffAbsSum ?? 0}`,
      )
      await refresh(true)
    } else {
      message.error(res.data.message || '对账失败')
    }
  } catch (error) {
    message.error('对账失败：' + errorText(error))
  } finally {
    reconcileLoading.value = false
  }
}

const stopTimer = () => {
  if (timer) {
    clearInterval(timer)
    timer = undefined
  }
}

const startTimer = () => {
  stopTimer()
  if (autoRefresh.value) {
    timer = setInterval(() => refresh(true), 5000)
  }
}

watch(autoRefresh, startTimer)

onMounted(() => {
  refresh(true)
  startTimer()
})

onUnmounted(stopTimer)
</script>

<style scoped>
#systemMonitorPage {
  padding: 4px 2px 24px;
}

.subtitle {
  color: var(--az-text-secondary);
  font-size: 13px;
}

.refresh-hint {
  color: var(--az-text-secondary);
  font-size: 12px;
}

.monitor-card {
  height: 100%;
}

.hint-text {
  margin-top: 12px;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.metric-label {
  font-weight: 600;
}

.metric-name {
  margin-top: 2px;
  color: var(--az-text-tertiary);
  font-size: 12px;
  font-family: 'JetBrains Mono', Consolas, monospace;
}

.metric-tags {
  color: var(--az-text-secondary);
  font-size: 12px;
  font-family: 'JetBrains Mono', Consolas, monospace;
}

.metric-muted {
  color: var(--az-text-tertiary);
}
</style>
