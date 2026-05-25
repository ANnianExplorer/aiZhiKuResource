<template>
  <div id="adminLoginPage">
    <section class="login-card az-glass">
      <div class="login-intro">
        <span class="az-pill">Admin Console</span>
        <h1>登录 aiZhiKu 管理员平台</h1>
        <p>这里是资源审核、用户管理、空间治理和运营监控的独立后台入口。</p>
      </div>

      <a-form class="login-form" :model="formState" autocomplete="off" @finish="handleSubmit">
        <a-form-item name="userAccount" :rules="[{ required: true, message: '请输入管理员账号' }]">
          <a-input v-model:value="formState.userAccount" size="large" placeholder="管理员账号" />
        </a-form-item>
        <a-form-item
          name="userPassword"
          :rules="[
            { required: true, message: '请输入密码' },
            { min: 6, message: '密码不能小于 6 位' },
          ]"
        >
          <a-input-password v-model:value="formState.userPassword" size="large" placeholder="管理员密码" />
        </a-form-item>
        <a-button type="primary" html-type="submit" size="large" block :loading="loading">
          登录管理后台
        </a-button>
        <div class="login-links">
          <a @click="router.push('/')">返回用户端</a>
          <a @click="router.push('/user/login')">普通用户登录</a>
        </div>
      </a-form>
    </section>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { message } from 'ant-design-vue'
import { userLogin } from '@/api/userController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import ACCESS_ENUM from '@/access/accessEnum'

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()
const loading = ref(false)

const formState = reactive<API.UserLoginRequest>({
  userAccount: '',
  userPassword: '',
})

const handleSubmit = async (values: API.UserLoginRequest) => {
  loading.value = true
  try {
    const res = await userLogin(values)
    if (res.data.code === 0 && res.data.data) {
      await loginUserStore.fetchLoginUser()
      if (loginUserStore.loginUser.userRole !== ACCESS_ENUM.ADMIN) {
        message.error('当前账号没有管理员权限')
        return
      }
      message.success('管理员登录成功')
      const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/admin/dashboard'
      await router.push(redirect.startsWith('/admin') ? redirect : '/admin/dashboard')
    } else {
      message.error('登录失败，' + res.data.message)
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
#adminLoginPage {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  background:
    radial-gradient(circle at 18% 16%, rgba(127, 155, 138, 0.24), transparent 30%),
    radial-gradient(circle at 88% 18%, rgba(181, 166, 203, 0.22), transparent 28%),
    linear-gradient(135deg, var(--az-page-bg), var(--az-page-bg-soft));
}

.login-card {
  width: min(960px, 100%);
  display: grid;
  grid-template-columns: minmax(0, 1fr) 380px;
  gap: 32px;
  padding: 42px;
  border-radius: 38px;
  box-shadow: var(--az-shadow-strong);
}

.login-intro h1 {
  margin: 20px 0 14px;
  color: var(--az-text-primary);
  font-size: clamp(36px, 5vw, 62px);
  line-height: 1.04;
  letter-spacing: -0.06em;
}

.login-intro p {
  max-width: 520px;
  color: var(--az-text-secondary);
  font-size: 16px;
  line-height: 1.8;
}

.login-form {
  align-self: center;
  padding: 24px;
  border: 1px solid var(--az-border-subtle);
  border-radius: 28px;
  background: rgba(255, 255, 255, 0.46);
}

.login-links {
  display: flex;
  justify-content: space-between;
  margin-top: 16px;
  color: var(--az-text-secondary);
}

@media (max-width: 860px) {
  .login-card {
    grid-template-columns: 1fr;
  }
}
</style>
