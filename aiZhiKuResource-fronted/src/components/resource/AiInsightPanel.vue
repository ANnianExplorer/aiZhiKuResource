<template>
  <section class="ai-insight az-glass">
    <span class="az-pill">AI Insight</span>
    <h2>AI 资源解析</h2>
    <p>未来可自动生成资源摘要、关键词、审核建议和相似资源线索。</p>
    <div class="insight-list">
      <span>内容摘要：待生成</span>
      <span>审核风险：待分析</span>
      <span>推荐标签：待生成</span>
    </div>
    <a-button shape="round" @click="showComingSoon('AI 资源解析')">启动 AI 解析</a-button>
  </section>
</template>

<script setup lang="ts">
import { showComingSoon } from '@/utils/featureFlag'
</script>

<style scoped>
.ai-insight {
  padding: 22px;
  border-radius: 30px;
}

.ai-insight h2 {
  margin: 18px 0 10px;
}

.ai-insight p {
  color: var(--az-text-secondary);
  line-height: 1.7;
}

.insight-list {
  display: grid;
  gap: 10px;
  margin: 18px 0;
}

.insight-list span {
  padding: 12px 14px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 18px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.44);
}
</style>
