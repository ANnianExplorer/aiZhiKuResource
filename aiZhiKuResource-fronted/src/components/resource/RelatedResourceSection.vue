<template>
  <section class="related-resource az-glass">
    <div>
      <h2>相关资源</h2>
      <p>后续将基于标签、分类和视觉相似度推荐更多资源。</p>
    </div>
    <div class="related-grid">
      <button v-for="item in items" :key="item" @click="showComingSoon(item)">
        {{ item }}
      </button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { showComingSoon } from '@/utils/featureFlag'

const items = ['同分类资源', '相似标签', '作者更多', '团队精选']
</script>

<style scoped>
.related-resource {
  padding: 22px;
  border-radius: 30px;
}

.related-resource h2 {
  margin: 0;
}

.related-resource p {
  margin: 8px 0 18px;
  color: var(--az-text-secondary);
}

.related-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(140px, 1fr));
  gap: 10px;
}

.related-grid button {
  min-height: 74px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 22px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.46);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.related-grid button:hover {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.82);
  transform: translateY(-3px);
}
</style>
