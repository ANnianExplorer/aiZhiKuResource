<template>
  <div id="spaceDetailPage">
    <!-- 空间信息 -->
    <a-flex justify="space-between">
      <h2>{{ space.spaceName }}（{{ SPACE_TYPE_MAP[space.spaceType] }}）</h2>
      <a-space size="middle">
        <a-button
          type="primary"
          :href="`/add_picture?spaceId=${id}`"
          v-if="canUploadPicture"
        >
          + 创建图片
        </a-button>
        <a-button
          type="primary"
          ghost
          :icon="h(TeamOutlined)"
          :href="`/spaceUserManage/${id}`"
          v-if="canManageSpaceUser"
        >
          成员管理
        </a-button>
        <a-button
          type="primary"
          ghost
          :icon="h(BarChartOutlined)"
          :href="`/space_analyze?spaceId=${id}`"
          v-if="canManageSpaceUser"
        >
          空间分析
        </a-button>
        <a-button
          :icon="h(EditOutlined)"
          @click="doBatchEdit"
          v-if="canEditPicture"
        >
          批量编辑
        </a-button>
        <a-tooltip
          :title="`占用空间 ${formatSize(space.totalSize)} / ${formatSize(space.maxSize)}`"
        >
          <a-progress
            type="circle"
            :percent="((space.totalSize * 100) / space.maxSize).toFixed(1)"
            :size="42"
          />
        </a-tooltip>
      </a-space>
    </a-flex>
    <!-- 搜索表单 -->
    <PictureSearchForm :onSearch="onSearch" />
    <!-- 按颜色搜索 -->
    <a-form-item label="按颜色搜索" style="margin-top: 16px">
      <color-picker format="hex" @pureColorChange="onColorChange" />
    </a-form-item>
    <div style="margin-bottom: 16px" />
    <div style="margin-bottom: 16px" />
    <!-- 图片列表 -->
    <PictureList
      :dataList="dataList"
      :loading="loading"
      :show-op="true"
      :canSearch="true"
      :canEdit="canEditPicture"
      :canDelete="canDeletePicture"
      :onReload="fetchData"
    />
    <a-pagination
      style="text-align: right"
      v-model:current="searchParams.current"
      v-model:pageSize="searchParams.pageSize"
      :total="total"
      :show-total="() => `图片总数 ${total} / ${space.maxCount}`"
      @change="onPageChange"
    />
  </div>
  <EditBatchPictureModal
    ref="batchEditPictureModalRef"
    :spaceId="id"
    :pictureList="dataList"
    :onSuccess="onBatchEditPictureSuccess"
  />
</template>
<script setup lang="ts">
import { getSpaceVoById } from '@/api/spaceController'
import {
  getPictureVoList,
  searchPictureByColor
} from '@/api/pictureController'
import { SPACE_LEVEL_ENUM, SPACE_LEVEL_OPTIONS, SPACE_PERMISSION_ENUM, SPACE_TYPE_MAP } from '@/constants/space'
import { computed, h, onMounted, reactive, ref, watch } from 'vue'
import { message } from 'ant-design-vue'
import { formatSize } from '@/utils'
import PictureList from '@/components/picture/PictureList.vue'
import { EditOutlined, BarChartOutlined, TeamOutlined } from '@ant-design/icons-vue'
import PictureSearchForm from '@/components/picture/PictureSearchForm.vue'
import { ColorPicker } from 'vue3-colorpicker'
import 'vue3-colorpicker/style.css'
import EditBatchPictureModal from '@/components/picture/EditBatchPictureModal.vue'

const props = defineProps<{
  id: number | string
}>()
const space = ref<API.SpaceVO>({})

// 通用权限检查函数
function createPermissionChecker(permission: string) {
  return computed(() => {
    return (space.value.permissionList ?? []).includes(permission)
  })
}

// 定义权限检查
const canManageSpaceUser = createPermissionChecker(SPACE_PERMISSION_ENUM.SPACE_USER_MANAGE)
const canUploadPicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_UPLOAD)
const canEditPicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_EDIT)
const canDeletePicture = createPermissionChecker(SPACE_PERMISSION_ENUM.PICTURE_DELETE)

// 获取空间详情
const fetchSpaceDetail = async () => {
  try {
    const res = await getSpaceVoById({
      id: props.id
    })
    if (res.data.code === 0 && res.data.data) {
      space.value = res.data.data
    } else {
      message.error('获取空间详情失败，' + res.data.message)
    }
  } catch (e: any) {
    message.error('获取空间详情失败：' + e.message)
  }
}
// 数据
const dataList = ref([])
const total = ref(0)
const loading = ref(true)

// 搜索条件
const searchParams = ref<API.PictureQueryRequest>({
  current: 1,
  pageSize: 12,
  sortField: 'createTime',
  sortOrder: 'descend'
})

// 分页参数
const onPageChange = (page, pageSize) => {
  searchParams.value.current = page
  searchParams.value.pageSize = pageSize
  fetchData()
}

/**
 * 按颜色搜索
 */
const onColorChange = async (color: string) => {
  const res = await searchPictureByColor({
    picColor: color,
    spaceId: props.id
  })
  if (res.data.code === 0 && res.data.data) {
    const data = res.data.data ?? []
    dataList.value = data
    total.value = data.length
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
}

// 获取数据
const fetchData = async () => {
  loading.value = true
  // 转换搜索参数
  const params = {
    ...searchParams.value
  }
  params.spaceId = props.id
  console.log('params', params)
  const res = await getPictureVoList(params)
  console.log('res', res)
  if (res.data.data) {
    console.log('res.data.data', res.data.data)
    dataList.value = res.data.data.records ?? []
    console.log('dataList.value', dataList.value)
    total.value = res.data.data.total ?? 0
  } else {
    message.error('获取数据失败，' + res.data.message)
  }
  console.log('dataList', dataList.value)
  loading.value = false
}
// 搜索
const onSearch = (newSearchParams: API.PictureQueryRequest) => {
  searchParams.value = {
    ...searchParams.value,
    ...newSearchParams,
    current: 1 // 搜索时重置到第一页
  }
  fetchData()
}
// ===================================== 批量编辑 =================================
// 编辑弹窗引用
const batchEditPictureModalRef = ref()

// 批量编辑成功后，刷新数据
const onBatchEditPictureSuccess = () => {
  fetchData()
}
// 打开批量编辑弹窗
const doBatchEdit = () => {
  if (batchEditPictureModalRef.value) {
    batchEditPictureModalRef.value.openModal()
  }
}
// 切换空间时（id发生变化），应该重新获取空间信息和图片列表。可以使用 watch 来监听空间 id 变量实现
watch(
  () => props.id,
  (newSpaceId) => {
    fetchSpaceDetail()
    fetchData()
  }
)

// ===================================== 批量编辑 =================================
// 页面加载时请求一次
onMounted(() => {
  fetchData()
  fetchSpaceDetail()
})
</script>
<style scoped></style>

<!--

父组件 SpaceDetailPage
├── batchEditPictureModalRef (ref引用)
│   └── 指向 → 子组件 EditBatchPictureModal 实例
│
├── 传递给子组件的 Props:
│   ├── spaceId: id (当前空间ID)
│   ├── pictureList: dataList (当前页图片列表)
│   └── onSuccess: onBatchEditPictureSuccess (回调函数)
│
└── 调用链:
    用户点击 → doBatchEdit()
              → batchEditPictureModalRef.value.openModal()
              → 子组件 visible = true
              → 弹窗显示
              → 用户提交表单
              → handleSubmit()
              → editPictureByBatch API
              → 成功则调用 props.onSuccess()
              → 回到父组件 onBatchEditPictureSuccess()
              → fetchData() 刷新数据
              → closeModal() 关闭弹窗
ref 引用机制：父组件通过 ref 获取子组件实例
defineExpose：Vue 3 Composition API 中显式暴露方法
Props 传递：父传子通过 props（spaceId、pictureList、onSuccess）
回调函数：子传父通过调用 props 中的函数
响应式更新：visible 变化自动触发弹窗显示/隐藏
-->
