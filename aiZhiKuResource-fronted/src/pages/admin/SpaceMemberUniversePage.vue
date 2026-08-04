<template>
  <div id="spaceMemberUniversePage">
    <a-flex justify="space-between" align="center" style="margin-bottom: 12px">
      <h2 style="margin: 0">空间成员管理</h2>
      <a-space :size="18" wrap>
        <span class="legend-item"><i class="legend-shape shape-private" />私有空间</span>
        <span class="legend-item"><i class="legend-shape shape-team" />团队空间</span>
        <span class="legend-item"><i class="legend-color c-0" />普通版</span>
        <span class="legend-item"><i class="legend-color c-1" />专业版</span>
        <span class="legend-item"><i class="legend-color c-2" />旗舰版</span>
        <a-button size="small" @click="resetView">重置视图</a-button>
      </a-space>
    </a-flex>
    <p class="hint">拖拽平移 · 滚轮缩放 · 悬浮查看空间信息 · 点击星球查看成员</p>

    <div
      ref="universeRef"
      class="universe"
      @wheel="onWheel"
      @mousedown="onMouseDown"
      @mousemove="onMouseMove"
      @mouseup="onMouseUp"
      @mouseleave="onMouseUp"
    >
      <!-- 粒子交互背景（鼠标靠近连线） -->
      <canvas ref="particleCanvas" class="particle-canvas" />

      <!-- 可缩放/平移的世界 -->
      <div class="world" :style="worldStyle">
        <div
          v-for="(space, i) in spaceList"
          :key="space.id"
          class="planet"
          :class="[space.spaceType === 1 ? 'planet-star' : 'planet-circle', 'level-' + (space.spaceLevel ?? 0)]"
          :style="planetStyle(space, i)"
          @mousedown.stop="onPlanetDown($event, space)"
          @click="openDetail(space)"
        >
          <span class="planet-name">{{ space.spaceName }}</span>
          <div class="planet-tooltip">
            <div class="tt-name">{{ space.spaceName }}</div>
            <div>{{ SPACE_TYPE_MAP[space.spaceType ?? 0] }} · {{ SPACE_LEVEL_MAP[space.spaceLevel ?? 0] }}</div>
            <div>资源 {{ space.totalCount ?? 0 }} / {{ space.maxCount ?? 0 }}</div>
            <div>容量 {{ formatSize(space.totalSize) }} / {{ formatSize(space.maxSize) }}</div>
            <div>创建者：{{ creatorName(space) }}</div>
          </div>
        </div>
        <div v-if="!loading && spaceList.length === 0" class="empty-tip">暂无空间</div>
      </div>
    </div>

    <!-- 空间详情弹窗：成员 + 权限 -->
    <a-modal
      v-model:open="modalVisible"
      :title="currentSpace?.spaceName"
      :width="640"
      :footer="null"
    >
      <template v-if="currentSpace">
        <div class="modal-meta">
          <a-tag :color="currentSpace.spaceType === 1 ? 'purple' : 'blue'">
            {{ SPACE_TYPE_MAP[currentSpace.spaceType ?? 0] }}
          </a-tag>
          <a-tag>{{ SPACE_LEVEL_MAP[currentSpace.spaceLevel ?? 0] }}</a-tag>
          <span>资源 {{ currentSpace.totalCount ?? 0 }} 个 · 容量 {{ formatSize(currentSpace.totalSize) }} / {{ formatSize(currentSpace.maxSize) }}</span>
        </div>

        <h4 class="member-title">空间成员（{{ membersOf(currentSpace.id).length }}）</h4>
        <a-table
          :data-source="membersOf(currentSpace.id)"
          :pagination="false"
          size="small"
          row-key="id"
        >
          <a-table-column key="user" title="成员" width="220">
            <template #default="{ record }">
              <a-space>
                <a-avatar :src="record.user?.userAvatar" :size="28">
                  {{ (record.user?.userName || '?').charAt(0) }}
                </a-avatar>
                <span class="member-link" @click="jumpToUser(record)">
                  {{ record.user?.userName || '用户#' + record.userId }}
                </span>
              </a-space>
            </template>
          </a-table-column>
          <a-table-column key="role" title="权限" width="120">
            <template #default="{ record }">
              <a-tag :color="roleColor(record.spaceRole)">{{ SPACE_ROLE_MAP[record.spaceRole] || record.spaceRole }}</a-tag>
            </template>
          </a-table-column>
          <a-table-column key="createTime" title="加入时间">
            <template #default="{ record }">{{ formatDateTime(record.createTime) }}</template>
          </a-table-column>
        </a-table>

        <div class="creator-line">
          创建者：<a-avatar :src="creatorInfo(currentSpace)?.userAvatar" :size="20" />
          {{ creatorName(currentSpace) }}
          <a-tag color="gold" style="margin-left: 6px">管理员</a-tag>
        </div>
      </template>
    </a-modal>
  </div>
</template>

<script lang="ts" setup>
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { message } from 'ant-design-vue'
import { getSpaceList } from '@/api/spaceController'
import { listSpaceUser } from '@/api/spaceUserController'
import { getUserVoById } from '@/api/adminUserController'
import { SPACE_LEVEL_MAP, SPACE_ROLE_MAP, SPACE_TYPE_MAP } from '@/constants/space'
import dayjs from 'dayjs'

const loading = ref(false)
const spaceList = ref<API.Space[]>([])
const memberList = ref<API.SpaceUserVO[]>([])
const modalVisible = ref(false)
const currentSpace = ref<API.Space | null>(null)
// 创建者信息缓存：spaceList 返回的 Space 实体只有 userId，无 user 对象，需按 userId 批量查
const userMap = ref<Record<number, API.UserVO>>({})

// ===== 视图状态：平移 + 缩放 =====
const scale = ref(1)
const tx = ref(0)
const ty = ref(0)
const worldStyle = computed(() => ({
  transform: `translate(${tx.value}px, ${ty.value}px) scale(${scale.value})`,
}))

// 拖拽状态
let dragging = false
let moved = false
let startX = 0
let startY = 0

// ===== 数据加载 =====
const fetchData = async () => {
  loading.value = true
  try {
    // 管理端：全量空间（admin 接口），pageSize 放宽
    const [spaceRes, memberRes] = await Promise.all([
      getSpaceList({ current: 1, pageSize: 200, sortField: 'createTime', sortOrder: 'descend' }),
      // ⚠️ 空 body 调用：鉴权上下文为空 → 返回 ADMIN 权限，返回全量成员（所有空间的所有成员），前端按 spaceId 分组
      listSpaceUser({}),
    ])
    if (spaceRes.data.code === 0 && spaceRes.data.data) {
      spaceList.value = spaceRes.data.data.records ?? []
      initPositions()
      // 空间列表（admin /list/page）返回的 Space 实体只带 userId，批量查创建者信息
      const userIds = [
        ...new Set(spaceList.value.map((s) => s.userId).filter((id): id is number => !!id)),
      ]
      const userResults = await Promise.all(
        userIds.map((id) =>
          getUserVoById({ id })
            .then((r) => ({ id, data: r.data.data }))
            .catch(() => ({ id, data: undefined }))
        )
      )
      userMap.value = Object.fromEntries(
        userResults.filter((r) => r.data).map((r) => [r.id, r.data!])
      )
    } else {
      message.error('获取空间列表失败，' + spaceRes.data.message)
    }
    if (memberRes.data.code === 0 && memberRes.data.data) {
      memberList.value = memberRes.data.data ?? []
    } else {
      message.error('获取成员列表失败，' + memberRes.data.message)
    }
  } catch (e: any) {
    message.error('请求失败：' + e.message)
  } finally {
    loading.value = false
  }
}

// 成员按空间分组
const membersOf = (spaceId?: number) => {
  if (!spaceId) return []
  return memberList.value.filter((m) => m.spaceId === spaceId)
}

// ===== 创建者信息 =====
const creatorInfo = (space: API.Space) => (space.userId ? userMap.value[space.userId] : undefined)
const creatorName = (space: API.Space) =>
  creatorInfo(space)?.userName || '用户#' + space.userId

// ===== 点击成员 → 跳转用户管理页并预填搜索条件 =====
const router = useRouter()
const jumpToUser = (record: API.SpaceUserVO) => {
  router.push({
    path: '/admin/userManage',
    query: {
      userName: record.user?.userName || '',
      userAccount: record.user?.userAccount || '',
    },
  })
}

// ===== 星球布局：黄金角螺旋（避免重叠）+ 可拖动（localStorage 记忆）=====
const POS_KEY = 'spaceMemberUniverse:positions'
const layoutPos = (i: number) => {
  const angle = i * 2.399963
  const r = Math.sqrt(i + 1) * 120
  return { x: r * Math.cos(angle), y: r * Math.sin(angle) }
}

// 星球大小：资源数 → 半径（22~62px，对数映射）
const planetRadius = (count?: number | null) => {
  const n = Number(count) || 0
  return Math.min(62, Math.max(22, 22 + Math.log2(n + 1) * 6))
}

// 星球自定义位置（拖拽后保存，刷新恢复）
interface PlanetPos {
  x: number
  y: number
}
const planetPos = ref<Record<number, PlanetPos>>({})

// 空间列表加载后初始化位置：优先恢复 localStorage，否则螺旋布局
const initPositions = () => {
  let saved: Record<number, PlanetPos> = {}
  try {
    saved = JSON.parse(localStorage.getItem(POS_KEY) || '{}')
  } catch {
    saved = {}
  }
  const posMap: Record<number, PlanetPos> = {}
  spaceList.value.forEach((s, i) => {
    posMap[s.id ?? i] = saved[s.id ?? i] ?? layoutPos(i)
  })
  planetPos.value = posMap
}

const planetStyle = (space: API.Space, i: number) => {
  const pos = planetPos.value[space.id ?? i] ?? layoutPos(i)
  const r = planetRadius(space.totalCount)
  return {
    left: `${pos.x}px`,
    top: `${pos.y}px`,
    width: `${r * 2}px`,
    height: `${r * 2}px`,
  }
}

// ===== 单星球拖拽（屏幕位移 ÷ 缩放比 → 世界坐标）=====
let dragPlanet: { id: number; startX: number; startY: number; ox: number; oy: number } | null = null
const onPlanetDown = (e: MouseEvent, space: API.Space) => {
  e.stopPropagation() // 不触发视图平移
  dragging = true
  moved = false
  const cur = planetPos.value[space.id ?? 0] ?? layoutPos(0)
  dragPlanet = {
    id: space.id ?? 0,
    startX: e.clientX,
    startY: e.clientY,
    ox: cur.x,
    oy: cur.y,
  }
}

// ===== 交互：缩放（以鼠标为锚点）=====
const universeRef = ref<HTMLElement | null>(null)
const onWheel = (e: WheelEvent) => {
  e.preventDefault()
  const rect = universeRef.value?.getBoundingClientRect()
  if (!rect) return
  const mx = e.clientX - rect.left
  const my = e.clientY - rect.top
  const factor = e.deltaY < 0 ? 1.12 : 0.9
  const newScale = Math.min(3, Math.max(0.3, scale.value * factor))
  // 保持鼠标所指的点位置不变
  tx.value = mx - ((mx - tx.value) * newScale) / scale.value
  ty.value = my - ((my - ty.value) * newScale) / scale.value
  scale.value = newScale
}

// ===== 交互：拖拽平移（点击与拖拽区分）=====
const onMouseDown = (e: MouseEvent) => {
  dragging = true
  moved = false
  startX = e.clientX
  startY = e.clientY
}
const onMouseMove = (e: MouseEvent) => {
  // 粒子鼠标位置（相对画布）
  updateParticleMouse(e)
  if (!dragging) return
  // 拖星球：按缩放比换算位移，更新该星球位置
  if (dragPlanet) {
    const dx = (e.clientX - dragPlanet.startX) / scale.value
    const dy = (e.clientY - dragPlanet.startY) / scale.value
    if (Math.abs(e.clientX - dragPlanet.startX) + Math.abs(e.clientY - dragPlanet.startY) > 5) {
      moved = true
    }
    planetPos.value = {
      ...planetPos.value,
      [dragPlanet.id]: { x: dragPlanet.ox + dx, y: dragPlanet.oy + dy },
    }
    return
  }
  // 拖视图：平移整个世界层
  const dx = e.clientX - startX
  const dy = e.clientY - startY
  if (Math.abs(dx) + Math.abs(dy) > 5) moved = true
  tx.value += dx
  ty.value += dy
  startX = e.clientX
  startY = e.clientY
}
const onMouseUp = () => {
  dragging = false
  if (dragPlanet) {
    dragPlanet = null
    // 拖完保存布局（刷新后保留）
    try {
      localStorage.setItem(POS_KEY, JSON.stringify(planetPos.value))
    } catch {
      /* localStorage 不可用时忽略 */
    }
  }
}

// ===== 点击星球 → 弹窗 =====
const openDetail = (space: API.Space) => {
  if (moved) return // 拖拽后不触发点击
  currentSpace.value = space
  modalVisible.value = true
}

const resetView = () => {
  scale.value = 1
  tx.value = 0
  ty.value = 0
}

// ===== 粒子背景（Canvas，鼠标交互连线）=====
const particleCanvas = ref<HTMLCanvasElement | null>(null)
const PARTICLE_RGB = '127, 155, 138' // --az-accent 灰绿
interface Particle {
  x: number
  y: number
  vx: number
  vy: number
  r: number
}
let particles: Particle[] = []
let rafId = 0
let disposeParticles: (() => void) | null = null
const mouse = { x: -9999, y: -9999 }

const updateParticleMouse = (e: MouseEvent) => {
  const canvas = particleCanvas.value
  if (!canvas) return
  const rect = canvas.getBoundingClientRect()
  mouse.x = e.clientX - rect.left
  mouse.y = e.clientY - rect.top
}

const initParticles = () => {
  const canvas = particleCanvas.value
  if (!canvas) return
  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const resize = () => {
    const parent = canvas.parentElement
    if (!parent) return
    canvas.width = parent.clientWidth
    canvas.height = parent.clientHeight
  }
  resize()
  const count = Math.min(130, Math.max(60, Math.floor(canvas.width / 11)))
  particles = Array.from({ length: count }, () => ({
    x: Math.random() * canvas.width,
    y: Math.random() * canvas.height,
    vx: (Math.random() - 0.5) * 0.55,
    vy: (Math.random() - 0.5) * 0.55,
    r: Math.random() * 2 + 1,
  }))

  const LINK_DIST = 170
  const MOUSE_LINK_DIST = 190
  const MOUSE_REPEL_DIST = 90

  const draw = () => {
    ctx.clearRect(0, 0, canvas.width, canvas.height)
    // 移动 + 边界反弹 + 鼠标排斥
    for (const p of particles) {
      p.x += p.vx
      p.y += p.vy
      if (p.x < 0 || p.x > canvas.width) p.vx *= -1
      if (p.y < 0 || p.y > canvas.height) p.vy *= -1
      // 鼠标靠近时粒子被轻微推开，交互感更强
      const dx = p.x - mouse.x
      const dy = p.y - mouse.y
      const d = Math.hypot(dx, dy)
      if (d < MOUSE_REPEL_DIST && d > 0.01) {
        const force = ((MOUSE_REPEL_DIST - d) / MOUSE_REPEL_DIST) * 1.2
        p.vx += (dx / d) * force
        p.vy += (dy / d) * force
      }
    }
    // 粒子间连线
    for (let i = 0; i < particles.length; i++) {
      const a = particles[i]
      for (let j = i + 1; j < particles.length; j++) {
        const b = particles[j]
        const dx = a.x - b.x
        const dy = a.y - b.y
        const d = Math.hypot(dx, dy)
        if (d < LINK_DIST) {
          ctx.strokeStyle = `rgba(${PARTICLE_RGB}, ${(1 - d / LINK_DIST) * 0.3})`
          ctx.lineWidth = 1
          ctx.beginPath()
          ctx.moveTo(a.x, a.y)
          ctx.lineTo(b.x, b.y)
          ctx.stroke()
        }
      }
      // 粒子-鼠标连线
      const dx = a.x - mouse.x
      const dy = a.y - mouse.y
      const d = Math.hypot(dx, dy)
      if (d < MOUSE_LINK_DIST) {
        ctx.strokeStyle = `rgba(${PARTICLE_RGB}, ${(1 - d / MOUSE_LINK_DIST) * 0.6})`
        ctx.lineWidth = 1.4
        ctx.beginPath()
        ctx.moveTo(a.x, a.y)
        ctx.lineTo(mouse.x, mouse.y)
        ctx.stroke()
      }
    }
    // 粒子
    for (const p of particles) {
      ctx.fillStyle = `rgba(${PARTICLE_RGB}, 0.68)`
      ctx.beginPath()
      ctx.arc(p.x, p.y, p.r, 0, Math.PI * 2)
      ctx.fill()
    }
    rafId = requestAnimationFrame(draw)
  }
  draw()
  window.addEventListener('resize', resize)
  disposeParticles = () => {
    cancelAnimationFrame(rafId)
    window.removeEventListener('resize', resize)
  }
}

// ===== 工具 =====
const formatSize = (size?: number | string | null) => {
  const n = Number(size)
  if (!n || n <= 0) return '0B'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let i = 0
  let s = n
  while (s >= 1024 && i < units.length - 1) {
    s /= 1024
    i++
  }
  return `${s.toFixed(s >= 100 ? 0 : 1)}${units[i]}`
}

const formatDateTime = (t?: string) => (t ? dayjs(t).format('YYYY-MM-DD HH:mm') : '')

const roleColor = (role?: string) => {
  if (role === 'admin') return 'gold'
  if (role === 'editor') return 'blue'
  return 'default'
}

onMounted(() => {
  fetchData()
  initParticles()
})

onBeforeUnmount(() => {
  disposeParticles?.()
})
</script>

<style scoped>
#spaceMemberUniversePage {
  padding: 24px;
}

.hint {
  margin: 0 0 12px;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--az-text-secondary);
}

.legend-shape {
  width: 10px;
  height: 10px;
  display: inline-block;
}

.shape-private {
  border-radius: 50%;
  background: #7f9b8a;
}

.shape-team {
  background: #8aa8c8;
  clip-path: polygon(50% 0%, 61% 35%, 98% 35%, 68% 57%, 79% 91%, 50% 70%, 21% 91%, 32% 57%, 2% 35%, 39% 35%);
}

.legend-color {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  display: inline-block;
}

.c-0 {
  background: #7f9b8a;
}
.c-1 {
  background: #8aa8c8;
}
.c-2 {
  background: #b5a6cb;
}

/* ===== 宇宙容器（浅色）===== */
.universe {
  position: relative;
  height: calc(100vh - 240px);
  min-height: 460px;
  border-radius: 24px;
  overflow: hidden;
  cursor: grab;
  background: linear-gradient(180deg, #fbfdfc 0%, #f3f8f5 55%, #eaf2ed 100%);
  border: 1px solid rgba(127, 155, 138, 0.16);
  user-select: none;
}

.universe:active {
  cursor: grabbing;
}

/* 粒子层 */
.particle-canvas {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

/* 世界层（缩放/平移） */
.world {
  position: absolute;
  left: 50%;
  top: 50%;
  width: 0;
  height: 0;
}

.empty-tip {
  position: absolute;
  left: 50%;
  top: 50%;
  transform: translate(-50%, -50%);
  color: var(--az-text-tertiary);
}

/* ===== 星球（苹果风简约）===== */
.planet {
  position: absolute;
  transform: translate(-50%, -50%);
  cursor: pointer;
  transition: transform 0.2s ease, box-shadow 0.2s ease, filter 0.2s ease;
}

.planet:hover {
  z-index: 10;
  transform: translate(-50%, -50%) scale(1.06);
}

/* 圆形（私有空间） */
.planet-circle {
  border-radius: 50%;
  background: radial-gradient(circle at 30% 26%, rgba(255, 255, 255, 0.45), transparent 46%), var(--planet-color);
  border: 1.5px solid rgba(255, 255, 255, 0.85);
  box-shadow: 0 8px 22px var(--planet-shadow), inset 0 1px 0 rgba(255, 255, 255, 0.7);
}

/* 五角星（团队空间） */
.planet-star {
  background: radial-gradient(circle at 30% 26%, rgba(255, 255, 255, 0.4), transparent 44%), var(--planet-color);
  clip-path: polygon(50% 0%, 61% 35%, 98% 35%, 68% 57%, 79% 91%, 50% 70%, 21% 91%, 32% 57%, 2% 35%, 39% 35%);
  filter: drop-shadow(0 6px 14px var(--planet-shadow));
}

/* 等级色（项目莫兰迪色系） */
.planet-circle.level-0,
.planet-star.level-0 {
  --planet-color: #7f9b8a;
  --planet-shadow: rgba(95, 127, 109, 0.3);
}
.planet-circle.level-1,
.planet-star.level-1 {
  --planet-color: #8aa8c8;
  --planet-shadow: rgba(106, 139, 173, 0.3);
}
.planet-circle.level-2,
.planet-star.level-2 {
  --planet-color: #b5a6cb;
  --planet-shadow: rgba(133, 117, 162, 0.3);
}

/* 星球名称（常驻显示，hover 高亮） */
.planet-name {
  position: absolute;
  left: 50%;
  top: calc(100% + 6px);
  transform: translateX(-50%);
  max-width: 150px;
  padding: 2px 10px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.82);
  color: var(--az-text-primary);
  font-size: 12px;
  font-weight: 500;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  pointer-events: none;
  box-shadow: 0 2px 8px rgba(95, 127, 109, 0.12);
  transition: background 0.2s, box-shadow 0.2s;
}

.planet:hover .planet-name {
  background: rgba(255, 255, 255, 0.96);
  box-shadow: 0 3px 12px rgba(95, 127, 109, 0.22);
}

/* 悬浮信息卡（毛玻璃） */
.planet-tooltip {
  position: absolute;
  left: 50%;
  bottom: calc(100% + 12px);
  transform: translateX(-50%);
  width: 216px;
  padding: 12px 14px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.78);
  backdrop-filter: blur(18px) saturate(1.4);
  -webkit-backdrop-filter: blur(18px) saturate(1.4);
  border: 1px solid rgba(255, 255, 255, 0.62);
  box-shadow: 0 12px 32px rgba(80, 100, 90, 0.14);
  color: var(--az-text-secondary);
  font-size: 12px;
  line-height: 1.9;
  opacity: 0;
  pointer-events: none;
  transition: opacity 0.2s;
  z-index: 20;
}

.planet:hover .planet-tooltip {
  opacity: 1;
}

.tt-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--az-text-primary);
  margin-bottom: 2px;
}

/* ===== 弹窗 ===== */
.modal-meta {
  margin-bottom: 8px;
  font-size: 13px;
  color: var(--az-text-secondary);
}

.member-title {
  margin: 12px 0 8px;
  font-size: 14px;
}

.creator-line {
  margin-top: 12px;
  font-size: 13px;
  color: var(--az-text-secondary);
  display: flex;
  align-items: center;
  gap: 6px;
}

/* 成员名链接（点击跳转用户管理页） */
.member-link {
  color: var(--az-accent-strong);
  cursor: pointer;
  transition: color 0.2s;
}

.member-link:hover {
  color: var(--az-accent);
  text-decoration: underline;
}
</style>
