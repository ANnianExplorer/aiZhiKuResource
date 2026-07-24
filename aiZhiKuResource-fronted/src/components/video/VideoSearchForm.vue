<template>
  <div class="video-search-form">
    <a-form layout="inline" :model="searchParams" @finish="doSearch">
      <a-form-item label="关键词" name="searchText">
        <a-input v-model:value="searchParams.searchText" placeholder="搜索标题或描述" allow-clear />
      </a-form-item>
      <a-form-item label="格式" name="fileFormat">
        <a-select
          v-model:value="searchParams.fileFormat"
          :options="VIDEO_FORMAT_OPTIONS"
          placeholder="全部格式"
          allow-clear
          style="min-width: 140px"
        />
      </a-form-item>
      <a-form-item label="分类" name="categoryId">
        <a-tree-select
          v-model:value="searchParams.categoryId"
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
          placeholder="输入标签"
          allow-clear
        />
      </a-form-item>
      <a-form-item>
        <a-button type="primary" html-type="submit" style="margin-right: 12px">搜索</a-button>
        <a-button @click="doClear">重置</a-button>
      </a-form-item>
    </a-form>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { listCategoryForUser } from '@/api/categoryController'
import { listTags } from '@/api/tagController'

interface Props {
  onSearch: (params: API.VideoQueryRequest) => void
  initialTags?: string[]
}

const props = defineProps<Props>()

const VIDEO_FORMAT_OPTIONS = [
  { value: 'mp4', label: 'MP4' },
  { value: 'avi', label: 'AVI' },
  { value: 'mov', label: 'MOV' },
  { value: 'mkv', label: 'MKV' },
  { value: 'wmv', label: 'WMV' },
  { value: 'flv', label: 'FLV' },
]

const searchParams = reactive<API.VideoQueryRequest>({
  searchText: undefined,
  fileFormat: undefined,
  categoryId: undefined,
  tags: props.initialTags?.length ? [...props.initialTags] : undefined,
})

const categoryTree = ref<API.CategoryUserVO[]>([])
const tagOptions = ref<{ value: string; label: string }[]>([])

const buildTreeSelectData = (nodes: API.CategoryUserVO[]): any[] =>
  nodes.map((node) => ({
    title: node.icon ? `${node.icon} ${node.name}` : node.name,
    value: node.id,
    key: node.id,
    children: node.children?.length ? buildTreeSelectData(node.children) : undefined,
  }))

const categoryTreeForSelect = computed(() => buildTreeSelectData(categoryTree.value))

const doSearch = () => {
  props.onSearch({ ...searchParams })
}

const doClear = () => {
  searchParams.searchText = undefined
  searchParams.fileFormat = undefined
  searchParams.categoryId = undefined
  searchParams.tags = undefined
  props.onSearch({ ...searchParams })
}

watch(() => props.initialTags, (tags) => {
  searchParams.tags = tags?.length ? [...tags] : undefined
})

onMounted(async () => {
  const [catRes, tagRes] = await Promise.all([
    listCategoryForUser(),
    listTags({ current: 1, pageSize: 50, status: 1 }),
  ])
  if (catRes.data.code === 0 && catRes.data.data) {
    categoryTree.value = catRes.data.data
  }
  if (tagRes.data.code === 0 && tagRes.data.data?.records) {
    tagOptions.value = tagRes.data.data.records
      .filter((t) => t.name)
      .map((t) => ({ value: t.name!, label: t.name! }))
  }
})
</script>
