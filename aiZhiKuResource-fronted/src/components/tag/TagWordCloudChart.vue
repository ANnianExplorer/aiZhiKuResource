<template>
  <div class="tag-cloud-chart-wrapper">
    <div class="chart-header">
      <h3>标签词云</h3>
      <a-space>
        <a-radio-group v-model:value="presetLimit" size="small" button-style="solid" @change="onPresetChange">
          <a-radio-button :value="30">30</a-radio-button>
          <a-radio-button :value="50">50</a-radio-button>
          <a-radio-button :value="100">100</a-radio-button>
        </a-radio-group>
        <a-input-number
          v-model:value="customLimit"
          :min="1"
          :max="500"
          :precision="0"
          size="small"
          style="width: 80px"
          placeholder="自定义"
          @focus="onCustomFocus"
          @press-enter="applyCustomLimit"
        />
        <a-button size="small" type="primary" ghost @click="applyCustomLimit">确定</a-button>
        <a-button :loading="loading" @click="fetchData" size="small">刷新</a-button>
      </a-space>
    </div>
    <a-spin :spinning="loading">
      <div v-show="hasData" ref="chartRef" class="chart-container" />
      <a-empty v-if="!loading && !hasData" description="暂无标签数据" />
    </a-spin>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, nextTick } from 'vue'
import * as echarts from 'echarts'
import 'echarts-wordcloud'
import { debounce } from 'lodash-es'
import { getTagCloud } from '@/api/tagAdminController'
import { CHART_PALETTE } from '@/constants/tag'

const chartRef = ref<HTMLElement>()
let chartInstance: echarts.ECharts | null = null
const loading = ref(false)
const hasData = ref(false)

const presetLimit = ref(50)
const customLimit = ref<number | undefined>(undefined)
const isCustom = ref(false)
const activeLimit = ref(50)

const onPresetChange = () => {
  isCustom.value = false
  customLimit.value = undefined
  activeLimit.value = presetLimit.value
  fetchData()
}

const onCustomFocus = () => {
  presetLimit.value = undefined as any
  isCustom.value = true
}

const applyCustomLimit = () => {
  if (customLimit.value && customLimit.value > 0) {
    isCustom.value = true
    presetLimit.value = undefined as any
    activeLimit.value = customLimit.value
    fetchData()
  }
}

const PALETTE = CHART_PALETTE

const fetchData = async () => {
  loading.value = true
  try {
    const res = await getTagCloud({ limit: activeLimit.value })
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

  chartInstance.setOption(
    {
      tooltip: {
        show: true,
        backgroundColor: 'rgba(255,255,255,0.96)',
        borderColor: '#e8e8e8',
        borderWidth: 1,
        textStyle: { color: '#333', fontSize: 13 },
        formatter: (params: any) => {
          return `<strong>${params.name}</strong><br/>资源数：<span style="color:#5470c6;font-weight:600">${params.value}</span>`
        },
      },
      series: [
        {
          type: 'wordCloud',
          shape: 'circle',
          left: 'center',
          top: 'center',
          width: '90%',
          height: '90%',
          sizeRange: [14, 60],
          rotationRange: [-30, 30],
          rotationStep: 15,
          gridSize: 12,
          drawOutOfBound: false,
          layoutAnimation: true,
          textStyle: {
            fontFamily: 'system-ui, -apple-system, sans-serif',
            fontWeight: 600,
            color: (params: any) => {
              const idx = tags.findIndex((t) => t.name === params.name)
              const tag = tags[idx]
              if (tag?.color) return tag.color
              return PALETTE[idx % PALETTE.length]
            },
          },
          emphasis: {
            focus: 'self',
            textStyle: {
              textShadowBlur: 10,
              textShadowColor: 'rgba(0,0,0,0.2)',
              fontWeight: 800,
            },
          },
          data: tags.map((t) => ({
            name: t.name,
            value: t.count ?? 0,
            textStyle: {
              color: t.color || undefined,
            },
          })),
        },
      ],
    },
    true,
  )
}

const handleResize = debounce(() => {
  chartInstance?.resize()
}, 150)

defineExpose({
  resize: () => chartInstance?.resize(),
  refresh: fetchData,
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
.tag-cloud-chart-wrapper {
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
