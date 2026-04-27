<template>
  <div id="pictureManagePage">
    <a-flex justify="space-between">
      <h2>图片管理</h2>
      <a-space>
        <!--移除 target="_blank" 属性，让它在当前页面跳转而不是打开新标签页-->
        <a-button type="primary" href="/add_picture" >+ 创建图片</a-button>
        <a-button type="primary" href="/add_picture/batch" ghost>+ 批量创建图片</a-button>
      </a-space>
    </a-flex>

<!--    <a-tabs v-model:activeKey="spaceId">-->
<!--      <a-tab-pane key="public" tab="公共图库">-->

<!--      </a-tab-pane>-->
<!--      <a-tab-pane key="space" tab="私有空间" force-render>-->

<!--      </a-tab-pane>-->
<!--    </a-tabs>-->

<!--    <div style="margin-bottom: 16px" />-->
<!--    &lt;!&ndash; 搜索表单 &ndash;&gt;-->
<!--    <a-form layout="inline" :model="searchParams" @finish="doSearch">-->
<!--      <a-form-item label="关键词">-->
<!--        <a-input-->
<!--          v-model:value="searchParams.searchText"-->
<!--          placeholder="从名称和简介搜索"-->
<!--          allow-clear-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="类型">-->
<!--        <a-auto-complete-->
<!--          v-model:value="searchParams.category"-->
<!--          placeholder="请输入分类"-->
<!--          allowClear-->
<!--          :options="categoryOptions"-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="标签">-->
<!--        <a-select-->
<!--          v-model:value="searchParams.tags"-->
<!--          mode="tags"-->
<!--          placeholder="请输入标签"-->
<!--          style="min-width: 180px"-->
<!--          allow-clear-->
<!--          :options="tagOptions"-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item name="reviewStatus" label="审核状态">-->
<!--        <a-select-->
<!--          v-model:value="searchParams.reviewStatus"-->
<!--          style="min-width: 180px"-->
<!--          placeholder="请选择审核状态"-->
<!--          :options="PIC_REVIEW_STATUS_OPTIONS"-->
<!--          allow-clear-->
<!--        />-->
<!--      </a-form-item>-->
<!--      <a-form-item label="审核人">-->
<!--        <a-input v-model:value="searchParams.reviewerName" placeholder="请输入审核人姓名" allow-clear />-->
<!--      </a-form-item>-->
<!--      <a-form-item>-->
<!--        <a-button type="primary" html-type="submit">搜索</a-button>-->
<!--      </a-form-item>-->
<!--    </a-form>-->
    <div style="margin-bottom: 16px" />
    <a-tabs v-model:activeKey="activeTab" @change="doTabChange">
      <!-- 公共图库 Tab -->
      <a-tab-pane key="public" tab="公共图库">
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="从名称和简介搜索" allow-clear />
          </a-form-item>
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" placeholder="请输入标签" style="min-width: 180px" allow-clear :options="tagOptions" />
          </a-form-item>
          <!-- 公共图库保留审核信息搜索 -->
          <a-form-item name="reviewStatus" label="审核状态">
            <a-select v-model:value="searchParams.reviewStatus" style="min-width: 180px" placeholder="请选择审核状态" :options="PIC_REVIEW_STATUS_OPTIONS" allow-clear />
          </a-form-item>
          <a-form-item label="审核人">
            <a-input v-model:value="searchParams.reviewerName" placeholder="请输入审核人姓名" allow-clear />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>

      <!-- 私有空间 Tab -->
      <a-tab-pane key="space" tab="私有空间" force-render>
        <a-form layout="inline" :model="searchParams" @finish="doSearch">
          <a-form-item label="关键词">
            <a-input v-model:value="searchParams.searchText" placeholder="从名称和简介搜索" allow-clear />
          </a-form-item>
          <!-- 新增空间维度的搜索 -->
          <a-form-item label="空间 ID">
            <a-input v-model:value="searchParams.spaceId" placeholder="请输入空间 ID" allow-clear />
          </a-form-item>
          <!-- 暂时提供空间名称字段体验，需要后端 PictureQueryRequest 配合增加 spaceName 字段支持 -->
          <!-- <a-form-item label="空间名称">
            <a-input v-model:value="searchParams.spaceName" placeholder="请输入空间名称" allow-clear />
          </a-form-item> -->
          <a-form-item label="类型">
            <a-auto-complete v-model:value="searchParams.category" placeholder="请输入分类" allowClear :options="categoryOptions" />
          </a-form-item>
          <a-form-item label="标签">
            <a-select v-model:value="searchParams.tags" mode="tags" placeholder="请输入标签" style="min-width: 180px" allow-clear :options="tagOptions" />
          </a-form-item>
          <a-form-item>
            <a-button type="primary" html-type="submit">搜索</a-button>
          </a-form-item>
        </a-form>
      </a-tab-pane>
    </a-tabs>
    <div style="margin-bottom: 16px" />
    <!-- 表格 -->
    <a-table
      :columns="columns"
      :data-source="dataList"
      :pagination="pagination"
      :scroll="{ x: 'max-content' }"
      @change="doTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.dataIndex === 'url'">
          <a-image :src="record.url" :width="120" />
        </template>
        <template v-if="column.dataIndex === 'tags'">
          <a-space wrap>
            <a-tag v-for="tag in JSON.parse(record.tags || '[]')" :key="tag">
              {{ tag }}
            </a-tag>
          </a-space>
        </template>
        <template v-if="column.dataIndex === 'picInfo'">
          <div>格式：{{ record.picFormat }}</div>
          <div>宽度：{{ record.picWidth }}</div>
          <div>高度：{{ record.picHeight }}</div>
          <div>宽高比：{{ record.picScale }}</div>
          <div>大小：{{ (record.picSize / 1024).toFixed(2) }}KB</div>
        </template>
        <template v-if="column.dataIndex === 'reviewMessage'">
          <div>
            审核状态：
            <a-tag v-if="record.reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS" color="green">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
            <a-tag v-else-if="record.reviewStatus === PIC_REVIEW_STATUS_ENUM.REJECT" color="red">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
            <a-tag v-else color="blue">
              {{ PIC_REVIEW_STATUS_MAP[record.reviewStatus] }}
            </a-tag>
          </div>
          <div>审核信息：{{ record.reviewMessage }}</div>
          <div>审核人：{{ record.reviewerName }}</div>
          <div v-if="record.reviewTime">
            审核时间：{{ dayjs(record.reviewTime).format('YYYY-MM-DD HH:mm:ss') }}
          </div>
        </template>
        <template v-if="column.dataIndex === 'createTime'">
          {{ dayjs(record.createTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-if="column.dataIndex === 'editTime'">
          {{ dayjs(record.editTime).format('YYYY-MM-DD HH:mm:ss') }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space wrap>
            <a-popconfirm
              v-if="record.reviewStatus !== PIC_REVIEW_STATUS_ENUM.PASS"
              title="确定要通过审核吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="handleReview(record, PIC_REVIEW_STATUS_ENUM.PASS)"
            >
              <a-button type="link" size="small">通过</a-button>
            </a-popconfirm>
            <a-popconfirm
              v-if="record.reviewStatus !== PIC_REVIEW_STATUS_ENUM.REJECT"
              title="确定要拒绝审核吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="handleReview(record, PIC_REVIEW_STATUS_ENUM.REJECT)"
            >
              <a-button type="link" danger size="small">拒绝</a-button>
            </a-popconfirm>
            <a-button type="link" size="small" :href="`/add_picture?id=${record.id}`" target="_blank">
              编辑
            </a-button>
            <a-popconfirm
              title="确定要删除该图片吗？"
              ok-text="确定"
              cancel-text="取消"
              @confirm="doDelete(record.id)"
            >
              <a-button danger size="small">删除</a-button>
            </a-popconfirm>
          </a-space>
        </template>
      </template>
    </a-table>
  </div>
</template>
<script lang="ts" setup>
import { computed, onMounted, reactive, ref } from 'vue'
import {
  deletePicture,
  getPictureList, listPictureTagCategory,
  reviewPicture

} from '@/api/pictureController'
import { message } from 'ant-design-vue'
import {
  PIC_REVIEW_STATUS_ENUM,
  PIC_REVIEW_STATUS_MAP,
  PIC_REVIEW_STATUS_OPTIONS,
} from '@/constants/picture'
import dayjs from 'dayjs'
import { getUserById } from '@/api/adminUserController'
import PictureUpload from '@/components/picture/upload/PictureUpload.vue'
import UrlPictureUpload from '@/components/picture/upload/URLPictureUpload.vue'

const columns = [
  {
    title: 'id',
    dataIndex: 'id',
    width: 80,
  },
  {
    title: '图片',
    dataIndex: 'url',
  },
  {
    title: '名称',
    dataIndex: 'name',
  },
  {
    title: '简介',
    dataIndex: 'introduction',
    ellipsis: true,
  },
  {
    title: '类型',
    dataIndex: 'category',
  },
  {
    title: '标签',
    dataIndex: 'tags',
  },
  {
    title: '图片信息',
    dataIndex: 'picInfo',
  },
  {
    title: '用户 id',
    dataIndex: 'userId',
    width: 80,
  },
  {
    title: '空间 id',
    dataIndex: 'spaceId',
    width: 80,
  },
  {
    title: '审核信息',
    dataIndex: 'reviewMessage',
  },
  {
    title: '创建时间',
    dataIndex: 'createTime',
  },
  {
    title: '编辑时间',
    dataIndex: 'editTime',
  },
  {
    title: '操作',
    key: 'action',
  },
]

// 定义数据
const dataList = ref<API.Picture[]>([])
const total = ref(0)
const tagOptions = ref<string[]>([])
const categoryOptions = ref<string[]>([])
// 通过接口得到
const getTagAndCategoryList = async () => {
  const res = await listPictureTagCategory()
  if (res.data.code === 0 && res.data.data) {
    tagOptions.value = (res.data.data.tagList ?? []).map((data: string) => {
      return {
        value: data,
        label: data,
      }
    })
    categoryOptions.value = (res.data.data.categoryList ?? []).map((data: string) => {
      return {
        value: data,
        label: data,
      }
    })
  }
}
// 搜索条件
const searchParams = reactive<API.PictureQueryRequest>({
  current: 1,
  pageSize: 10,
  sortField: 'createTime',
  sortOrder: 'descend',
  bePublic: true,
  beSpace: false,
})

// 定义当前激活的 Tab
const activeTab = ref<'public' | 'space'>('public')

// Tab 切换时的回调
const doTabChange = (key: string) => {
  // 切换选项卡时重置页码
  searchParams.current = 1
  // 触发刷新
  fetchData()
}


// 获取数据
const fetchData = async () => {
  // 核心：不要直接把响应式对象原封不动丢到包含扩展逻辑的请求里
  // 这里必须要显式地给 nullSpaceId 赋值（或删除），避免缓存残留
  const params: API.PictureQueryRequest = { ...searchParams }

  if (activeTab.value === 'space') {
    // 公共图库：必须确保 spaceId 被置空，且带上 nullSpaceId 标识
    params.bePublic = false
    params.beSpace = true
    params.reviewStatus = PIC_REVIEW_STATUS_ENUM.PASS
  }

  const res = await getPictureList(params)
  if (res.data.code === 0 && res.data.data) {
    dataList.value = res.data.data.records ?? []
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
}
// // 获取数据
// const fetchData = async () => {
//   const res = await getPictureList({
//     ...searchParams,
//     nullSpaceId: true,
//   })
//   if (res.data.code === 0 && res.data.data) {
//     dataList.value = res.data.data.records ?? []
//     total.value = res.data.data.total ?? 0
//   } else {
//     message.error('获取数据失败，' + res.data.message)
//   }
// }

// 页面加载时获取数据，请求一次
onMounted(() => {
  fetchData()
  getTagAndCategoryList()
})

// 分页参数
const pagination = computed(() => {
  return {
    current: searchParams.current,
    pageSize: searchParams.pageSize,
    total: total.value,
    showSizeChanger: true,
    showTotal: (total) => `共 ${total} 条`,
  }
})

// 表格变化之后，重新获取数据
const doTableChange = (page: any) => {
  searchParams.current = page.current
  searchParams.pageSize = page.pageSize
  fetchData()
}

// 搜索数据
const doSearch = () => {
  // 重置页码
  searchParams.current = 1
  fetchData()
}

// 删除数据
const doDelete = async (id: string) => {
  if (!id) {
    return
  }
  const res = await deletePicture({ id })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 刷新数据
    fetchData()
  } else {
    message.error('删除失败')
  }
}

// 审核图片
const handleReview = async (record: API.Picture, reviewStatus: number) => {
  const reviewMessage =
    reviewStatus === PIC_REVIEW_STATUS_ENUM.PASS ? '管理员操作通过' : '管理员操作拒绝'
  const res = await reviewPicture({
    id: record.id,
    reviewStatus,
    reviewMessage,
  })
  if (res.data.code === 0 && res.data.data) {
    message.success('审核操作成功')
    // 重新获取列表数据
    fetchData()
  } else {
    message.error('审核操作失败，' + res.data.message)
  }
}
// const reviewerNameMap = reactive<Record<number, string>>({})
// // 得到审核人用户名
// const getReviewName = async (reviewerId: number) => {
//   if (!reviewerId) {
//     return ''
//   }
//   const res = await getUserById({
//     id: reviewerId
//   })
//   if (res.data.code === 0 && res.data.data) {
//     // console.log(res.data.data)
//     // console.log(res.data.data.userName)
//     reviewerNameMap[reviewerId] = res.data.data.userName as string
//   } else {
//     return ''
//   }
// }

</script>
<style scoped>
#pictureManagePage {
  /* 允许容器滚动，防止受外层布局高度缩减影响 */
  height: calc(100vh - 120px);
  overflow-y: auto;
  /* 隐藏滚动条但保留滚动功能 */
  scrollbar-width: none; /* Firefox */
  -ms-overflow-style: none; /* IE and Edge */
}
/* Chrome, Safari, Opera 隐藏滚动条 */
#pictureManagePage::-webkit-scrollbar {
  display: none;
}
</style>
