<template>
  <section class="comment-panel az-glass">
    <div class="panel-heading">
      <div>
        <h2>评论区</h2>
        <p>评论模型和接口将在后续阶段接入。</p>
      </div>
      <ComingSoonTag label="发表评论" />
    </div>
    <div class="empty-comment">
      <strong>还没有评论</strong>
      <span>未来这里会展示资源讨论、审核建议和团队协作反馈。</span>
    </div>
  </section>
</template>

<script setup lang="ts">
import ComingSoonTag from '@/components/common/ComingSoonTag.vue'
</script>

<style scoped>
.comment-panel {
  padding: 22px;
  border-radius: 30px;
}

.panel-heading {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  align-items: flex-start;
}

.panel-heading h2 {
  margin: 0;
  color: var(--az-text-primary);
}

.panel-heading p {
  margin: 8px 0 0;
  color: var(--az-text-secondary);
}

.empty-comment {
  min-height: 160px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  margin-top: 18px;
  padding: 24px;
  border: 1px dashed var(--az-border-subtle);
  border-radius: 24px;
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.34);
}

.empty-comment strong {
  color: var(--az-text-primary);
  font-size: 18px;
}
</style>
