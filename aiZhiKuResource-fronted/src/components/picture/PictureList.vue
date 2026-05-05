<template>
  <div class="picture-list">
    <!-- 图片列表 -->
    <a-list
      :grid="{ gutter: 16, xs: 1, sm: 2, md: 3, lg: 4, xl: 5, xxl: 6 }"
      :data-source="dataList"
      :loading="loading"
    >
      <template #renderItem="{ item: picture }">
        <a-list-item style="padding: 0">
          <!-- 单张图片 -->
          <a-card hoverable @click="doClickPicture(picture)">
            <template #cover #placeholder>
              <img
                style="height: 180px; object-fit: cover"
                :alt="picture.name"
                :src="picture.thumbnailUrl ?? picture.url"
                loading="lazy"
                :preview="false"
              />
            </template>
            <a-card-meta :title="picture.name">
              <template #description>
                <a-flex>
                  <a-tag color="green">
                    {{ picture.category ?? '默认' }}
                  </a-tag>
                  <a-tag v-for="tag in picture.tags" :key="tag">
                    {{ tag }}
                  </a-tag>
                </a-flex>
              </template>
            </a-card-meta>
            <template v-if="showOp" #actions>
              <a-tooltip title="搜索" v-if="canSearch">
                <SearchOutlined @click="(e) => doSearch(picture, e)" />
              </a-tooltip>
              <a-tooltip title="分享">
                <ShareAltOutlined @click="(e) => doShare(picture, e)" />
              </a-tooltip>
              <a-tooltip v-if="canEdit" title="编辑">
                <EditOutlined @click="(e) => doEdit(picture, e)" />
              </a-tooltip>
              <a-popconfirm
                v-if="canDelete"
                title="确定要删除该图片吗？"
                ok-text="确定"
                cancel-text="取消"
                @confirm="(e) => doDelete(picture, e)"
              >
                <a-tooltip title="删除">
                  <DeleteOutlined @click="(e) => e.stopPropagation()" />
                </a-tooltip>
              </a-popconfirm>
            </template>
          </a-card>
        </a-list-item>
      </template>
    </a-list>
    <ShareModal ref="shareModalRef" :link="shareLink" />
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import {
  DeleteOutlined,
  EditOutlined,
  SearchOutlined,
  ShareAltOutlined,
} from '@ant-design/icons-vue'
import { deletePicture } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import { computed, onMounted, reactive, ref } from 'vue'
import ShareModal from '@/components/ShareModal.vue'

interface Props {
  dataList?: API.PictureVO[]
  loading?: boolean
  showOp?: boolean
  canSearch?: boolean
  canEdit?: boolean
  canDelete?: boolean
  onReload?: () => void
}
/*
使用 withDefaults：宽松（有默认值可不传）当组件有合理的默认行为时（如你的 PictureList，默认不显示操作按钮）
使用 defineProps：严格（可选需加 ?）当所有配置都应由父组件明确指定时
 */

const props = withDefaults(defineProps<Props>(), {
  dataList: () => [],
  loading: false,
  showOp: false,
  canSearch: false,
  canEdit: false,
  canDelete: false,
})

const router = useRouter()
// 跳转至图片详情页
const doClickPicture = (picture: API.PictureVO) => {
  router.push({
    path: `/picture/${picture.id}`,
  })
}

// 搜索
const doSearch = (picture, e) => {
  // // 阻止冒泡
  e.stopPropagation()
  // // 打开新的页面
  // window.open(`/search_picture?pictureId=${picture.id}`)
  // 使用路由跳转到搜索页面（当前窗口）
  router.push({
    path: '/search_picture',
    query: { pictureId: picture.id }
  })
}
// 编辑
const doEdit = (picture, e) => {
  e.stopPropagation()
  router.push({
    path: '/add_picture',
    query: {
      id: picture.id,
      spaceId: picture.spaceId,
    },
  })
}

// 删除
const doDelete = async (picture, e) => {
  e.stopPropagation()
  const id = picture.id
  if (!id) {
    return
  }
  const res = await deletePicture({ id })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 让外层刷新
    props?.onReload()
  } else {
    message.error('删除失败')
  }
}

// ----- 分享操作 ----
const shareModalRef = ref()
// 分享链接
const shareLink = ref<string>()
// 分享
const doShare = (picture, e) => {
  // 阻止冒泡，避免触发点击图片事件
  e.stopPropagation()
  // 生成分享链接，这样写的好处是，当项目上线后，可以自动适配域名和协议（http或https）
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}

</script>

<style scoped></style>
