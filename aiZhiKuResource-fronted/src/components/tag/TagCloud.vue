<template>
  <div class="tag-cloud-wrapper">
    <div class="tag-cloud-header" v-if="title">
      <h3>{{ title }}</h3>
    </div>
    <div class="tag-cloud-body">
      <a-spin :spinning="loading">
        <div v-if="tags.length" class="tag-cloud-items">
          <a-tag
            v-for="tag in tags"
            :key="tag.id"
            :color="tag.color || undefined"
            :style="{
              fontSize: `${12 + (tag.weight ?? 1) * 1.5}px`,
              cursor: 'pointer',
              padding: '4px 12px',
              borderRadius: '16px',
            }"
            @click="handleClick(tag)"
          >
            {{ tag.name }}
            <span class="tag-cloud-count">({{ tag.count ?? 0 }})</span>
          </a-tag>
        </div>
        <a-empty v-else description="暂无标签" :image-style="{ height: '40px' }" />
      </a-spin>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch, onMounted } from 'vue'
import { getTagCloud } from '@/api/tagAdminController'

interface TagCloudItem {
  id?: number
  name?: string
  color?: string
  count?: number
  weight?: number
}

const props = withDefaults(
  defineProps<{
    /** 资源类型过滤 */
    targetType?: string
    /** 标签数量限制 */
    limit?: number
    /** 标题 */
    title?: string
  }>(),
  {
    limit: 30,
  },
)

const emit = defineEmits<{
  (e: 'select', tag: TagCloudItem): void
}>()

const tags = ref<TagCloudItem[]>([])
const loading = ref(false)

const fetchTags = async () => {
  loading.value = true
  try {
    const res = await getTagCloud({
      targetType: props.targetType,
      limit: props.limit,
    })
    if (res.data.code === 0 && res.data.data) {
      tags.value = res.data.data
    }
  } finally {
    loading.value = false
  }
}

const handleClick = (tag: TagCloudItem) => {
  emit('select', tag)
}

// targetType 变化时重新拉取（T-F35）
watch(() => props.targetType, fetchTags)

onMounted(() => {
  fetchTags()
})
</script>

<style scoped>
.tag-cloud-wrapper {
  padding: 16px;
}
.tag-cloud-header {
  margin-bottom: 12px;
}
.tag-cloud-header h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
}
.tag-cloud-body {
  min-height: 40px;
}
.tag-cloud-items {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
}
.tag-cloud-count {
  font-size: 10px;
  opacity: 0.65;
  margin-left: 2px;
}
</style>
