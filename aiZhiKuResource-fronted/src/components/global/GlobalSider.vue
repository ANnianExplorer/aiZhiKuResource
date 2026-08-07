<template>
  <div id="globalSider" class="az-glass" :class="{ guest: !loginUserStore.loginUser.id }">
    <div class="sider-heading">
      <span class="eyebrow">Workspace</span>
      <strong>{{ loginUserStore.loginUser.id ? '资源空间' : '访客探索' }}</strong>
    </div>

    <div class="guest-panel" v-if="!loginUserStore.loginUser.id">
      <div class="guest-orb">
        <PictureOutlined />
      </div>
      <h3>先逛逛公共资源</h3>
      <p>登录后可创建个人空间、团队空间，并保存你的收藏和上传记录。</p>
      <div class="guest-actions">
        <button class="primary" @click="doMenuClick('/user/login')">立即登录</button>
        <button @click="doMenuClick('/')">继续浏览</button>
      </div>
    </div>

    <div class="menu-section" v-else>
      <button
        v-for="item in fixedMenuItems"
        :key="item.key"
        class="sider-item"
        :class="{ active: isActive(item.key) }"
        @click="doMenuClick(item.key)"
      >
        <component :is="item.icon" />
        <span>{{ item.label }}</span>
      </button>
    </div>

    <div class="team-section" v-if="loginUserStore.loginUser.id && teamSpaceList.length">
      <div class="section-label">我的团队</div>
      <button
        v-for="spaceUser in teamSpaceList"
        :key="spaceUser.id"
        class="sider-item team-item"
        :class="{ active: isActive(`/space/${spaceUser.spaceId}`) }"
        @click="doMenuClick(`/space/${spaceUser.spaceId}`)"
      >
        <span class="team-dot"></span>
        <span>{{ spaceUser.space?.spaceName || '团队空间' }}</span>
      </button>
    </div>

    <div class="sider-tip" v-if="loginUserStore.loginUser.id">
      <span>团队共享、资源审核、AI 协作入口将在后续阶段接入。</span>
    </div>
  </div>
</template>
<script lang="ts" setup>
import { ref, watchEffect } from 'vue'
import {
  AuditOutlined,
  CommentOutlined,
  HeartOutlined,
  PictureOutlined,
  StarOutlined,
  TeamOutlined,
  UserOutlined,
  WarningOutlined,
} from '@ant-design/icons-vue'
import { useRoute, useRouter } from 'vue-router'
import { useLoginUserStore } from '@/stores/useLoginUserStore'
import { message } from 'ant-design-vue'
import { SPACE_TYPE_ENUM } from '@/constants/space'
import { listMyTeamSpace } from '@/api/spaceUserController'
// 固定的菜单列表
const fixedMenuItems = [
  {
    key: '/',
    label: '公共资源',
    icon: PictureOutlined,
  },
  {
    key: '/my_space',
    label: '我的空间',
    icon: UserOutlined,
  },
  {
    key: '/my/likes',
    label: '我的点赞',
    icon: HeartOutlined,
  },
  {
    key: '/my/favorites',
    label: '我的收藏',
    icon: StarOutlined,
  },
  {
    key: '/my/comments',
    label: '我的评论',
    icon: CommentOutlined,
  },
  {
    key: '/my/workflow',
    label: '我的审批申请',
    icon: AuditOutlined,
  },
  {
    key: '/my/violations',
    label: '我的违规内容',
    icon: WarningOutlined,
  },
  {
    key: '/add_space?type=' + SPACE_TYPE_ENUM.TEAM,
    label: '创建团队',
    icon: TeamOutlined,
  },
]
const loginUserStore = useLoginUserStore()
const router = useRouter()
const route = useRoute()

// 路由跳转事件
const doMenuClick = (key: string) => {
  router.push(key)
}

// 团队空间列表，判断是否更新菜单
const teamSpaceList = ref<API.SpaceUserVO[]>([])

const isActive = (key: string) => {
  if (key.includes('?')) {
    return route.fullPath === key
  }
  if (key === '/') {
    return route.path === '/'
  }
  return route.path.startsWith(key)
}

// 加载团队空间列表
const fetchTeamSpaceList = async () => {
  const res = await listMyTeamSpace()
  if (res.data.code === 0 && res.data.data) {
    teamSpaceList.value = res.data.data
  } else {
    message.error('加载我的团队空间失败，' + res.data.message)
  }
}

/**
 * 监听变量，改变时触发数据的重新加载
 */
watchEffect(() => {
  // 登录才加载
  if (loginUserStore.loginUser.id) {
    fetchTeamSpaceList()
  }
})
</script>

<style scoped>
#globalSider {
  width: 100%;
  min-height: 360px;
  padding: 18px;
  border-radius: var(--az-radius-xl);
  position: sticky;
  top: 102px;
  transition:
    transform 320ms var(--az-ease-soft),
    box-shadow 320ms ease,
    border-color 320ms ease;
}

#globalSider:hover {
  transform: translateY(-4px);
  border-color: rgba(255, 255, 255, 0.92);
  box-shadow:
    0 28px 68px rgba(40, 60, 50, 0.18),
    inset 0 1px 0 rgba(255, 255, 255, 0.72);
}

#globalSider.guest {
  min-height: 320px;
}

.sider-heading {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 4px 4px 14px;
  border-bottom: 1px solid var(--az-border-subtle);
  margin-bottom: 14px;
}

.eyebrow,
.section-label {
  color: var(--az-text-tertiary);
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.sider-heading strong {
  color: var(--az-text-primary);
  font-size: 18px;
}

.guest-panel {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  padding-top: 4px;
}

.guest-orb {
  width: 58px;
  height: 58px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  margin: 10px 0 18px;
  border-radius: 24px;
  color: var(--az-accent-strong);
  font-size: 24px;
  background:
    radial-gradient(circle at 35% 25%, rgba(255, 255, 255, 0.92), transparent 36%),
    rgba(127, 155, 138, 0.18);
  box-shadow: 0 16px 32px rgba(95, 127, 109, 0.14);
}

.guest-panel h3 {
  margin: 0;
  color: var(--az-text-primary);
  font-size: 18px;
}

.guest-panel p {
  margin: 10px 0 18px;
  color: var(--az-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

.guest-actions {
  width: 100%;
  display: grid;
  gap: 10px;
}

.guest-actions button {
  min-height: 40px;
  border: 1px solid var(--az-border-subtle);
  border-radius: var(--az-radius-pill);
  color: var(--az-text-secondary);
  background: rgba(255, 255, 255, 0.5);
  cursor: pointer;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.guest-actions button.primary {
  color: #fff;
  background: var(--az-accent-strong);
  box-shadow: 0 12px 24px rgba(95, 127, 109, 0.2);
}

.guest-actions button:hover {
  transform: translateY(-2px);
}

.menu-section,
.team-section {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.team-section {
  margin-top: 18px;
}

.section-label {
  padding: 0 8px;
}

.sider-item {
  width: 100%;
  min-height: 42px;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--az-radius-md);
  color: var(--az-text-secondary);
  background: transparent;
  cursor: pointer;
  text-align: left;
  transition: all var(--az-duration-base) var(--az-ease-soft);
}

.sider-item:hover,
.sider-item.active {
  color: var(--az-text-primary);
  background: rgba(255, 255, 255, 0.62);
  transform: translateX(3px);
  box-shadow: 0 12px 24px rgba(40, 60, 50, 0.08);
}

.team-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: var(--az-accent-blue);
  box-shadow: 0 0 0 4px rgba(138, 168, 200, 0.16);
}

.sider-tip {
  margin-top: 20px;
  padding: 14px;
  border-radius: var(--az-radius-lg);
  color: var(--az-text-tertiary);
  font-size: 12px;
  line-height: 1.7;
  background: rgba(255, 255, 255, 0.42);
}
</style>
