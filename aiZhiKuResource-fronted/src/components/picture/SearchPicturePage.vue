<template>
  <div id="searchPicturePage" class="search-page-container az-page">
    <div class="header-section az-glass">
      <div class="title-row">
        <a-typography-title level="2" class="page-title">
          以图搜图
        </a-typography-title>
        <a-button class="goBack" shape="round" @click="goBack()">
          返回上一页
        </a-button>
      </div>
      <p>根据来源图片查找相似内容，后续会与资源库搜索、标签搜索统一为完整检索中心。</p>
      <div class="action-row">
        <a-button class="reSearch" shape="round" @click="fetchData">
          重新搜索 baidu
        </a-button>
        <a-button class="reSearch" shape="round" @click="doSearch2()">
          重新搜索 360
        </a-button>
      </div>
<!--      <a-typography-text type="secondary">
        查找更多高清相似图片
      </a-typography-text>-->
    </div>

    <section class="original-section az-glass">
      <div class="section-heading">
        <span class="az-pill">来源图片</span>
        <strong>{{ picture.name || '原图' }}</strong>
      </div>
      <div class="original-image-wrapper">
      <a-card class="original-image-card" hoverable>
        <template #cover>
          <!-- 增加 v-if 确保图片地址存在后再渲染，避免出现裂图 -->
          <img
            v-if="picture.thumbnailUrl || picture.accessUrl || picture.url"
            class="original-image"
            :alt="picture.name"
            :src="picture.thumbnailUrl || picture.accessUrl || picture.url"
          />
          <!-- 没有加载出图片前显示占位 -->
          <div v-else class="image-placeholder">
            <a-spin />
          </div>
        </template>
<!--
        <a-card-meta :title="picture.name ?? '未知图片'" :description="picture.category ?? '无分类'" />
-->
      </a-card>
      </div>
    </section>

    <!-- 正在加载提示 -->
    <div class="loading-container az-glass" v-if="loading">
      <a-spin size="large" />
      <div class="loading-text">正在全网努力为您匹配相似图像，请稍候...</div>
    </div>

    <!-- 图片列表 -->
    <section v-else-if="dataList.length > 0" class="result-section">
      <div class="result-heading">
        <div>
          <h2 class="az-section-title">识图结果</h2>
          <p class="az-muted">点击结果可打开来源页面。</p>
        </div>
        <span class="az-pill">{{ dataList.length }} 条结果</span>
      </div>
      <a-list
      :grid="{ gutter: 16, xs: 1, sm: 2, md: 3, lg: 4, xl: 5, xxl: 6 }"
      :data-source="dataList"
      >
      <template #renderItem="{ item }">
        <a-list-item style="padding: 0">
          <!-- 动态绑定跳转链接，可以根据实际返回值进行调整，这里兼容了 fromUrl -->
          <a :href="item.fromUrl || item.imgUrl" target="_blank">
            <a-card hoverable class="result-card">
              <template #cover>
                <!-- 根据 if360 变量动态决定显示哪个字段作为图片地址 -->
                <img class="result-image" :src="if360 ? item.imgUrl : item.thumbUrl" alt="搜索结果" />
              </template>
            </a-card>
          </a>
        </a-list-item>
      </template>
      </a-list>
    </section>

    <!-- 搜索结果为空 -->
    <a-empty v-else description="未找到相关的相似图片" style="margin-top: 60px" />
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getPictureVoById, searchPictureByPicture, searchPictureByPictureSo360 } from '@/api/pictureController'
import { message } from 'ant-design-vue'
import router from '@/router'

const route = useRoute()
const if360 = ref(false)

// 图片 id
const pictureId = computed(() => {
  return route.query?.pictureId
})

const picture = ref<API.PictureVO>({})

const dataList1 = ref<API.ImageSearchResult[]>([])
const dataList2 = ref<API.So360ImageSearchResult[]>([])
const loading = ref(false)

// 使用 computed 动态获取要显示的数据列表
const dataList = computed(() => {
  return if360.value ? dataList2.value : dataList1.value
})

// 获取搜图结果
const fetchData = async () => {
  loading.value = true
  if360.value = false // 切换到模式1，展示 dataList1
  try {
    const res = await searchPictureByPicture({
      pictureId: pictureId.value ? pictureId.value : undefined,
    })
    if (res.data.code === 0 && res.data.data) {
      message.success('获取模式1数据成功')
      dataList1.value = res.data.data ?? []
    } else {
      message.error('获取数据失败，' + res.data.message)
    }
  } finally {
    loading.value = false
  }
}

// 重新搜索2 根据360
const doSearch2 = async () => {
  loading.value = true
  if360.value = true // 切换到模式2，展示 dataList2
  try {
    const res = await searchPictureByPictureSo360({
      pictureId: pictureId.value ? pictureId.value : undefined,
    })
    if (res.data.code === 0 && res.data.data) {
      message.success('获取模式2数据成功')
      dataList2.value = res.data.data ?? []
    } else {
      message.error('获取数据失败，' + res.data.message)
    }
  } finally {
    loading.value = false
  }
}

// 页面加载时请求一次
onMounted(() => {
  fetchData()
})

// 获取老数据
const getOldPicture = async () => {
  // 获取数据
  const id = route.query?.pictureId
  if (id) {
    const res = await getPictureVoById({
      id: id,
    })
    if (res.data.code === 0 && res.data.data) {
      picture.value = res.data.data
    }
  }
}

const goBack = () => {
  router.back()
}

onMounted(() => {
  getOldPicture()
})
</script>

<style scoped>
.search-page-container {
  padding-bottom: 44px;
}

.header-section {
  padding: 30px;
  border-radius: 34px;
  margin-bottom: 22px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease;
}

.header-section:hover,
.original-section:hover,
.loading-container:hover {
  transform: translateY(-4px);
  box-shadow: var(--az-shadow-float);
}

.header-section p {
  max-width: 680px;
  margin: 0 auto 18px;
  color: var(--az-text-secondary);
  text-align: center;
  line-height: 1.8;
}

.original-image-wrapper {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

.original-section {
  padding: 22px;
  border-radius: 32px;
  margin-bottom: 28px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease;
}

.section-heading,
.result-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.section-heading strong {
  color: var(--az-text-primary);
  font-size: 20px;
}

.original-image-card {
  width: 280px;
  border-radius: 28px;
  overflow: hidden;
  border: 0;
  box-shadow: var(--az-shadow-soft);
  transition: all 0.3s;
}

.original-image-card:hover {
  transform: translateY(-4px);
  box-shadow: var(--az-shadow-float);
}

.original-image {
  width: 100%;
  height: 220px;
  object-fit: cover;
  background-color: var(--az-surface-muted);
}

.image-placeholder {
  height: 120px;
  display: flex;
  align-items: center;
  justify-content: center;
  background-color: var(--az-surface-muted);
}

.loading-container {
  text-align: center;
  padding: 60px 0;
  border-radius: 32px;
}

.loading-text {
  margin-top: 16px;
  color: var(--az-text-secondary);
  font-size: 16px;
}

.result-card {
  border-radius: 24px;
  overflow: hidden;
  border: 1px solid rgba(255, 255, 255, 0.72);
  background: rgba(255, 255, 255, 0.56);
  box-shadow: var(--az-shadow-soft);
  transition: all 0.3s cubic-bezier(0.25, 0.8, 0.25, 1);
}

.result-card:hover {
  transform: translateY(-6px);
  box-shadow: var(--az-shadow-float);
}

/* 避免图片放大超出圆角边框 */
.result-card :deep(.ant-card-cover) {
  overflow: hidden;
}

.result-image {
  width: 100%;
  height: 200px;
  object-fit: cover;
  transition: transform 0.3s ease;
}

.result-card:hover .result-image {
  transform: scale(1.05); /* 鼠标悬浮微微放大图片，增加互动感 */
}
.title-row {
  display: flex;
  align-items: center;
  justify-content: center;
  position: relative;
  margin-bottom: 16px;
}

.page-title {
  margin: 0 !important;
  font-weight: bold;
}

.goBack {
  position: absolute;
  right: 0;
  flex-shrink: 0;
}

.action-row {
  margin-bottom: 16px;
  display: flex;
  gap: 10px;
  justify-content: center;
}
</style>
