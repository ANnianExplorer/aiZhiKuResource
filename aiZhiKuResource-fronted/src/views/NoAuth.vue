<template>
  <div id="no-auth-container">
    <div class="no-auth-content">
      <div class="icon">
        <span class="emoji">🚫</span>
      </div>
      <h1 class="title">403</h1>
      <h2 class="subtitle">抱歉，您没有权限访问此页面</h2>
      <p class="description">
        如果您认为这是一个错误，请联系管理员或返回上一页
      </p>
      <div class="actions">
        <a-button class="action-btn" type="primary" @click="goBack">
          返回上一页
        </a-button>
        <a-button class="action-btn" @click="goHome">
          返回首页
        </a-button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()

const goBack = () => {
  router.back()
}

const goHome = () => {
  router.push('/')
}
</script>


<style scoped>
:global(html),
:global(body) {
  width: 100%;
  height: 100%;
  margin: 0;
  overflow: hidden;
}

#no-auth-container {
  position: fixed;
  inset: 0;
  display: flex;
  justify-content: center;
  align-items: center;
  padding: 16px;
  box-sizing: border-box;
  overflow: hidden;
  background: #f5f7fa;
}

.no-auth-content {
  text-align: center;
  background: white;
  padding: clamp(24px, 5vw, 60px) clamp(20px, 4vw, 40px);
  border-radius: 16px;
  box-shadow: 0 10px 40px rgba(0, 0, 0, 0.1);
  max-width: 500px;
  width: min(100%, 500px);
  box-sizing: border-box;
}

.icon {
  margin-bottom: 20px;
}

.emoji {
  font-size: clamp(56px, 12vw, 80px);
}

.title {
  font-size: clamp(48px, 10vw, 72px);
  font-weight: bold;
  color: #ff4d4f;
  margin: 0 0 10px 0;
  line-height: 1;
}

.subtitle {
  font-size: clamp(18px, 4vw, 24px);
  color: #333;
  margin: 0 0 16px 0;
  font-weight: 500;
}

.description {
  font-size: clamp(14px, 3vw, 16px);
  color: #666;
  margin: 0 0 32px 0;
  line-height: 1.6;
}

.actions {
  display: flex;
  gap: 16px;
  justify-content: center;
  flex-wrap: wrap;
}

.action-btn {
  min-width: 120px;
}

@media (max-width: 480px) {
  .no-auth-content {
    padding: 24px 20px;
  }

  .actions {
    flex-direction: column;
    align-items: stretch;
  }

  .action-btn {
    width: 100%;
  }
}
</style>
