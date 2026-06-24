<template>
  <section class="comment-section az-glass">
    <div class="section-header">
      <h3>评论</h3>
      <span class="comment-count">0 条评论</span>
    </div>

    <!-- 评论输入框 -->
    <div class="comment-input-area">
      <a-avatar :size="36" :src="loginUserStore.loginUser.userAvatar" />
      <div class="input-wrapper">
        <a-textarea
          v-model:value="commentText"
          placeholder="说点什么..."
          :rows="2"
          :maxlength="2000"
          show-count
        />
        <div class="input-actions">
          <span class="input-hint">评论功能即将开放</span>
          <a-button type="primary" size="small" disabled>
            发表评论
          </a-button>
        </div>
      </div>
    </div>

    <a-divider style="margin: 16px 0" />

    <!-- 评论列表 -->
    <div class="comment-list">
      <!-- 占位：评论功能待接入 -->
      <div class="empty-state">
        <div class="empty-icon">
          <CommentOutlined />
        </div>
        <strong>还没有评论</strong>
        <span>来发表第一条评论吧</span>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { CommentOutlined } from '@ant-design/icons-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

const loginUserStore = useLoginUserStore()
const commentText = ref('')
</script>

<style scoped>
.comment-section {
  padding: 20px;
  border-radius: 24px;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 16px;
}

.section-header h3 {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: var(--az-text-primary);
}

.comment-count {
  font-size: 13px;
  color: var(--az-text-tertiary);
}

/* 评论输入框 */
.comment-input-area {
  display: flex;
  gap: 12px;
  align-items: flex-start;
}

.input-wrapper {
  flex: 1;
  min-width: 0;
}

.input-wrapper :deep(.ant-input-textarea) {
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.5);
  border: 1px solid var(--az-border-subtle);
  transition: all 0.2s ease;
}

.input-wrapper :deep(.ant-input-textarea:hover),
.input-wrapper :deep(.ant-input-textarea-focused) {
  border-color: var(--az-accent);
  background: rgba(255, 255, 255, 0.72);
}

.input-wrapper :deep(.ant-input-textarea textarea) {
  border: none;
  box-shadow: none;
  background: transparent;
}

.input-wrapper :deep(.ant-input-textarea-count) {
  font-size: 11px;
  color: var(--az-text-tertiary);
}

.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}

.input-hint {
  font-size: 12px;
  color: var(--az-text-tertiary);
}

/* 评论列表 */
.comment-list {
  min-height: 120px;
}

.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 40px 20px;
  color: var(--az-text-secondary);
}

.empty-icon {
  width: 56px;
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 12px;
  border-radius: 50%;
  font-size: 24px;
  color: var(--az-text-tertiary);
  background: rgba(255, 255, 255, 0.45);
  border: 1px solid var(--az-border-subtle);
}

.empty-state strong {
  font-size: 15px;
  color: var(--az-text-primary);
}

.empty-state span {
  margin-top: 4px;
  font-size: 13px;
  color: var(--az-text-tertiary);
}
</style>
