<template>
  <a-row :wrap="false">
    <a-col flex="200px">
      <RouterLink to="/">
        <div class="title-bar">
          <img class="logo" src="../../assets/logo.png" alt="logo" />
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
        <div v-if="loginUserStore.loginUser.id">
          <a-dropdown>
            <ASpace>
              <a-avatar :src="loginUserStore.loginUser.userAvatar" />
              {{ loginUserStore.loginUser.userName ?? '未登录' }}
            </ASpace>
            <template #overlay>
              <a-menu>
                <a-menu-item @click="showUpdateModal">
                  <EditOutlined />
                  修改信息
                </a-menu-item>
                <a-menu-item>
                  <router-link to="/my_space">
                    <UserOutlined />
                      我的空间
                  </router-link>
                </a-menu-item>
                <a-menu-item @click="doLogout">
                  <LogoutOutlined />
                  退出登录
                </a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
        </div>
        <div v-else>
          <a-button type="primary" href="/user/login">登录</a-button>
        </div>
      </div>
    </a-col>
  </a-row>

  <!-- 修改用户信息弹窗 -->
  <a-modal
    v-model:open="isUpdateModalVisible"
    title="修改个人信息"
    @ok="handleUpdateUserInfo"
    @cancel="handleUpdateModalCancel"
    ok-text="确认"
    cancel-text="取消"
  >
    <div v-if="loginUserStore.loginUser.createTime" style="margin-bottom: 16px; text-align: center; color: gray;">
      <span style="font-size: 16px;">
        加入于 {{ new Date(loginUserStore.loginUser.createTime).toLocaleDateString() }}，
        您已陪伴我们走过 <span style="color: orangered; font-weight: bold; font-size: 18px;">{{ joinDays }}</span> 天 🎉
      </span>
      <br/>
      <small v-if="loginUserStore.loginUser.updateTime">上次更新时间：{{ new Date(loginUserStore.loginUser.updateTime).toLocaleString() }}</small>
    </div>

    <a-form :model="updateUserForm" :label-col="{ span: 4 }" :wrapper-col="{ span: 20 }">
      <a-form-item label="用户名">
        <a-input v-model:value="updateUserForm.userName" placeholder="请输入用户名" />
      </a-form-item>
      <a-form-item label="头像">
        <a-avatar :src="updateUserForm.userAvatar" :size="64" style="margin-bottom: 8px; display: block;" />
        <!-- TODO: 暂时不更新头像，等文件上传功能完成后在此增加文件上传组件 -->
        <a-input v-model:value="updateUserForm.userAvatar" disabled placeholder="暂时不支持更新头像" />
      </a-form-item>
      <a-form-item label="简介">
        <a-textarea v-model:value="updateUserForm.userProfile" placeholder="请输入简介" />
      </a-form-item>

      <a-divider style="margin: 12px 0;">修改密码（不修改请留空）</a-divider>

      <a-form-item label="旧密码" :required="isPasswordEditing">
        <a-input-password v-model:value="updateUserForm.oldPassword" placeholder="请输入旧密码" />
      </a-form-item>
      <a-form-item label="新密码" :required="isPasswordEditing">
        <a-input-password v-model:value="updateUserForm.newPassword" placeholder="如果修改密码，请输入新密码" />
      </a-form-item>
      <a-form-item label="确认密码" :required="isPasswordEditing">
        <a-input-password v-model:value="updateUserForm.checkPassword" placeholder="如果修改密码，请输入确认密码" />
      </a-form-item>
    </a-form>
  </a-modal>
</template>

<script lang="ts" setup>
import { computed, h, ref } from 'vue'
import { HomeOutlined, LogoutOutlined, EditOutlined, UserOutlined } from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import type { MenuProps } from 'ant-design-vue'
import { useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { userLogout, updateByUser } from '@/api/userController'

const originItems = [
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
    key: '/add_picture',
    label: '创建图片',
    title: '创建图片',
  },
  {
    key: '/admin/userManage',
    label: '用户管理',
    title: '用户管理',
  },
  {
    key: '/admin/pictureManage',
    label: '图片管理',
    title: '图片管理',
  },
  {
    key: '/admin/spaceManage',
    label: '空间管理',
    title: '空间管理',
  },
  {
    key: 'others',
    label: h(
      'a',
      { href: 'https://github.com/ANnianExplorer', target: '_blank' },
      'ANnianExplorer',
    ),
    title: 'ANnianExplorer',
  },
]

const loginUserStore = useLoginUserStore()
// 用户注销
const doLogout = async () => {
  const res = await userLogout()
  console.log(res)
  if (res.data.code === 0) {
    loginUserStore.setLoginUser({
      userName: '未登录',
    })
    message.success('退出登录成功')
    await router.push('/user/login')
  } else {
    message.error('退出登录失败，' + res.data.message)
  }
}

// 修改用户信息弹窗相关逻辑
const isUpdateModalVisible = ref(false)
const updateUserForm = ref<any>({})

const showUpdateModal = () => {
  // 回显当前登录用户信息
  updateUserForm.value = { ...loginUserStore.loginUser }
  isUpdateModalVisible.value = true
}

const handleUpdateModalCancel = () => {
  isUpdateModalVisible.value = false
}

const joinDays = computed(() => {
  const createTime = loginUserStore.loginUser.createTime;
  if (!createTime) return 0;
  const start = new Date(createTime).getTime();
  const now = new Date().getTime();
  return Math.floor((now - start) / (1000 * 60 * 60 * 24));
});

const isPasswordEditing = computed(() => {
  return !!(updateUserForm.value.oldPassword || updateUserForm.value.newPassword || updateUserForm.value.checkPassword);
});

const handleUpdateUserInfo = async () => {
  const { id, userName, userAvatar, userProfile, oldPassword, newPassword, checkPassword } = updateUserForm.value;

  if (isPasswordEditing.value) {
    if (!oldPassword || !newPassword || !checkPassword) {
      message.error('修改密码时，旧密码、新密码和确认密码均不能为空');
      return;
    }
    if (newPassword !== checkPassword) {
      message.error('两次输入的新密码不一致');
      return;
    }
  }

  const updateBody: any = {
    updateRequest: {
      id,
      userName,
      userAvatar,
      userProfile,
    },
  };

  if (isPasswordEditing.value) {
    updateBody.editRequest = {
      id,
      oldPassword,
      newPassword,
      checkPassword,
    };
  }

  const res = await updateByUser(updateBody)
  if (res.data.code === 0) {
    message.success('修改成功')
    isUpdateModalVisible.value = false

    // 如果修改了密码，则退出登录并重定向到登录页
    if (isPasswordEditing.value) {
      await userLogout();
      loginUserStore.setLoginUser({
        userName: '未登录',
      });
      message.info('密码已修改，请重新登录');
      await router.push('/user/login');
    } else {
      // 刷新全局状态中的当前登录用户信息
      loginUserStore.fetchLoginUser()
    }
  } else {
    message.error('修改失败，' + res.data.message)
  }
}

// 路由跳转时间（菜单）
const router = useRouter()
const doMenuClick = ({ key }: { key: string }) => {
  router.push({
    path: key,
  })
}

// 钩子函数：拿到路由信息，设置菜单高亮
const current = ref<string[]>([])
router.afterEach((to) => {
  current.value = [to.path]
})

// 根据权限过滤菜单项
const filterMenus = (menus = [] as MenuProps['items']) => {
  return menus?.filter((menu) => {
    // 管理员才能看到 /admin 开头的菜单
    if (menu?.key?.toString().startsWith('/admin')) {
      const loginUser = loginUserStore.loginUser
      if (!loginUser || loginUser.userRole !== 'admin') {
        return false
      }
    }
    return true
  })
}

// 展示在菜单的路由数组
const items = computed(() => filterMenus(originItems))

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
