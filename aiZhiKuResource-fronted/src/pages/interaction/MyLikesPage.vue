<template>
  <div id="myLikesPage" class="az-page account-records">
    <header class="records-heading">
      <h1>我的点赞</h1>
      <span class="records-count">{{ total }} 条</span>
    </header>
    <div class="records-filters">
      <a-select
        v-model:value="searchParams.targetType"
        aria-label="资源类型"
        placeholder="全部类型"
        allow-clear
        :options="RESOURCE_TYPE_OPTIONS"
        @change="doSearch"
      />
      <a-input-search
        v-model:value="searchParams.searchText"
        aria-label="搜索资源名称"
        placeholder="搜索资源名称"
        enter-button="搜索"
        allow-clear
        @search="doSearch"
      />
    </div>
    <ResourceListLayout :items="dataList" :loading="loading" empty-description="暂无点赞记录" waterfall>
      <template #default="{ item }">
        <InteractionResourceCard :item="item" />
      </template>
    </ResourceListLayout>
    <a-pagination
      v-if="total > 0"
      v-model:current="searchParams.current"
      v-model:page-size="searchParams.pageSize"
      :total="total"
      show-size-changer
      class="records-pagination"
      @change="fetchData"
    />
  </div>
</template>

<script lang="ts" setup>
import { onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import { getMyLikes } from '@/api/resourceInteractionController'
import InteractionResourceCard from '@/components/resource/InteractionResourceCard.vue'
import ResourceListLayout from '@/components/resource/ResourceListLayout.vue'
import { RESOURCE_TYPE_OPTIONS } from '@/constants/resource'
const loading = ref(false)
const dataList = ref<API.MyLikeVO[]>([])
const total = ref(0)

const searchParams = reactive<API.MyLikeQueryRequest>({
  current: 1,
  pageSize: 12,
  searchText: undefined,
  targetType: undefined,
})

let latestRequest = 0
const fetchData = async () => {
  const request = ++latestRequest
  loading.value = true
  try {
    const res = await getMyLikes({ ...searchParams })
    if (request !== latestRequest) return
    if (res.data.code === 0 && res.data.data) {
      dataList.value = res.data.data.records ?? []
      total.value = res.data.data.total ?? 0
    } else {
      message.error('获取点赞列表失败，' + res.data.message)
    }
  } catch (e: any) {
    if (request !== latestRequest) return
    message.error('请求失败：' + e.message)
  } finally {
    if (request === latestRequest) loading.value = false
  }
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

onMounted(() => {
  fetchData()
})
</script>

<style scoped src="@/styles/account-records.css"></style>
