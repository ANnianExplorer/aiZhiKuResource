<template>
  <div class="mixed-resource-list">
    <ResourceListLayout
      :items="dataList"
      :waterfall="waterfall"
      :item-key="(resource) => resource.id == null ? undefined : `${resource.type}:${resource.id}`"
      :loading="loading"
    >
      <template #default="{ item: resource }">
        <article
          class="resource-card az-glass az-card-hover"
          :class="{ 'gallery-card': waterfall }"
          :style="waterfall ? { '--gallery-cover-ratio': resource.coverRatio } : undefined"
          :tabindex="waterfall ? 0 : undefined"
          @keydown.enter.self="doClick(resource)"
          @click="doClick(resource)"
        >
          <div class="cover-wrap">
            <img :alt="resource.title" :src="resource.coverUrl" loading="lazy" />
            <div class="cover-gradient" />
            <div class="type-pill">{{ resourceTypeMap[resource.type] }}</div>
            <div class="meta-pill">{{ resource.metaText }}</div>
            <div class="cover-info">
              <h3>{{ resource.title }}</h3>
              <p>{{ resource.description }}</p>
            </div>
          </div>
          <div class="card-body">
            <h3 v-if="waterfall" class="gallery-title">{{ resource.title }}</h3>
            <div class="author-line">
              <a-avatar :size="28" :src="resource.authorAvatar" />
              <span class="author-name">{{ resource.authorName }}</span>
            </div>
            <div class="tag-line">
              <span v-if="resource.category" class="category-tag">{{ resource.category }}</span>
              <span v-for="tag in resource.tags.slice(0, 3)" :key="tag" class="tag-item">{{ tag }}</span>
            </div>
          </div>
        </article>
      </template>
    </ResourceListLayout>
  </div>
</template>

<script setup lang="ts">
import ResourceListLayout from './ResourceListLayout.vue'
import { useRouter } from 'vue-router'
import type { ResourceCardModel, ResourceType } from '@/types/resource'
import { RESOURCE_TYPE } from '@/constants/resource'

withDefaults(
  defineProps<{
    dataList?: ResourceCardModel[]
    loading?: boolean
    waterfall?: boolean
    navFrom?: 'list' | 'space' | 'home'
  }>(),
  {
    dataList: () => [],
    loading: false,
    navFrom: 'home',
  },
)

const router = useRouter()

const resourceTypeMap: Record<ResourceType, string> = {
  picture: '图片',
  document: '文档',
  video: '视频',
  template: '模板',
  material: '素材',
  ai: 'AI',
}

const doClick = (resource: ResourceCardModel) => {
  const query = { from: 'home' }
  if (resource.type === RESOURCE_TYPE.DOCUMENT) {
    router.push({ path: `/document/${resource.id}`, query })
    return
  }
  if (resource.type === RESOURCE_TYPE.VIDEO) {
    router.push({ path: `/video/${resource.id}`, query })
    return
  }
  router.push({ path: `/picture/${resource.id}`, query })
}
</script>

<style scoped>
.mixed-resource-list :deep(.ant-list-item) {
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

.author-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tag-line {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.category-tag {
  max-width: 130px;
  min-height: 24px;
  display: inline-flex;
  align-items: center;
  padding: 0 10px;
  overflow: hidden;
  border-radius: var(--az-radius-pill);
  color: var(--az-accent-strong);
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: rgba(127, 155, 138, 0.14);
  border: 1px solid rgba(127, 155, 138, 0.25);
}

.tag-item {
  max-width: 100px;
  min-height: 20px;
  display: inline-flex;
  align-items: center;
  padding: 0 8px;
  overflow: hidden;
  border-radius: var(--az-radius-pill);
  color: var(--az-text-tertiary);
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
  background: rgba(255, 255, 255, 0.4);
  border: 1px solid var(--az-border-subtle);
}
</style>
