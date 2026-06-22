<template>
  <div class="picture-search-form">
    <!-- 搜索表单 -->
    <a-form layout="inline" :model="searchParams" @finish="doSearch">
      <a-form-item label="关键词" name="searchText">
        <a-input
          v-model:value="searchParams.searchText"
          placeholder="从名称和简介搜索"
          allow-clear
        />
      </a-form-item>
      <a-form-item label="分类" name="category">
        <a-tree-select
          v-model:value="searchParams.category"
          style="min-width: 180px"
          :tree-data="categoryTreeForSelect"
          placeholder="选择分类"
          allow-clear
          tree-default-expand-all
        />
      </a-form-item>
      <a-form-item label="标签" name="tags">
        <a-select
          v-model:value="searchParams.tags"
          style="min-width: 180px"
          :options="tagOptions"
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
      <a-form-item label="日期" name="">
        <a-range-picker
          style="width: 400px"
          show-time
          v-model:value="dateRange"
          :placeholder="['编辑开始日期', '编辑结束时间']"
          format="YYYY/MM/DD HH:mm:ss"
          :presets="rangePresets"
          @change="onRangeChange"
        />
      </a-form-item>
      <a-form-item label="宽度" name="picWidth">
        <a-input-number v-model:value="searchParams.picWidth" />
      </a-form-item>
      <a-form-item label="高度" name="picHeight">
        <a-input-number v-model:value="searchParams.picHeight" />
      </a-form-item>
      <a-form-item label="格式" name="picFormat">
        <a-input v-model:value="searchParams.picFormat" placeholder="请输入格式" allow-clear />
      </a-form-item>
      <a-form-item>
        <span>
          <a-button type="primary" html-type="submit" style="width: 96px; margin-right: 12px">搜索</a-button>
          <a-button html-type="reset" style="width: 96px" @click="doClear">重置</a-button>
        </span>
      </a-form-item>
    </a-form>
  </div>
</template>
<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { listPictureTagCategory } from '@/api/pictureController'
import { listCategoryForUser } from '@/api/categoryController'
import dayjs from 'dayjs'

const tagOptions = ref<{ value: string; label: string }[]>([])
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

interface Props {
  onSearch?: (searchParams: API.PictureQueryRequest) => void
}

const props = defineProps<Props>()
// 搜索条件
const searchParams = reactive<API.PictureQueryRequest>({})

// 获取数据
const doSearch = () => {
  props.onSearch?.(searchParams)
}
const dateRange = ref<[]>([])

/**
 * 日期范围更改时触发
 * @param dates
 * @param dateStrings
 */
const onRangeChange = (dates: any[], dateStrings: string[]) => {
  if (dates.length < 2) {
    searchParams.startEditTime = undefined
    searchParams.endEditTime = undefined
  } else {
    searchParams.startEditTime = dates[0].toDate()
    searchParams.endEditTime = dates[1].toDate()
  }
}

const rangePresets = ref([
  { label: '过去 7 天', value: [dayjs().add(-7, 'd'), dayjs()] },
  { label: '过去 14 天', value: [dayjs().add(-14, 'd'), dayjs()] },
  { label: '过去 30 天', value: [dayjs().add(-30, 'd'), dayjs()] },
  { label: '过去 90 天', value: [dayjs().add(-90, 'd'), dayjs()] },
])

// 通过接口得到
const getTagAndCategoryList = async () => {
  const [tagRes, catRes] = await Promise.all([listPictureTagCategory(), listCategoryForUser()])
  if (tagRes.data.code === 0 && tagRes.data.data) {
    tagOptions.value = (tagRes.data.data.tagList ?? []).map((data: string) => ({
      value: data,
      label: data,
    }))
  }
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
  }
}
// 重置搜索条件
const doClear = () => {
  // 因为searchParams是响应式对象，所以要将每一个属性都设为undefined，原因是响应式对象不能直接设为{}
  Object.keys(searchParams).forEach((key) => {
    searchParams[key] = undefined
  })
  // 又因为dayjs的对象不能直接设为undefined，所以要设为空数组
  dateRange.value = []
  // 重置搜索
  props.onSearch?.(searchParams)
}

// 页面加载时获取数据，请求一次
onMounted(() => {
  getTagAndCategoryList()
})

</script>
<style scoped>
.picture-search-form .ant-form-item {
  margin-top: 16px;
  margin-bottom: 10px;
}
</style>
