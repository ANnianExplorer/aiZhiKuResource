<template>
  <div class="tag-hot-chart-wrapper">
    <div class="chart-header">
      <h3>热门标签 TOP {{ limit }}</h3>
      <a-space>
        <a-button
          v-for="p in presets"
          :key="p"
          size="small"
          :type="limit === p && !isCustom ? 'primary' : 'default'"
          @click="applyPreset(p)"
        >
          {{ p }}
        </a-button>
        <a-input-number
          v-model:value="customLimit"
          :min="1"
          :max="200"
          :precision="0"
          size="small"
          style="width: 80px"
          placeholder="自定义"
        />
        <a-button
          size="small"
          type="primary"
          :disabled="!customLimit || customLimit <= 0"
          @click="applyCustom"
        >
          确定
        </a-button>
        <a-button :loading="loading" @click="fetchData(true)" size="small">刷新</a-button>
      </a-space>
    </div>
    <a-spin :spinning="loading">
      <!-- 有数据时才渲染图表容器，避免空白占位（T-F8） -->
      <div v-show="hasData" ref="chartRef" class="chart-container" />
      <a-empty v-if="!loading && !hasData" description="暂无热门标签数据" />
    </a-spin>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import { debounce } from 'lodash-es'
import { getHotTags } from '@/api/tagAdminController'
import { CHART_PALETTE } from '@/constants/tag'

const presets = [10, 20, 50]

const chartRef = ref<HTMLElement>()
let chartInstance: echarts.ECharts | null = null
const loading = ref(false)
const hasData = ref(false)

const limit = ref(20)
const customLimit = ref<number | undefined>(undefined)
const isCustom = ref(false)

const applyPreset = (val: number) => {
  isCustom.value = false
  customLimit.value = undefined
  limit.value = val
  fetchData()
}

const applyCustom = () => {
  if (customLimit.value && customLimit.value > 0) {
    isCustom.value = true
    limit.value = customLimit.value
    fetchData()
  }
}

const COLORS = CHART_PALETTE

const fetchData = async (force = false) => {
  loading.value = true
  try {
    const res = await getHotTags({ limit: limit.value, noCache: force || undefined })
    if (res.data.code === 0 && res.data.data && res.data.data.length > 0) {
      hasData.value = true
      await nextTick()
      renderChart(res.data.data)
    } else {
      hasData.value = false
    }
  } finally {
    loading.value = false
  }
}

const renderChart = (tags: any[]) => {
  if (!chartRef.value) return

  if (!chartInstance) {
    chartInstance = echarts.init(chartRef.value)
  }

  const names = tags.map((t) => t.name)
  const values = tags.map((t) => t.resourceCount ?? 0)
  const colors = tags.map((_, i) => COLORS[i % COLORS.length])

  chartInstance.setOption(
    {
      tooltip: {
        trigger: 'axis',
        axisPointer: { type: 'shadow' },
        backgroundColor: 'rgba(255,255,255,0.96)',
        borderColor: '#e8e8e8',
        borderWidth: 1,
        textStyle: { color: '#333', fontSize: 13 },
        formatter: (params: any) => {
          const d = params[0]
          return `<strong>${d.name}</strong><br/>资源数：<span style="color:#5470c6;font-weight:600">${d.value}</span>`
        },
      },
      grid: {
        left: 16,
        right: 40,
        top: 10,
        bottom: 10,
        containLabel: true,
      },
      xAxis: {
        type: 'value',
        axisLine: { show: false },
        axisTick: { show: false },
        splitLine: { lineStyle: { type: 'dashed', color: '#f0f0f0' } },
        axisLabel: { fontSize: 11, color: '#999' },
      },
      yAxis: {
        type: 'category',
        data: names,
        inverse: true,
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: {
          fontSize: 13,
          color: '#333',
          fontWeight: 500,
          width: 80,
          overflow: 'truncate',
        },
      },
      series: [
        {
          type: 'bar',
          data: values.map((v, i) => ({
            value: v,
            itemStyle: {
              color: new echarts.graphic.LinearGradient(0, 0, 1, 0, [
                { offset: 0, color: colors[i] },
                { offset: 1, color: colors[i] + '99' },
              ]),
              borderRadius: [0, 4, 4, 0],
            },
          })),
          barWidth: '55%',
          animationDuration: 800,
          animationEasing: 'cubicOut',
          emphasis: {
            itemStyle: {
              shadowBlur: 12,
              shadowColor: 'rgba(0,0,0,0.15)',
            },
            scale: true,
          },
          label: {
            show: true,
            position: 'right',
            fontSize: 12,
            fontWeight: 600,
            color: '#5470c6',
            formatter: '{c}',
          },
        },
      ],
      animationDuration: 1000,
      animationEasing: 'elasticOut',
    },
    true,
  )
}

// resize 防抖 150ms，避免频繁触发（T-F23）
const handleResize = debounce(() => {
  chartInstance?.resize()
}, 150)

// 对父组件（TagManagePage Tab 切换）暴露 resize/refresh，解决隐藏 Tab 首次渲染尺寸错误（T-F42）
defineExpose({
  resize: () => chartInstance?.resize(),
  refresh: () => fetchData(true),
})

onMounted(() => {
  fetchData()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  handleResize.cancel?.()
  chartInstance?.dispose()
  chartInstance = null
})
</script>

<style scoped>
.tag-hot-chart-wrapper {
  padding: 8px 0;
}
.chart-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 12px;
  padding: 0 4px;
}
.chart-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}
.chart-container {
  width: 100%;
  height: 500px;
}
</style>
