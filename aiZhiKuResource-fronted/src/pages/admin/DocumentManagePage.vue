<template>
  <div id="documentManagePage">
    <div class="admin-page-heading">
      <div>
        <h2>文档管理</h2>
        <p>审核、检索与管理平台文档资源</p>
      </div>
      <a-button type="primary" href="/add_document">+ 上传文档</a-button>
    </div>

    <a-tabs v-model:activeKey="activeTab" @change="doTabChange">
      <a-tab-pane key="public" tab="公共文档库">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="标题或描述" allow-clear />
          </a-form-item>
          <a-form-item label="格式">
            <a-select
              v-model:value="searchParams.fileFormat"
              :options="DOC_FORMAT_OPTIONS"
              placeholder="全部"
              allow-clear
              style="min-width: 120px"
            />
          </a-form-item>
          <a-form-item label="审核状态">
            <a-select
              v-model:value="searchParams.reviewStatus"
              :options="DOC_REVIEW_STATUS_OPTIONS"
              placeholder="全部"
              allow-clear
              style="min-width: 120px"
            />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
      <a-tab-pane key="space" tab="空间文档">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="标题或描述" allow-clear />
          </a-form-item>
          <a-form-item label="空间 ID">
            <a-input v-model:value="searchParams.spaceId" placeholder="空间 ID" allow-clear />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
    </a-tabs>

    <div style="margin-bottom: 16px" />

    <a-table
      :columns="columns"
      :data-source="dataList"
      :pagination="pagination"
      :scroll="{ x: 'max-content' }"
      row-key="id"
      @change="doTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.dataIndex === 'title'">
          <a :href="`/document/${record.id}`" target="_blank">{{ record.title }}</a>
        </template>
        <template v-if="column.dataIndex === 'fileFormat'">
          <span class="doc-badge" :class="`doc-badge-${(record.fileFormat || 'default').toLowerCase()}`">
            {{ (record.fileFormat || '-').toUpperCase() }}
          </span>
        </template>
        <template v-if="column.dataIndex === 'reviewStatus'">
          <a-tag :color="reviewColor(record.reviewStatus)">
            {{ DOC_REVIEW_STATUS_MAP[record.reviewStatus] ?? '未知' }}
          </a-tag>
        </template>
        <template v-if="column.key === 'action'">
          <a-space>
            <a-popconfirm
              v-if="record.reviewStatus !== DOC_REVIEW_STATUS_ENUM.PASS"
              title="确认通过审核？"
              @confirm="handleReview(record, DOC_REVIEW_STATUS_ENUM.PASS)"
            >
              <a-button type="link">通过</a-button>
            </a-popconfirm>
            <a-popconfirm
              v-if="record.reviewStatus !== DOC_REVIEW_STATUS_ENUM.REJECT"
              title="确认拒绝？"
              @confirm="handleReview(record, DOC_REVIEW_STATUS_ENUM.REJECT)"
            >
              <a-button type="link" danger>拒绝</a-button>
            </a-popconfirm>
            <a-popconfirm title="确认删除？" @confirm="handleDelete(record)">
              <a-button type="link" danger>删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { message } from 'ant-design-vue'
import {
  DOC_FORMAT_OPTIONS,
  DOC_REVIEW_STATUS_ENUM,
  DOC_REVIEW_STATUS_MAP,
  DOC_REVIEW_STATUS_OPTIONS,
} from '@/constants/document'
import { deleteDocument, getDocumentList, reviewDocument } from '@/api/documentController'
import '@/components/document/document.css'

const activeTab = ref<'public' | 'space'>('public')
const dataList = ref<API.Document[]>([])
const total = ref(0)

const searchParams = reactive<API.DocumentQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  bePublic: true,
  beSpace: false,
})

const columns = [
  { title: '标题', dataIndex: 'title' },
  { title: '格式', dataIndex: 'fileFormat', width: 90 },
  { title: '上传者', dataIndex: 'userId', width: 90 },
  { title: '空间', dataIndex: 'spaceId', width: 90 },
  { title: '审核', dataIndex: 'reviewStatus', width: 90 },
  { title: '创建时间', dataIndex: 'createTime' },
  { title: '操作', key: 'action', width: 200 },
]

const pagination = computed(() => ({
  current: searchParams.current,
  pageSize: searchParams.pageSize,
  total: total.value,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const reviewColor = (status?: number) => {
  if (status === DOC_REVIEW_STATUS_ENUM.PASS) return 'green'
  if (status === DOC_REVIEW_STATUS_ENUM.REJECT) return 'red'
  return 'orange'
}

const fetchData = async () => {
  const params: API.DocumentQueryRequest = { ...searchParams }
  if (activeTab.value === 'public') {
    params.bePublic = true
    params.beSpace = false
  } else {
    params.bePublic = false
    params.beSpace = true
  }
  const res = await getDocumentList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败')
  }
}

const doTabChange = () => {
  searchParams.current = 1
  fetchData()
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const doTableChange = (pag: any) => {
  searchParams.current = pag.current
  searchParams.pageSize = pag.pageSize
  fetchData()
}

const handleReview = async (record: API.Document, reviewStatus: number) => {
  const res = await reviewDocument({
    id: record.id,
    reviewStatus,
    reviewMessage: reviewStatus === DOC_REVIEW_STATUS_ENUM.PASS ? '管理员操作通过' : '管理员操作拒绝',
  })
  if (res.data.code === 0) {
    message.success('审核成功')
    fetchData()
  } else {
    message.error('审核失败')
  }
}

const handleDelete = async (record: API.Document) => {
  if (!record.id) return
  const res = await deleteDocument({ id: record.id })
  if (res.data.code === 0) {
    message.success('删除成功')
    fetchData()
  } else {
    message.error('删除失败')
  }
}

onMounted(fetchData)
</script>

<style scoped>
#documentManagePage {
  padding-bottom: 44px;
}

.admin-page-heading {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 18px;
}
</style>
