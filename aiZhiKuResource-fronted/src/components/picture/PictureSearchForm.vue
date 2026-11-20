<template>
  <div class="picture-search-form">
    <!-- 搜索表单 -->
    <a-form layout="vertical" :model="searchParams" @finish="doSearch">
      <a-form-item label="分类" name="category">
        <a-tree-select
          v-model:value="searchParams.category"
          style="width: 100%"
          :tree-data="categoryTreeForSelect"
          placeholder="选择分类"
          allow-clear
          tree-default-expand-all
        />
      </a-form-item>
      <a-form-item label="标签" name="tags">
        <a-select
          v-model:value="searchParams.tags"
          style="width: 100%"
          mode="tags"
          placeholder="请输入标签"
          allowClear
        />
      </a-form-item>
      <a-form-item label="名称" name="name">
        <a-input v-model:value="searchParams.name" placeholder="请输入名称" allow-clear />
      </a-form-item>
      <a-form-item label="简介" name="introduction">
        <a-input v-model:value="searchParams.introduction" placeholder="请输入简介" allow-clear />
      </a-form-item>
      <a-form-item label="编辑日期" class="filter-wide">
        <div class="filter-dates">
          <label>
            <span>开始时间</span>
            <input v-model="startTime" type="datetime-local" :max="endTime || undefined" />
          </label>
          <label>
            <span>结束时间</span>
            <input v-model="endTime" type="datetime-local" :min="startTime || undefined" />
          </label>
        </div>
        <a-select
          size="small"
          class="date-presets"
          aria-label="快捷日期范围"
          placeholder="快捷日期范围"
          :options="rangePresets"
          @select="selectRange"
        />
      </a-form-item>
      <a-form-item label="宽度" name="picWidth">
        <a-input-number v-model:value="searchParams.picWidth" :min="1" style="width: 100%" />
      </a-form-item>
      <a-form-item label="高度" name="picHeight">
        <a-input-number v-model:value="searchParams.picHeight" :min="1" style="width: 100%" />
      </a-form-item>
      <a-form-item label="格式" name="picFormat">
        <a-input v-model:value="searchParams.picFormat" placeholder="请输入格式" allow-clear />
      </a-form-item>
      <div class="filter-actions filter-wide">
        <a-button @click="doClear">清空筛选</a-button>
        <a-button type="primary" html-type="submit" :disabled="!!startTime && !!endTime && startTime > endTime">应用筛选</a-button>
      </div>
    </a-form>
  </div>
</template>
<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listCategoryForUser } from '@/api/categoryController'
import dayjs from 'dayjs'

const categoryTree = ref<API.CategoryUserVO[]>([])

/** 将 CategoryUserVO 树转换为 a-tree-select 所需格式（value = 分类名称） */
const buildTreeSelectData = (nodes: API.CategoryUserVO[]): any[] =>
  nodes.map((node) => ({
    title: node.icon ? `${node.icon} ${node.name}` : node.name,
    value: node.name ?? '',
    key: node.id,
    children: node.children?.length ? buildTreeSelectData(node.children) : undefined,
  }))

const categoryTreeForSelect = computed(() => buildTreeSelectData(categoryTree.value))

const props = defineProps<{
  initialFilters?: API.PictureQueryRequest
  onSearch: (filters: API.PictureQueryRequest) => void
}>()

const searchParams = reactive<API.PictureQueryRequest>({
  ...props.initialFilters,
  tags: props.initialFilters?.tags?.slice(),
})
const dateInputFormat = 'YYYY-MM-DDTHH:mm'
const startTime = ref(searchParams.startEditTime ? dayjs(searchParams.startEditTime).format(dateInputFormat) : '')
const endTime = ref(searchParams.endEditTime ? dayjs(searchParams.endEditTime).format(dateInputFormat) : '')
const rangePresets = [
  { label: '过去 7 天', value: 7 },
  { label: '过去 14 天', value: 14 },
  { label: '过去 30 天', value: 30 },
  { label: '过去 90 天', value: 90 },
]

const selectRange = (days: number) => {
  const now = dayjs()
  startTime.value = now.subtract(days, 'day').format(dateInputFormat)
  endTime.value = now.format(dateInputFormat)
}

const doSearch = () => {
  if (startTime.value && endTime.value && startTime.value > endTime.value) return
  props.onSearch({
    ...searchParams,
    startEditTime: startTime.value ? dayjs(startTime.value).toISOString() : undefined,
    endEditTime: endTime.value ? dayjs(endTime.value).toISOString() : undefined,
  })
}

const doClear = () => props.onSearch({})

// 通过接口得到分类树
const getCategoryList = async () => {
  try {
    const catRes = await listCategoryForUser()
    if (catRes.data.code === 0 && catRes.data.data) {
      categoryTree.value = catRes.data.data
    }
  } catch {
    // 降级
  }
}
onMounted(getCategoryList)
</script>

<style scoped>
.filter-dates {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 190px), 1fr));
  gap: 6px 12px;
}

.filter-dates label {
  display: grid;
  gap: 3px;
  color: var(--az-text-secondary);
  font-size: 12px;
}

.filter-dates input {
  width: 100%;
  min-width: 0;
  padding: 4px 6px;
  border: 1px solid #d9d9d9;
  border-radius: 6px;
  background: #fff;
  color: var(--az-text-primary);
  font: inherit;
}

.date-presets {
  width: 132px;
  margin-top: 6px;
}
</style>
