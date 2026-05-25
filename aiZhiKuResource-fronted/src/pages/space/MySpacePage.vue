<template>
  <div id="mySpace" class="az-page">
    <section class="redirect-card az-glass">
      <div class="loading-orb"></div>
      <span class="az-pill">我的空间</span>
      <h1>正在为你打开个人资源空间</h1>
      <p>请稍候，系统正在检查你的个人空间。如果还没有创建，会自动引导你创建。</p>
    </section>
  </div>
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { getSpaceVoList } from '@/api/spaceController'
import { message } from 'ant-design-vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { SPACE_TYPE_ENUM } from '@/constants/space'

const router = useRouter()
const loginUserStore = useLoginUserStore()

// 检查用户是否有个人空间
const checkUserSpace = async () => {
  const loginUser = loginUserStore.loginUser
  if (!loginUser?.id) {
    router.replace('/user/login')
    return
  }
  // 获取用户空间信息
  const res = await getSpaceVoList({
    userId: loginUser.id,
    current: 1,
    pageSize: 1,
    spaceType: SPACE_TYPE_ENUM.PRIVATE,
  })
  if (res.data.code === 0) {
    if (res.data.data?.records?.length > 0) {
      const space = res.data.data.records[0]
      router.replace(`/space/${space.id}`)
    } else {
      router.replace('/add_space')
      message.warn('请先创建空间')
    }
  } else {
    message.error('加载我的空间失败，' + res.data.message)
  }
}

// 在页面加载时检查用户空间
onMounted(() => {
  checkUserSpace()
})
</script>

<style scoped>
#mySpace {
  min-height: 60vh;
  display: flex;
  align-items: center;
  justify-content: center;
}

.redirect-card {
  width: min(680px, 100%);
  padding: 42px;
  border-radius: 36px;
  text-align: center;
}

.loading-orb {
  width: 72px;
  height: 72px;
  margin: 0 auto 22px;
  border-radius: 28px;
  background:
    radial-gradient(circle at 35% 25%, rgba(255, 255, 255, 0.92), transparent 36%),
    rgba(127, 155, 138, 0.18);
  box-shadow: 0 18px 42px rgba(95, 127, 109, 0.18);
  animation: floatPulse 1.8s ease-in-out infinite;
}

.redirect-card h1 {
  margin: 18px 0 12px;
  color: var(--az-text-primary);
  font-size: 34px;
  letter-spacing: -0.04em;
}

.redirect-card p {
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

@keyframes floatPulse {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-8px);
  }
}
</style>
