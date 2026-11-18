
<template>
  <div id="adminLayout">
    <aside class="admin-sider az-glass">
      <RouterLink to="/admin/dashboard" class="admin-brand">
        <span class="brand-mark">A Z</span>
        <span>
          <strong>aiZhiKu Admin</strong>
          <small>Console</small>
        </span>
      </RouterLink>

      <nav class="admin-menu">
        <div v-for="group in menuGroups" :key="group.key" class="menu-group">
          <div class="group-label">{{ group.label }}</div>
          <button
            v-for="item in group.children"
            :key="item.path"
            class="menu-item"
            :class="{ active: isActive(item.path), disabled: item.disabled }"
            @click="handleMenuClick(item)"
          >
            <component :is="item.icon" />
            <span>{{ item.label }}</span>
          </button>
        </div>
      </nav>

      <div class="admin-sider-bottom">
        <button
          v-for="item in bottomItems"
          :key="item.path"
          class="menu-item"
          :class="{ active: isActive(item.path), disabled: item.disabled }"
          @click="handleMenuClick(item)"
        >
          <component :is="item.icon" />
          <span>{{ item.label }}</span>
        </button>
      </div>
    </aside>

    <section class="admin-main">
      <header class="admin-topbar az-glass">
        <div>
          <span class="topbar-eyebrow">Admin Platform</span>
          <h1>{{ currentTitle }}</h1>
        </div>
        <div class="topbar-actions">
          <a-button shape="round" @click="router.push('/')">返回用户端</a-button>
          <a-dropdown trigger="click">
            <button class="admin-user-chip">
              <a-avatar :src="loginUserStore.loginUser.userAvatar" />
              <span>{{ loginUserStore.loginUser.userName || '管理员' }}</span>
            </button>
            <template #overlay>
              <a-menu>
                <a-menu-item @click="router.push('/admin/dashboard')">后台首页</a-menu-item>
                <a-menu-item @click="doLogout">退出登录</a-menu-item>
              </a-menu>
            </template>
          </a-dropdown>
        </div>
      </header>

      <main ref="adminContentRef" class="admin-content az-scrollbar-hidden">
        <router-view />
      </main>
    </section>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  AppstoreOutlined,
  AuditOutlined,
  BarChartOutlined,
  BookOutlined,
  PlayCircleOutlined,
  CommentOutlined,
  DashboardOutlined,
  MessageOutlined,
  FileImageOutlined,
  FileTextOutlined,
  RobotOutlined,
  SafetyCertificateOutlined,
  SettingOutlined,
  TagsOutlined,
  TeamOutlined,
  UserOutlined,
  WarningOutlined,
  RollbackOutlined,
} from '@ant-design/icons-vue'
import { message } from 'ant-design-vue'
import { userLogout } from '@/api/userController'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { showComingSoon } from '@/utils/featureFlag'

const router = useRouter()
const route = useRoute()
const loginUserStore = useLoginUserStore()
const adminContentRef = ref<HTMLElement | null>(null)

const menuGroups = [
  {
    key: 'overview',
    label: '总览',
    children: [
      { path: '/admin/dashboard', label: '控制台', icon: DashboardOutlined },
    ],
  },
  {
    key: 'resource',
    label: '资源管理',
    children: [
      { path: '/admin/categoryManage', label: '分类管理', icon: BookOutlined },
      { path: '/admin/tagManage', label: '标签管理', icon: TagsOutlined },
      { path: '/admin/pictureManage', label: '图片管理', icon: FileImageOutlined },
      { path: '/admin/documentManage', label: '文档管理', icon: FileTextOutlined },
      { path: '/admin/videoManage', label: '视频管理', icon: PlayCircleOutlined },
    ],
  },
  {
    key: 'space',
    label: '资源空间',
    children: [
      { path: '/admin/spaceManage', label: '空间管理', icon: AppstoreOutlined },
      { path: '/admin/spaceAnalyze', label: '空间分析', icon: BarChartOutlined },
      { path: '/admin/spaceMemberManage', label: '成员管理', icon: TeamOutlined },
    ],
  },
  {
    key: 'user',
    label: '系统用户',
    children: [
      { path: '/admin/userManage', label: '用户管理', icon: UserOutlined },
    ],
  },
  {
    key: 'interaction',
    label: '互动管理',
    children: [
      { path: '/admin/interactionManage', label: '互动数据', icon: CommentOutlined },
      { path: '/admin/commentManage', label: '评论管理', icon: MessageOutlined },
      { path: '/admin/sensitiveWordManage', label: '敏感词管理', icon: SafetyCertificateOutlined },
    ],
  },
  {
    key: 'workflow',
    label: '审核工作流',
    children: [
      { path: '/admin/workflowManage', label: '工作流审批', icon: AuditOutlined },
      { path: '/admin/workflowDefinitionManage', label: '工作流定义', icon: SettingOutlined },
    ],
  },
  {
    key: 'aiAudit',
    label: 'AI 审核',
    children: [
      { path: '/admin/aiAuditRecord', label: '审批-审核记录', icon: RobotOutlined },
      { path: '/admin/aiAudit/stats', label: '审批-审核统计', icon: BarChartOutlined },
      { path: '/admin/contentViolation', label: '上传违规日志', icon: WarningOutlined },
      { path: '/admin/contentViolationAppeal', label: '上传复核申请', icon: RollbackOutlined },
    ],
  },
]

const bottomItems = [
  { path: '/admin/systemMonitor', label: '系统监控', icon: SettingOutlined },
]

const currentTitle = computed(() => (route.meta?.title as string) || '后台管理')

const isActive = (path: string) => {
  if (path === '/admin/dashboard') {
    return route.path === path || route.path === '/admin'
  }
  return route.path.startsWith(path)
}

const handleMenuClick = (item: { path: string; label: string; disabled?: boolean }) => {
  if (item.disabled) {
    showComingSoon(item.label)
    return
  }
  router.push(item.path)
}

const doLogout = async () => {
  const res = await userLogout()
  // 无论后端返回成功还是失败，都清除前端登录态
  localStorage.removeItem('accessToken')
  document.cookie = 'refreshToken=; expires=Thu, 01 Jan 1970 00:00:00 UTC; path=/;'
  loginUserStore.setLoginUser({ userName: '未登录' })
  if (res.data.code === 0) {
    message.success('已退出管理员平台')
  } else {
    message.error('退出失败，' + res.data.message)
  }
  await router.push('/admin/login')
}

watch(
  () => route.fullPath,
  async () => {
    await nextTick()
    adminContentRef.value?.scrollTo({ top: 0, behavior: 'smooth' })
  },
)
</script>

<style scoped>
#adminLayout {
  min-height: 100vh;
  display: grid;
  grid-template-columns: 210px minmax(0, 1fr);
  gap: 18px;
  padding: 18px;
  color: var(--az-text-primary);
  background:
    radial-gradient(circle at 12% 10%, rgba(127, 155, 138, 0.2), transparent 28%),
    radial-gradient(circle at 92% 10%, rgba(138, 168, 200, 0.2), transparent 28%),
    linear-gradient(135deg, var(--az-page-bg), var(--az-page-bg-soft));
}

.admin-sider {
  height: calc(100vh - 36px);
  position: sticky;
  top: 18px;
  display: flex;
  flex-direction: column;
  border-radius: 34px;
  padding: 18px;
}

.admin-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 8px 18px;
  border-bottom: 1px solid var(--az-border-subtle);
}

.brand-mark {
  width: 46px;
  height: 46px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border-radius: 18px;
  color: #fff;
  font-weight: 900;
  background: var(--az-accent-strong);
  box-shadow: 0 16px 30px rgba(95, 127, 109, 0.24);
}

.admin-brand strong,
.admin-brand small {
  display: block;
}

.admin-brand small,
.group-label,
.topbar-eyebrow {
  color: var(--az-text-tertiary);
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.admin-menu {
  flex: 1;
  overflow-y: auto;
  padding-top: 16px;
  scrollbar-width: none;
  -ms-overflow-style: none;
}

.admin-menu::-webkit-scrollbar {
  display: none;
}

.admin-sider-bottom {
  padding-top: 12px;
  border-top: 1px solid var(--az-border-subtle);
}

.menu-group {
  margin-bottom: 12px;
  padding-top: 14px;
  border-top: 1px solid var(--az-border-subtle);
}

.menu-group:first-child {
  border-top: none;
  padding-top: 0;
}

.group-label {
  padding: 0 10px 10px;
  text-transform: uppercase;
}

.menu-item {
  width: 100%;
  min-height: 42px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 12px;
  border: 0;
  border-radius: 16px;
  color: var(--az-text-secondary);
  background: transparent;
  cursor: pointer;
  text-align: left;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.menu-item:hover,
.menu-item.active {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.64);
  box-shadow: 0 12px 28px rgba(40, 60, 50, 0.1);
  transform: translateX(3px);
}

.menu-item.disabled {
  opacity: 0.48;
}

.admin-main {
  min-width: 0;
  height: calc(100vh - 36px);
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.admin-topbar {
  min-height: 82px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 16px 20px;
  border-radius: 30px;
}

.admin-topbar h1 {
  margin: 4px 0 0;
  font-size: 24px;
  letter-spacing: -0.03em;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.admin-user-chip {
  height: 42px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px 0 6px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.55);
  cursor: pointer;
}

.admin-content {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding-bottom: 36px;
}

@media (max-width: 980px) {
  #adminLayout {
    grid-template-columns: 1fr;
  }

  .admin-sider {
    position: relative;
    height: auto;
  }

  .admin-main {
    height: auto;
  }
}
</style>
