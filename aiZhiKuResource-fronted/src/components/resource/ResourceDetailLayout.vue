<template>
  <div class="resource-detail-layout">
    <aside v-if="resourceId" class="resource-interactions" aria-label="资源互动">
      <InteractionBar
        :key="resourceId"
        :target-type="resourceType"
        :target-id="resourceId"
        :author-id="authorId"
        :comments-open="commentsOpen"
        @open-comments="openComments"
      />
    </aside>

    <article class="resource-main">
      <header class="resource-heading">
        <div class="resource-title">
          <span class="resource-kind">{{ RESOURCE_TYPE_LABEL[resourceType] }}</span>
          <h1>{{ title || '未命名资源' }}</h1>
          <div v-if="resourceId" class="resource-author">
            <a-avatar :size="23" :src="authorAvatar" />
            <span>{{ authorName || '匿名用户' }}</span>
            <span v-if="visibility" class="resource-visibility">
              <LockOutlined v-if="visibility !== 'shared'" aria-hidden="true" />
              {{ RESOURCE_VISIBILITY_MAP[visibility] || visibility }}
            </span>
          </div>
        </div>
        <div class="resource-actions">
          <slot name="actions" />
          <a-dropdown v-if="resourceId && $slots.manage" :trigger="['click']" placement="bottomRight">
            <button type="button" class="manage-trigger" aria-label="管理资源" aria-haspopup="menu" title="管理资源">
              <EllipsisOutlined aria-hidden="true" />
            </button>
            <template #overlay>
              <a-menu><slot name="manage" /></a-menu>
            </template>
          </a-dropdown>
        </div>
      </header>

      <section class="resource-preview" :class="'preview-' + resourceType" aria-label="资源预览">
        <slot name="preview" />
      </section>

      <section class="resource-summary" aria-label="资源信息">
        <div v-if="description">
          <h2 class="summary-heading">资源简介</h2>
          <p class="resource-description">{{ description }}</p>
        </div>
        <dl class="resource-metadata">
          <div v-for="item in metadata" :key="item.label">
            <dt>{{ item.label }}</dt>
            <dd>
              <i v-if="item.color" class="resource-swatch" :style="{ backgroundColor: item.color }" aria-hidden="true" />
              {{ item.value }}
            </dd>
          </div>
        </dl>

        <div v-if="categoryPath?.length || tags?.length" class="resource-taxonomy">
          <a-breadcrumb v-if="categoryPath?.length">
            <a-breadcrumb-item v-for="category in categoryPath" :key="category.id">
              {{ category.name }}
            </a-breadcrumb-item>
          </a-breadcrumb>
          <div v-if="tags?.length" class="resource-tags">
            <button
              v-for="tag in tags"
              :key="tag.id ?? tag.name"
              type="button"
              :disabled="!tag.name"
              @click="tag.name && emit('tag-select', tag.name)"
            >
              <ResourceFilterIcon :name="tag.name" :icon="tag.icon" />{{ tag.name }}
            </button>
          </div>
        </div>
      </section>
    </article>

    <a-drawer
      v-if="resourceId && commentsVisited"
      v-model:open="commentsOpen"
      title="评论"
      placement="left"
      width="min(432px, calc(100vw - 16px))"
      :body-style="{ padding: '0' }"
      :mask-style="{ backgroundColor: 'rgba(25, 36, 32, 0.28)' }"
    >
      <CommentPanel
        :key="resourceId"
        :target-type="resourceType"
        :target-id="String(resourceId)"
        :author-id="authorId"
        embedded
      />
    </a-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { EllipsisOutlined, LockOutlined } from '@ant-design/icons-vue'
import { RESOURCE_TYPE_LABEL, RESOURCE_VISIBILITY_MAP } from '@/constants/resource'
import ResourceFilterIcon from '@/components/tag/ResourceFilterIcon.vue'
import CommentPanel from './CommentPanel.vue'
import InteractionBar from './InteractionBar.vue'

defineProps<{
  resourceType: 'picture' | 'document' | 'video'
  resourceId?: number | string
  title?: string
  description?: string
  authorId?: number | string
  authorName?: string
  authorAvatar?: string
  visibility?: string
  categoryPath?: API.CategoryUserVO[]
  tags?: Pick<API.TagVO, 'id' | 'name' | 'icon'>[]
  metadata: { label: string; value: string | number; color?: string }[]
}>()

const emit = defineEmits<{ 'tag-select': [name: string] }>()

const commentsOpen = ref(false)
const commentsVisited = ref(false)

const openComments = () => {
  commentsVisited.value = true
  commentsOpen.value = true
}
</script>

<style scoped>
.resource-detail-layout {
  --resource-preview-height: clamp(300px, 56svh, 570px);
  display: grid;
  grid-template-columns: 48px minmax(0, 1fr);
  align-items: start;
  gap: 20px;
  width: min(100%, 1170px);
  margin-inline: auto;
  padding: 8px 18px 34px;
}

.resource-main {
  grid-column: 2;
  grid-row: 1;
  min-width: 0;
}

.resource-interactions {
  grid-column: 1;
  grid-row: 1;
  position: sticky;
  top: 14px;
  z-index: 2;
  margin-top: clamp(110px, 25svh, 232px);
}

.resource-heading {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px 24px;
  margin-bottom: 15px;
}

.resource-title {
  flex: 1 1 320px;
  min-width: 0;
}

.resource-kind {
  color: #4b6959;
  font-size: 12px;
  font-weight: 650;
}

.resource-title h1 {
  margin: 3px 0 8px;
  color: #25362e;
  font-size: clamp(23px, 2.6vw, 36px);
  font-weight: 680;
  line-height: 1.15;
  overflow-wrap: anywhere;
}

.resource-author,
.resource-actions,
.resource-tags {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 8px;
}

.resource-author {
  color: #526159;
  font-size: 13px;
  overflow-wrap: anywhere;
}

.resource-visibility {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  border-radius: 4px;
  background: #e6eee7;
  color: #375749;
  font-size: 11px;
}

.resource-actions {
  gap: 7px;
}

.resource-actions :deep(.ant-btn) {
  min-height: 34px;
  box-shadow: none;
}

.manage-trigger {
  display: inline-grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 6px;
  background: #fafbf9;
  color: #25362e;
  font-size: 20px;
  cursor: pointer;
}

.manage-trigger:hover {
  background: #e6eee7;
}

.resource-preview {
  min-width: 0;
  overflow: hidden;
  border: 1px solid #27352e;
  border-radius: 14px;
  background: #192420;
}

.resource-preview.preview-document {
  border-color: #d6dfd7;
  background: #fff;
}

.resource-summary {
  display: grid;
  min-width: 0;
  gap: 10px;
  margin-top: 15px;
  padding-bottom: 8px;
}

.resource-description {
  max-width: 76ch;
  margin: 0;
  color: #33443b;
  line-height: 1.65;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.summary-heading {
  margin: 0 0 5px;
  color: #25362e;
  font-size: 14px;
  font-weight: 650;
}

.resource-metadata {
  display: flex;
  flex-wrap: wrap;
  gap: 5px 17px;
  margin: 0;
  padding: 9px 0;
  border-block: 1px solid #d5dfd6;
  font-size: 12px;
}

.resource-metadata > div,
.resource-metadata dd {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.resource-metadata dt {
  color: #58675e;
}

.resource-metadata dd {
  margin: 0;
  color: #25362e;
  font-weight: 650;
}

.resource-swatch {
  width: 11px;
  height: 11px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 3px;
}

.resource-taxonomy {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px 12px;
}

.resource-taxonomy :deep(.ant-breadcrumb) {
  font-size: 12px;
}

.resource-tags button {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 7px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 6px;
  background: #fafbf9;
  color: #39574a;
  font-size: 12px;
  cursor: pointer;
}

@media (max-width: 620px) {
  .resource-detail-layout {
    --resource-preview-height: clamp(230px, 46svh, 390px);
    grid-template-columns: minmax(0, 1fr);
    gap: 8px;
    padding: 0 14px 24px;
  }

  .resource-interactions {
    position: static;
    margin: 0 0 4px;
    padding: 5px 0 8px;
    border-bottom: 1px solid #d5dfd6;
  }

  .resource-main {
    grid-column: 1;
    grid-row: 2;
  }

  .resource-heading {
    gap: 8px;
    margin-bottom: 11px;
  }

  .resource-heading,
  .resource-title {
    flex-basis: auto;
  }

  .resource-preview {
    border-radius: 10px;
  }
}
</style>
