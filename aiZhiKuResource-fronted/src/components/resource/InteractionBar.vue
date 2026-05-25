<template>
  <section class="interaction-bar az-glass">
    <button v-for="item in actions" :key="item.label" @click="showComingSoon(item.label)">
      <component :is="item.icon" />
      <span>{{ item.label }}</span>
      <strong>{{ item.count }}</strong>
    </button>
  </section>
</template>

<script setup lang="ts">
import { CommentOutlined, HeartOutlined, LikeOutlined, StarOutlined } from '@ant-design/icons-vue'
import { showComingSoon } from '@/utils/featureFlag'

const actions = [
  { label: '点赞', count: '0', icon: LikeOutlined },
  { label: '收藏', count: '0', icon: StarOutlined },
  { label: '喜欢', count: '0', icon: HeartOutlined },
  { label: '评论', count: '待接入', icon: CommentOutlined },
]
</script>

<style scoped>
.interaction-bar {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  padding: 14px;
  border-radius: 28px;
}

.interaction-bar button {
  min-height: 72px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 22px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.46);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.interaction-bar button:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-3px);
}

.interaction-bar strong {
  color: var(--az-text-primary);
  font-size: 12px;
}

@media (max-width: 640px) {
  .interaction-bar {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
