<template>
  <div id="adminDashboardPage">
    <section class="dashboard-hero az-glass">
      <div>
        <span class="az-pill">Overview</span>
        <h2>管理员控制台</h2>
        <p>统一进入用户、资源、空间和运营能力，后续可接入真实统计和监控接口。</p>
      </div>
      <a-button type="primary" shape="round" @click="router.push('/admin/pictureManage')">
        进入图片管理
      </a-button>
    </section>

    <section class="module-grid">
      <article
        v-for="item in modules"
        :key="item.title"
        class="module-card az-glass az-card-hover"
        :class="{ disabled: item.disabled }"
        @click="handleModuleClick(item)"
      >
        <component :is="item.icon" class="module-icon" />
        <span>{{ item.group }}</span>
        <h3>{{ item.title }}</h3>
        <p>{{ item.desc }}</p>
      </article>
    </section>

    <section class="insight-grid">
      <div class="insight-card az-glass">
        <h3>运营概览</h3>
        <div class="fake-chart">
          <span v-for="height in [42, 68, 54, 78, 64, 86, 72]" :key="height" :style="{ height: `${height}%` }"></span>
        </div>
      </div>
      <div class="insight-card az-glass">
        <h3>待办能力</h3>
        <ul>
          <li>AI 审核：四层防御已上线（IMS 轻扫 / 敏感词 DFA / 多 Agent 预审 / 人工工作流），入口见 AI 审核模块</li>
          <li>系统监控：待接入运行指标</li>
          <li>敏感词词库：1803 词已就绪（管理端可增删改）</li>
        </ul>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import {
  AppstoreOutlined,
  BarChartOutlined,
  CloudUploadOutlined,
  CommentOutlined,
  FileImageOutlined,
  FileTextOutlined,
  HeartOutlined,
  PlayCircleOutlined,
  RobotOutlined,
  SafetyCertificateOutlined,
  TagsOutlined,
  TeamOutlined,
  UserOutlined,
  WarningOutlined,
} from '@ant-design/icons-vue'
import { showComingSoon } from '@/utils/featureFlag'

const router = useRouter()

const modules = [
  {
    title: '用户管理',
    desc: '管理用户资料、角色与账号状态。',
    group: 'User',
    path: '/admin/userManage',
    icon: UserOutlined,
  },
  {
    title: '图片管理',
    desc: '审核、编辑和维护公共图库资源。',
    group: 'Resource',
    path: '/admin/pictureManage',
    icon: FileImageOutlined,
  },
  {
    title: '文档管理',
    desc: '审核、检索与管理平台文档资源。',
    group: 'Resource',
    path: '/admin/documentManage',
    icon: FileTextOutlined,
  },
  {
    title: '视频管理',
    desc: '审核转码状态、管理视频资源与播放。',
    group: 'Resource',
    path: '/admin/videoManage',
    icon: PlayCircleOutlined,
  },
  {
    title: '分类管理',
    desc: '维护资源分类体系，支持多级分类和启停用。',
    group: 'Resource',
    path: '/admin/categoryManage',
    icon: TagsOutlined,
  },
  {
    title: '批量创建',
    desc: '通过关键词批量抓取和创建图片。',
    group: 'Create',
    path: '/admin/pictureBatch',
    icon: CloudUploadOutlined,
  },
  {
    title: '空间管理',
    desc: '管理用户空间、团队空间和容量配置。',
    group: 'Space',
    path: '/admin/spaceManage',
    icon: AppstoreOutlined,
  },
  {
    title: '空间分析',
    desc: '查看公共图库或全空间分析面板。',
    group: 'Analyze',
    path: '/admin/spaceAnalyze',
    icon: BarChartOutlined,
  },
  {
    title: '互动管理',
    desc: '管理点赞、收藏等互动数据和统计分析。',
    group: 'Analyze',
    path: '/admin/interactionManage',
    icon: HeartOutlined,
  },
  {
    title: '成员管理',
    desc: '空间宇宙图谱：查看所有空间成员与权限。',
    group: 'Team',
    path: '/admin/spaceMemberManage',
    icon: TeamOutlined,
  },
  {
    title: '评论管理',
    desc: '统一处理评论审核、拒绝和隐藏。',
    group: 'Content',
    path: '/admin/commentManage',
    icon: CommentOutlined,
  },
  {
    title: '敏感词管理',
    desc: '维护内容安全词库，支持增删改与启停用，热更新即时生效。',
    group: 'Content',
    path: '/admin/sensitiveWordManage',
    icon: SafetyCertificateOutlined,
  },
  {
    title: 'AI 审核记录',
    desc: 'AI 预审记录、Agent 结论明细与人工复核链路。',
    group: 'AI',
    path: '/admin/aiAuditRecord',
    icon: RobotOutlined,
  },
  {
    title: 'AI 审核统计',
    desc: '每日裁决分布、置信度分桶与 Agent 拦截率观测。',
    group: 'AI',
    path: '/admin/aiAudit/stats',
    icon: BarChartOutlined,
  },
  {
    title: '违规日志',
    desc: 'Layer 0 内容安全违规记录与误判恢复闭环。',
    group: 'AI',
    path: '/admin/contentViolation',
    icon: WarningOutlined,
  },
]

const handleModuleClick = (item: (typeof modules)[number]) => {
  if (item.disabled || !item.path) {
    showComingSoon(item.title)
    return
  }
  router.push(item.path)
}
</script>

<style scoped>
#adminDashboardPage {
  padding-bottom: 44px;
}

.dashboard-hero {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
  padding: 32px;
  border-radius: 34px;
  margin-bottom: 18px;
}

.dashboard-hero h2 {
  margin: 18px 0 12px;
  color: var(--az-text-primary);
  font-size: clamp(34px, 4vw, 56px);
  line-height: 1.05;
  letter-spacing: -0.06em;
}

.dashboard-hero p {
  max-width: 680px;
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.8;
}

.module-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(220px, 1fr));
  gap: 16px;
}

.module-card {
  min-height: 190px;
  padding: 22px;
  border-radius: 28px;
  cursor: pointer;
}

.module-card.disabled {
  opacity: 0.62;
}

.module-icon {
  color: var(--az-accent-strong);
  font-size: 28px;
}

.module-card span {
  display: block;
  margin-top: 18px;
  color: var(--az-text-tertiary);
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

.module-card h3 {
  margin: 8px 0;
  color: var(--az-text-primary);
  font-size: 20px;
}

.module-card p {
  margin: 0;
  color: var(--az-text-secondary);
  line-height: 1.7;
}

.insight-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.2fr) minmax(280px, 0.8fr);
  gap: 16px;
  margin-top: 16px;
}

.insight-card {
  min-height: 240px;
  padding: 22px;
  border-radius: 30px;
}

.insight-card h3 {
  margin: 0 0 18px;
}

.fake-chart {
  height: 170px;
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.fake-chart span {
  flex: 1;
  border-radius: 999px 999px 10px 10px;
  background: linear-gradient(180deg, var(--az-accent), rgba(127, 155, 138, 0.22));
}

.insight-card li {
  margin-bottom: 12px;
  color: var(--az-text-secondary);
}

@media (max-width: 860px) {
  .dashboard-hero,
  .insight-grid {
    grid-template-columns: 1fr;
  }

  .dashboard-hero {
    flex-direction: column;
  }
}
</style>
