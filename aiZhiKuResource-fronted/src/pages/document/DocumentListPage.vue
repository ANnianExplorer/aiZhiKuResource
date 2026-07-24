<template>
  <div id="documentListPage" class="az-page">
    <section class="list-hero az-glass">
      <div class="hero-header">
        <span class="az-pill">文档广场</span>
        <a-button type="primary" shape="round" size="small" @click="$router.back()">
          <template #icon><BackwardFilled /></template>
          返回
        </a-button>
      </div>
      <h1>浏览与检索公开文档</h1>
      <p>按格式、分类与标签筛选知识文档，支持在线预览与下载。</p>
    </section>

    <section class="search-card az-glass">
      <DocumentSearchForm :on-search="onSearch" :initial-tags="urlTags" />
    </section>

    <section class="content-toolbar">
      <div>
        <h2 class="az-section-title">文档列表</h2>
        <p class="az-muted">共 {{ total }} 份文档</p>
      </div>
    </section>

    <DocumentList :data-list="dataList" :loading="loading" nav-from="list" />

    <div class="pagination-wrap az-glass">
      <a-pagination
        v-model:current="searchParams.current"
        v-model:pageSize="searchParams.pageSize"
        :total="total"
        :show-size-changer="false"
        @change="onPageChange"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import DocumentList from '@/components/document/DocumentList.vue'
import DocumentSearchForm from '@/components/document/DocumentSearchForm.vue'
import { getDocumentVoList } from '@/api/documentController'
import { BackwardFilled } from '@ant-design/icons-vue'

const route = useRoute()
const router = useRouter()
const dataList = ref<API.DocumentVO[]>([])
const total = ref(0)
const loading = ref(false)

const urlTags = computed(() => {
  const tag = route.query.tag as string | undefined
  return tag ? tag.split(',').map((s) => s.trim()) : []
})
const searchParams = reactive<API.DocumentQueryRequest>({
  current: 1,
  pageSize: 20,
  sortField: 'createTime',
  sortOrder: 'descend',
})

const fetchData = async () => {
  loading.value = true
  const res = await getDocumentVoList({ ...searchParams })
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取文档列表失败')
  }
  loading.value = false
}

const onSearch = (params: API.DocumentQueryRequest) => {
  Object.assign(searchParams, params)
  searchParams.current = 1
  // 同步 URL 标签参数
  if (params.tags?.length) {
    router.replace({ query: { ...route.query, tag: params.tags.join(',') } })
  } else {
    const { tag, ...rest } = route.query
    router.replace({ query: rest })
  }
  fetchData()
}

const onPageChange = (page: number, pageSize: number) => {
  searchParams.current = page
  searchParams.pageSize = pageSize
  fetchData()
}

onMounted(() => {
  if (urlTags.value.length) {
    searchParams.tags = [...urlTags.value]
  }
  fetchData()
})
</script>

<style scoped>
#documentListPage {
  padding-bottom: 44px;
}

.list-hero {
  padding: 34px;
  border-radius: 32px;
  margin-bottom: 18px;
}
.hero-header { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }

.list-hero h1 {
  margin: 16px 0 8px;
  font-size: clamp(28px, 4vw, 44px);
  letter-spacing: -0.04em;
}

.list-hero p {
  margin: 0;
  color: var(--az-text-secondary);
}

.search-card {
  padding: 18px;
  border-radius: 24px;
  margin-bottom: 18px;
}

.content-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: flex-end;
  margin-bottom: 16px;
}

.pagination-wrap {
  margin-top: 20px;
  padding: 14px 18px;
  border-radius: 24px;
  display: flex;
  justify-content: center;
}
</style>
