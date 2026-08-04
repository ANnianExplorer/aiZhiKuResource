<template>
  <div id="spaceAnalyzeManagePage">
    <a-flex justify="space-between" align="center" wrap style="margin-bottom: 16px">
      <h2 style="margin: 0">
        空间分析 -
        <span v-if="queryAll"> 全部空间 </span>
        <span v-else-if="queryPublic"> 公共图库 </span>
        <span v-else>
          id：{{ spaceId }}
        </span>
      </h2>
      <a-space>
        <!-- 分析范围下拉（a-dropdown 菜单：每次点击都触发，可重复选择/换空间） -->
        <a-dropdown>
          <a-button>
            {{ currentModeLabel }}
            <DownOutlined />
          </a-button>
          <template #overlay>
            <a-menu @click="onModeClick">
              <a-menu-item key="all">全部空间</a-menu-item>
              <a-menu-item key="public">公共空间</a-menu-item>
              <a-menu-item key="space">
                非公共空间{{ selectedSpaceName ? `：${selectedSpaceName}` : '' }}
              </a-menu-item>
            </a-menu>
          </template>
        </a-dropdown>
        <a-button @click="goBack()">返回</a-button>
      </a-space>
    </a-flex>

    <!-- 非公共空间选择弹窗（管理端 admin 接口全量） -->
    <a-modal v-model:open="pickerVisible" title="选择非公共空间" :width="640" :footer="null">
      <a-alert
        type="info"
        show-icon
        style="margin-bottom: 12px"
        message="点击左侧圆点或行任意位置，选择要分析的空间"
      />
      <a-table
        :data-source="pickerList"
        :loading="pickerLoading"
        :row-selection="pickerSelection"
        :pagination="{
          current: pickerQuery.current,
          pageSize: pickerQuery.pageSize,
          total: pickerTotal,
          showTotal: (t: number) => `共 ${t} 个空间`,
        }"
        row-key="id"
        size="small"
        :custom-row="pickerRowClick"
        @change="handlePickerPage"
      >
        <a-table-column title="ID" data-index="id" width="80" />
        <a-table-column title="空间名" data-index="spaceName" />
        <a-table-column title="类型" width="100">
          <template #default="{ record }">
            <a-tag :color="record.spaceType === 1 ? 'purple' : 'blue'">
              {{ SPACE_TYPE_MAP[record.spaceType ?? 0] }}
            </a-tag>
          </template>
        </a-table-column>
        <a-table-column title="等级" width="90">
          <template #default="{ record }">{{ SPACE_LEVEL_MAP[record.spaceLevel ?? 0] }}</template>
        </a-table-column>
        <a-table-column title="资源数" data-index="totalCount" width="90" />
      </a-table>
    </a-modal>

    <a-row v-if="paramsReady" :gutter="[16, 16]">
      <!-- 空间使用分析 -->
      <a-col :xs="24" :md="12">
        <SpaceUsageAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
      <!-- 空间分类分析 -->
      <a-col :xs="24" :md="12">
        <SpaceCategoryAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
      <!-- 标签分析 -->
      <a-col :xs="24" :md="12">
        <SpaceTagAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
      <!-- 图片大小分段分析 -->
      <a-col :xs="24" :md="12">
        <SpaceSizeAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
      <!-- 用户上传行为分析 -->
      <a-col :xs="24" :md="12">
        <SpaceUserAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
      <!-- 空间使用排行分析（仅全部空间模式显示；单空间/公共空间无排行意义） -->
      <a-col v-if="queryAll" :xs="24" :md="12">
        <SpaceRankAnalyze :spaceId="spaceId" :queryAll="queryAll" :queryPublic="queryPublic" />
      </a-col>
    </a-row>
    <a-skeleton v-else active :paragraph="{ rows: 6 }" />
  </div>
</template>
<script setup lang="ts">
import SpaceUsageAnalyze from '@/components/analyze/SpaceUsageAnalyze.vue'
import SpaceCategoryAnalyze from '@/components/analyze/SpaceCategoryAnalyze.vue'
import SpaceTagAnalyze from '@/components/analyze/SpaceTagAnalyze.vue'
import SpaceSizeAnalyze from '@/components/analyze/SpaceSizeAnalyze.vue'
import SpaceUserAnalyze from '@/components/analyze/SpaceUserAnalyze.vue'
import SpaceRankAnalyze from '@/components/analyze/SpaceRankAnalyze.vue'
import { useRoute, useRouter } from 'vue-router'
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { DownOutlined } from '@ant-design/icons-vue'
import { getSpaceList } from '@/api/spaceController'
import { SPACE_LEVEL_MAP, SPACE_TYPE_MAP } from '@/constants/space'

const route = useRoute()
const router = useRouter()

// 空间 id
const spaceId = computed(() => route.query?.spaceId as string)
// 是否查询所有空间
const queryAll = computed(() => !!route.query?.queryAll)
// 是否查询公共空间
const queryPublic = computed(() => !!route.query?.queryPublic)

// 分析参数是否就绪（spaceId / queryAll / queryPublic 三选一）。
// 未就绪时不渲染分析子组件，避免它们以空参数请求后端报"请求参数错误"
const paramsReady = computed(() => !!spaceId.value || queryAll.value || queryPublic.value)

// ===== 分析范围下拉（a-dropdown 菜单）=====
const selectedSpaceId = ref<number | null>(
  route.query?.spaceId ? Number(route.query.spaceId) : null
)
const selectedSpaceName = ref('')

// 按钮显示当前分析范围
const currentModeLabel = computed(() => {
  if (queryAll.value) return '全部空间'
  if (queryPublic.value) return '公共空间'
  if (selectedSpaceId.value) {
    return `非公共空间：${selectedSpaceName.value || '#' + selectedSpaceId.value}`
  }
  return '非公共空间'
})

// ⚠️ 用 a-menu @click 而非 a-select change：菜单每次点击都触发（a-select 值不变不触发），
// 选中某个空间后再点"非公共空间"可再次打开弹窗换空间
const onModeClick = ({ key }: { key: string }) => {
  if (key === 'all') {
    router.push({ path: route.path, query: { queryAll: '1' } })
  } else if (key === 'public') {
    router.push({ path: route.path, query: { queryPublic: '1' } })
  } else {
    // 非公共空间：总是打开选择弹窗（当前已选空间可重新选）
    openSpacePicker()
  }
}

// ===== 非公共空间选择弹窗（管理端 admin 全量接口）=====
const pickerVisible = ref(false)
const pickerLoading = ref(false)
const pickerList = ref<API.Space[]>([])
const pickerTotal = ref(0)
const pickerQuery = reactive({ current: 1, pageSize: 10 })

const openSpacePicker = async () => {
  pickerVisible.value = true
  pickerQuery.current = 1
  await loadSpaces()
}

const loadSpaces = async () => {
  pickerLoading.value = true
  try {
    const res = await getSpaceList({ current: pickerQuery.current, pageSize: pickerQuery.pageSize })
    if (res.data.code === 0 && res.data.data) {
      pickerList.value = res.data.data.records ?? []
      pickerTotal.value = res.data.data.total ?? 0
    } else {
      message.error('获取空间列表失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    pickerLoading.value = false
  }
}

const handlePickerPage = (pag: any) => {
  pickerQuery.current = pag.current
  pickerQuery.pageSize = pag.pageSize
  loadSpaces()
}

// 点击空间行：回填空间名到下拉，携带 id 查询
// ⚠️ ant-design-vue 4.x Table 无 rowClick 事件，必须用 customRow 绑定行点击
const selectSpace = (row: API.Space) => {
  selectedSpaceId.value = row.id ?? null
  selectedSpaceName.value = row.spaceName || ''
  pickerVisible.value = false
  router.push({ path: route.path, query: { spaceId: String(row.id) } })
}

const pickerRowClick = (record: API.Space) => ({
  onClick: () => selectSpace(record),
})

// 单选勾选：选中即触发分析（与行点击等效）
const pickerSelection = {
  type: 'radio' as const,
  onChange: (_keys: (string | number)[], rows: API.Space[]) => {
    if (rows[0]) selectSpace(rows[0])
  },
}

// 无任何分析参数进入时（如侧边栏直接点"空间分析"），
// 单空间分支会因 spaceId 为空报"请求参数错误"，默认跳转全空间分析
onMounted(() => {
  const hasQuery = route.query?.spaceId || route.query?.queryAll || route.query?.queryPublic
  if (!hasQuery) {
    router.replace({ path: route.path, query: { queryAll: '1' } })
    message.info('未指定分析范围，默认展示全部空间分析')
  }
})

const goBack = () => {
  router.back()
}
</script>

<style scoped>
#spaceAnalyzeManagePage {
  padding: 24px;
}

/* 弹窗空间表格行：可点击提示 */
#spaceAnalyzeManagePage :deep(.ant-table-tbody > tr) {
  cursor: pointer;
}

#spaceAnalyzeManagePage :deep(.ant-table-tbody > tr:hover > td) {
  background: rgba(127, 155, 138, 0.08) !important;
}
</style>
