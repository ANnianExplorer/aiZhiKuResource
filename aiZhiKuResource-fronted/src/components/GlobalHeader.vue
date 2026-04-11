<template>
  <a-row :wrap="false">
    <a-col flex="200px">
      <RouterLink to="/">
        <div class="title-bar">
          <img class="logo" src="../assets/logo.png" alt="logo" />
          <div class="title">aiZhiKu资源</div>
        </div>
      </RouterLink>
    </a-col>
    <a-col flex="auto">
      <a-menu
        v-model:selectedKeys="current"
        mode="horizontal"
        :items="items"
        @click="doMenuClick"
      />
    </a-col>
    <a-col flex="120px">
      <div class="user-login-status">
        <a-button type="primary" href="/user/login">登录</a-button>
      </div>
    </a-col>
  </a-row>
</template>

▼vue复制代码<script lang="ts" setup>
import { h, ref } from 'vue'
import { HomeOutlined } from '@ant-design/icons-vue'
import { MenuProps } from 'ant-design-vue'
import { useRouter } from 'vue-router'

const items = ref<MenuProps['items']>([
  {
    key: '/',
    icon: () => h(HomeOutlined),
    label: '主页',
    title: '主页',
  },
  {
    key: '/about',
    label: '关于',
    title: '关于',
  },
  {
    key: 'others',
    label: h('a', { href: 'https://github.com/ANnianExplorer', target: '_blank' }, 'ANnianExplorer'),
    title: 'ANnianExplorer',
  },
]);

// 路由跳转时间（菜单）
const router = useRouter();
const doMenuClick = ({ key }) => {
  router.push({
    path: key
  })
}

// 路由跳转之后，菜单高亮问题，引入一个钩子函数，监听路由变化，并设置菜单高亮
// 钩子函数：拿到路由信息，设置菜单高亮
const current = ref<string[]>([])
router.afterEach((to, from, next) => {
  current.value = [to.path]
})

</script>

<style scoped>
.title-bar {
  display: flex;
  align-items: center;
}

.title {
  color: orangered;
  font-size: 18px;
  margin-left: 16px;
}

.logo {
  height: 48px;
}
</style>
