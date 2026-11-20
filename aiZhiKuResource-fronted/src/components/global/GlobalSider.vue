<template>
  <nav id="globalSider" aria-label="资源空间菜单">
    <div class="sider-heading">
      <strong>资源空间</strong>
    </div>

    <div class="menu-section">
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

    <div class="team-section" v-if="teamSpaceList.length">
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

  </nav>
</template>
<script lang="ts" setup>
import { ref, watch } from 'vue'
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
const emit = defineEmits<{ navigate: [] }>()

// 路由跳转事件
const doMenuClick = (key: string) => {
  emit('navigate')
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
watch(
  () => loginUserStore.loginUser.id,
  async (userId, _, onCleanup) => {
    teamSpaceList.value = []
    if (!userId) return
    let active = true
    onCleanup(() => { active = false })
    try {
      const { data } = await listMyTeamSpace()
      if (!active) return
      if (data.code !== 0) throw new Error(data.message)
      teamSpaceList.value = data.data ?? []
    } catch {
      if (active) message.error('加载我的团队空间失败')
    }
  },
  { immediate: true },
)
</script>

<style scoped>
#globalSider {
  width: 100%;
  padding: 20px 14px;
}

.sider-heading {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 4px 4px 14px;
  border-bottom: 1px solid var(--az-border-subtle);
  margin-bottom: 14px;
}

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

</style>
