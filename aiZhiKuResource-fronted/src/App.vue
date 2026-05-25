<template>
  <a-config-provider :locale="appLocale">
    <div id="app">
      <router-view v-if="isStandaloneRoute" />
      <AdminLayout v-else-if="isAdminRoute" />
      <BasicLayout v-else />
    </div>
  </a-config-provider>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import BasicLayout from '@/layouts/BasicLayout.vue'
import AdminLayout from '@/layouts/AdminLayout.vue'

import zhCN from 'ant-design-vue/es/locale/zh_CN'; // 引入 ant-design-vue 的中文语言包
import dayjs from 'dayjs';
import 'dayjs/locale/zh-cn'; // 引入 dayjs 的中文语言包


// 设置 dayjs 默认语言为中文
dayjs.locale('zh-cn');
// 使用 Composition API 和 setup 函数定义响应式数据
const appLocale = zhCN; // 设置当前应用的语言环境
const route = useRoute()
const isAdminRoute = computed(() => route.path.startsWith('/admin') && route.path !== '/admin/login')
const isStandaloneRoute = computed(() => route.meta?.layout === 'standalone')

// todo 已经改为在 access/index.ts 中处理，全局校验
// import { useLoginUserStore } from '@/stores/useLoginUserStore'
//
// // 编写远程获取数据代码，获取用户信息，适合作为全局状态的数据：已登录用户信息（每个页面几乎都要用）
// const loginUserStore = useLoginUserStore()
// loginUserStore.fetchLoginUser()

</script>

<style scoped>
header {
  line-height: 1.5;
  max-height: 100vh;
}

.logo {
  display: block;
  margin: 0 auto 2rem;
}

nav {
  width: 100%;
  font-size: 12px;
  text-align: center;
  margin-top: 2rem;
}

nav a.router-link-exact-active {
  color: var(--color-text);
}

nav a.router-link-exact-active:hover {
  background-color: transparent;
}

nav a {
  display: inline-block;
  padding: 0 1rem;
  border-left: 1px solid var(--color-border);
}

nav a:first-of-type {
  border: 0;
}

@media (min-width: 1024px) {
  header {
    display: flex;
    place-items: center;
    padding-right: calc(var(--section-gap) / 2);
  }

  .logo {
    margin: 0 2rem 0 0;
  }

  header .wrapper {
    display: flex;
    place-items: flex-start;
    flex-wrap: wrap;
  }

  nav {
    text-align: left;
    margin-left: -1rem;
    font-size: 1rem;

    padding: 1rem 0;
    margin-top: 1rem;
  }
}
</style>
