<template>
  <div class="picture-list">
    <!-- 图片列表 -->
    <a-list
      :grid="{ gutter: 20, xs: 1, sm: 2, md: 2, lg: 3, xl: 4, xxl: 4 }"
      :data-source="dataList"
      :loading="loading"
    >
      <template #renderItem="{ item: picture }">
        <a-list-item style="padding: 0">
          <article class="resource-card az-glass az-card-hover" @click="doClickPicture(picture)">
            <div class="cover-wrap">
              <img
                :alt="picture.name || '资源封面'"
                :src="getImageUrl(picture)"
                loading="lazy"
              />
              <div class="cover-gradient"></div>
              <div class="type-pill">图片</div>
              <div class="meta-pill">{{ getMetaText(picture) }}</div>
              <div class="cover-info">
                <h3>{{ picture.name || '未命名资源' }}</h3>
                <p>{{ picture.introduction || '暂无简介，后续可在详情页完善资源描述。' }}</p>
              </div>
            </div>

            <div class="card-body">
              <div class="author-line">
                <a-avatar :size="28" :src="picture.user?.userAvatar" />
                <span>{{ picture.user?.userName || '匿名用户' }}</span>
              </div>
              <div class="tag-line">
                <span class="category-tag">{{ picture.category || '默认' }}</span>
                <span v-for="tag in picture.tags?.slice(0, 3)" :key="tag" class="tag-item">
                  {{ tag }}
                </span>
              </div>
            </div>

            <div v-if="showOp" class="card-actions" @click.stop>
              <a-tooltip title="搜索" v-if="canSearch">
                <button class="action-btn" @click="doSearch(picture, $event)">
                  <SearchOutlined />
                </button>
              </a-tooltip>
              <a-tooltip title="分享">
                <button class="action-btn" @click="doShare(picture, $event)">
                  <ShareAltOutlined />
                </button>
              </a-tooltip>
              <a-tooltip v-if="canEdit" title="编辑">
                <button class="action-btn" @click="doEdit(picture, $event)">
                  <EditOutlined />
                </button>
              </a-tooltip>
              <a-popconfirm
                v-if="canDelete"
                title="确定要删除该图片吗？"
                ok-text="确定"
                cancel-text="取消"
                @confirm="doDelete(picture)"
              >
                <a-tooltip title="删除">
                  <button class="action-btn danger" @click="$event.stopPropagation()">
                    <DeleteOutlined />
                  </button>
                </a-tooltip>
              </a-popconfirm>
            </div>
          </article>
        </a-list-item>
      </template>
    </a-list>
    <ShareModal ref="shareModalRef" title="分享资源" :link="shareLink || ''" />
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
import { ref } from 'vue'
import ShareModal from '@/components/ShareModal.vue'
import defaultLogo from '@/assets/logo.png'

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
const getImageUrl = (picture: API.PictureVO) => {
  return picture.thumbnailUrl || picture.url || defaultLogo
}

const getMetaText = (picture: API.PictureVO) => {
  if (picture.picFormat && picture.picWidth && picture.picHeight) {
    return `${picture.picFormat.toUpperCase()} · ${picture.picWidth}x${picture.picHeight}`
  }
  if (picture.picFormat) {
    return picture.picFormat.toUpperCase()
  }
  return '资源'
}

// 跳转至图片详情页
const doClickPicture = (picture: API.PictureVO) => {
  router.push({
    path: `/picture/${picture.id}`,
  })
}

// 搜索
const doSearch = (picture: API.PictureVO, e: MouseEvent) => {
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
const doEdit = (picture: API.PictureVO, e: MouseEvent) => {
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
const doDelete = async (picture: API.PictureVO) => {
  const id = picture.id
  if (!id) {
    return
  }
  const res = await deletePicture({ id: Number(id) })
  if (res.data.code === 0) {
    message.success('删除成功')
    // 让外层刷新
    props.onReload?.()
  } else {
    message.error('删除失败')
  }
}

// ----- 分享操作 ----
const shareModalRef = ref()
// 分享链接
const shareLink = ref<string>()
// 分享
const doShare = (picture: API.PictureVO, e: MouseEvent) => {
  // 阻止冒泡，避免触发点击图片事件
  e.stopPropagation()
  // 生成分享链接，这样写的好处是，当项目上线后，可以自动适配域名和协议（http或https）
  shareLink.value = `${window.location.protocol}//${window.location.host}/picture/${picture.id}`
  if (shareModalRef.value) {
    shareModalRef.value.openModal()
  }
}

</script>

<style scoped>
.picture-list :deep(.ant-list-item) {
  height: 100%;
}

.resource-card {
  position: relative;
  height: 100%;
  overflow: hidden;
  border-radius: 28px;
  cursor: pointer;
}

.cover-wrap {
  position: relative;
  height: 238px;
  overflow: hidden;
  border-radius: 26px 26px 18px 18px;
  background: var(--az-surface-muted);
}

.cover-wrap img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transition: transform 520ms var(--az-ease-soft), filter 520ms ease;
}

.resource-card:hover .cover-wrap img {
  transform: scale(1.05);
  filter: saturate(1.08);
}

.cover-gradient {
  position: absolute;
  inset: 0;
  background:
    linear-gradient(to top, rgba(18, 28, 22, 0.62), transparent 58%),
    linear-gradient(to bottom, rgba(18, 28, 22, 0.18), transparent 38%);
}

.type-pill,
.meta-pill {
  position: absolute;
  top: 14px;
  display: inline-flex;
  align-items: center;
  min-height: 28px;
  padding: 0 10px;
  border-radius: var(--az-radius-pill);
  color: #fff;
  font-size: 12px;
  background: rgba(18, 28, 22, 0.34);
  backdrop-filter: blur(14px);
}

.type-pill {
  left: 14px;
}

.meta-pill {
  right: 14px;
}

.cover-info {
  position: absolute;
  left: 16px;
  right: 16px;
  bottom: 16px;
  color: #fff;
}

.cover-info h3 {
  margin: 0;
  overflow: hidden;
  color: #fff;
  font-size: 18px;
  font-weight: 800;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cover-info p {
  display: -webkit-box;
  margin: 6px 0 0;
  overflow: hidden;
  color: rgba(255, 255, 255, 0.78);
  font-size: 12px;
  line-height: 1.5;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
}

.card-body {
  padding: 16px;
}

.author-line {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--az-text-secondary);
  font-size: 13px;
}

.tag-line {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.category-tag,
.tag-item {
  max-width: 110px;
  min-height: 26px;
  display: inline-flex;
  align-items: center;
  padding: 0 10px;
  overflow: hidden;
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
}

.category-tag {
  color: var(--az-accent-strong);
  background: rgba(127, 155, 138, 0.14);
}

.card-actions {
  display: flex;
  gap: 8px;
  padding: 0 16px 16px;
}

.action-btn {
  width: 34px;
  height: 34px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--az-border-subtle);
  border-radius: 13px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.action-btn:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.84);
  transform: translateY(-2px);
}

.action-btn.danger:hover {
  color: var(--az-danger);
}
</style>
