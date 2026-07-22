<template>
  <div id="videoManagePage">
    <div class="admin-page-heading">
      <div>
        <h2>视频管理</h2>
        <p>审核、检索与管理平台视频资源</p>
      </div>
      <a-button type="primary" href="/add_video">+ 上传视频</a-button>
    </div>

    <a-tabs v-model:activeKey="activeTab" @change="doTabChange">
      <a-tab-pane key="public" tab="公共视频库">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="标题或描述" allow-clear />
          </a-form-item>
          <a-form-item label="格式">
            <a-select
              v-model:value="searchParams.fileFormat"
              :options="VIDEO_FORMAT_OPTIONS"
              placeholder="全部"
              allow-clear
              style="min-width: 120px"
            />
          </a-form-item>
          <a-form-item label="审核状态">
            <a-select
              v-model:value="searchParams.reviewStatus"
              :options="VIDEO_REVIEW_STATUS_OPTIONS"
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
      <a-tab-pane key="space" tab="空间视频">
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
          <a :href="`/video/${record.id}`" target="_blank">{{ record.title }}</a>
        </template>
        <template v-if="column.dataIndex === 'fileFormat'">
          <a-tag>{{ (record.fileFormat || '-').toUpperCase() }}</a-tag>
        </template>
        <template v-if="column.dataIndex === 'transcodeStatus'">
          <a-tag :color="transcodeColor(record.transcodeStatus)">
            {{ TRANSCODE_STATUS_MAP[record.transcodeStatus] ?? record.transcodeStatus ?? '-' }}
          </a-tag>
        </template>
        <template v-if="column.dataIndex === 'reviewStatus'">
          <a-tag :color="reviewColor(record.reviewStatus)">
            {{ VIDEO_REVIEW_STATUS_MAP[record.reviewStatus] ?? '未知' }}
          </a-tag>
        </template>
        <template v-if="column.key === 'action'">
          <a-space>
            <a-popconfirm
              v-if="record.reviewStatus !== VIDEO_REVIEW_STATUS_ENUM.PASS"
              title="确认通过审核？"
              @confirm="handleReview(record, VIDEO_REVIEW_STATUS_ENUM.PASS)"
            >
              <a-button type="link">通过</a-button>
            </a-popconfirm>
            <a-popconfirm
              v-if="record.reviewStatus !== VIDEO_REVIEW_STATUS_ENUM.REJECT"
              title="确认拒绝？"
              @confirm="handleReview(record, VIDEO_REVIEW_STATUS_ENUM.REJECT)"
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
  VIDEO_REVIEW_STATUS_ENUM,
  VIDEO_REVIEW_STATUS_MAP,
  VIDEO_REVIEW_STATUS_OPTIONS,
  TRANSCODE_STATUS_MAP,
} from '@/constants/video'
import { deleteVideo, getVideoList, reviewVideo } from '@/api/videoController'

const VIDEO_FORMAT_OPTIONS = [
  { value: 'mp4', label: 'MP4' },
  { value: 'avi', label: 'AVI' },
  { value: 'mov', label: 'MOV' },
  { value: 'mkv', label: 'MKV' },
  { value: 'wmv', label: 'WMV' },
  { value: 'flv', label: 'FLV' },
]

const activeTab = ref<'public' | 'space'>('public')
const dataList = ref<API.Video[]>([])
const total = ref(0)

const searchParams = reactive<API.VideoQueryRequest & { bePublic?: boolean; beSpace?: boolean }>({
  current: 1,
  pageSize: 20,
  sortField: 'createTime',
  sortOrder: 'descend',
  bePublic: true,
  beSpace: false,
})

const columns = [
  { title: '标题', dataIndex: 'title' },
  { title: '格式', dataIndex: 'fileFormat', width: 80 },
  { title: '转码', dataIndex: 'transcodeStatus', width: 90 },
  { title: '上传者', dataIndex: 'userId', width: 80 },
  { title: '空间', dataIndex: 'spaceId', width: 80 },
  { title: '审核', dataIndex: 'reviewStatus', width: 80 },
  { title: '创建时间', dataIndex: 'createTime', width: 160 },
  { title: '操作', key: 'action', width: 200, fixed: 'right' as const },
]

const pagination = computed(() => ({
  current: searchParams.current,
  pageSize: searchParams.pageSize,
  total: total.value,
  showTotal: (t: number) => `共 ${t} 条`,
}))

const reviewColor = (status?: number) => {
  if (status === VIDEO_REVIEW_STATUS_ENUM.PASS) return 'green'
  if (status === VIDEO_REVIEW_STATUS_ENUM.REJECT) return 'red'
  return 'orange'
}

const transcodeColor = (status?: string) => {
  if (status === 'completed') return 'green'
  if (status === 'processing') return 'blue'
  if (status === 'failed') return 'red'
  return 'default'
}

const fetchData = async () => {
  const params: API.VideoQueryRequest = { ...searchParams }
  const res = await getVideoList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取视频列表失败')
  }
}

const doTabChange = () => {
  if (activeTab.value === 'public') {
    searchParams.bePublic = true
    searchParams.beSpace = false
    searchParams.spaceId = undefined
  } else {
    searchParams.bePublic = false
    searchParams.beSpace = true
  }
  searchParams.current = 1
  fetchData()
}

const doSearch = () => {
  searchParams.current = 1
  fetchData()
}

const doTableChange = (pag: { current: number; pageSize: number }) => {
  searchParams.current = pag.current
  searchParams.pageSize = pag.pageSize
  fetchData()
}

const handleReview = async (record: API.Video, reviewStatus: number) => {
  const res = await reviewVideo({
    id: record.id,
    reviewStatus,
    reviewMessage: reviewStatus === VIDEO_REVIEW_STATUS_ENUM.PASS ? '管理员操作通过' : '管理员操作拒绝',
  })
  if (res.data.code === 0) {
    message.success('审核成功')
    fetchData()
  } else {
    message.error('操作失败，' + res.data.message)
  }
}

const handleDelete = async (record: API.Video) => {
  const res = await deleteVideo({ id: record.id! })
  if (res.data.code === 0) {
    message.success('删除成功')
    fetchData()
  } else {
    message.error('删除失败，' + res.data.message)
  }
}

onMounted(fetchData)
</script>
