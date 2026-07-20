<template>
  <div id="aboutPage" class="az-page">
    <section class="about-hero az-glass">
      <span class="az-pill">关于平台</span>
      <h1>aiZhiKu 资源智库</h1>
      <p>
        面向个人与团队的资源管理与协作平台，帮助你将图片、文档、视频等资料沉淀为可检索、可分享、可治理的知识资产。
      </p>
      <div class="hero-actions">
        <a-button type="primary" size="large" shape="round" @click="router.push('/')">开始探索</a-button>
        <a-button size="large" shape="round" @click="router.push('/add_picture')">上传资源</a-button>
      </div>
    </section>

    <section class="feature-grid">
      <article v-for="item in features" :key="item.title" class="feature-card az-glass">
        <div class="feature-icon" :class="item.tone">
          <component :is="item.icon" />
        </div>
        <h3>{{ item.title }}</h3>
        <p>{{ item.desc }}</p>
      </article>
    </section>

    <section class="info-block az-glass">
      <h2 class="az-section-title">平台能做什么</h2>
      <ul class="info-list">
        <li>统一收录图片、文档、视频等多类型资源，支持分类、标签与检索</li>
        <li>提供私密空间、团队空间与公共广场，满足不同场景的权限与分享需求</li>
        <li>支持点赞、收藏、评论等互动能力，让优质内容更容易被发现</li>
        <li>管理端提供审核、成员与数据分析能力，便于团队治理资源质量</li>
      </ul>
    </section>

    <section class="space-block az-glass">
      <h2 class="az-section-title">空间类型</h2>
      <div class="space-cards">
        <div v-for="space in spaceTypes" :key="space.title" class="space-card">
          <strong>{{ space.title }}</strong>
          <p>{{ space.desc }}</p>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { FileImageOutlined, FileTextOutlined, PlaySquareOutlined } from '@ant-design/icons-vue'

const router = useRouter()

const features = [
  {
    title: '图片资源',
    desc: '支持上传、压缩展示与协作编辑，适合素材库与灵感收集。',
    icon: FileImageOutlined,
    tone: 'tone-picture',
  },
  {
    title: '文档资源',
    desc: '支持 PDF、Word、Markdown 等格式在线预览与下载分享。',
    icon: FileTextOutlined,
    tone: 'tone-document',
  },
  {
    title: '视频资源',
    desc: '面向课程、演示与媒体素材的视频管理能力，持续完善中。',
    icon: PlaySquareOutlined,
    tone: 'tone-video',
  },
]

const spaceTypes = [
  { title: '私密空间', desc: '仅自己或受邀成员可见，适合个人草稿与内部资料。' },
  { title: '团队空间', desc: '成员按角色协作，支持团队内共享与权限控制。' },
  { title: '公共广场', desc: '审核通过的资源对外展示，便于发现与传播。' },
]
</script>

<style scoped>
#aboutPage {
  padding: 4px 0 48px;
}

.about-hero {
  padding: 42px;
  margin-bottom: 24px;
  border-radius: 36px;
  border: 1px solid rgba(255, 255, 255, 0.78);
  box-shadow: var(--az-shadow-soft);
}

.about-hero h1 {
  margin: 18px 0 14px;
  color: var(--az-text-primary);
  font-size: clamp(32px, 4vw, 52px);
  letter-spacing: -0.04em;
}

.about-hero p {
  max-width: 720px;
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 16px;
  line-height: 1.8;
}

.hero-actions {
  display: flex;
  gap: 12px;
  margin-top: 28px;
}

.feature-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
  margin-bottom: 24px;
}

.feature-card {
  padding: 24px;
  border-radius: 28px;
}

.feature-icon {
  width: 48px;
  height: 48px;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 14px;
  border-radius: 16px;
  font-size: 22px;
}

.tone-picture {
  color: #5f7f6d;
  background: rgba(127, 155, 138, 0.16);
}

.tone-document {
  color: #2b7cd3;
  background: rgba(43, 124, 211, 0.12);
}

.tone-video {
  color: #d04b00;
  background: rgba(208, 75, 0, 0.12);
}

.feature-card h3 {
  margin: 0 0 8px;
  color: var(--az-text-primary);
  font-size: 18px;
}

.feature-card p {
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 14px;
  line-height: 1.7;
}

.info-block,
.space-block {
  padding: 28px;
  margin-bottom: 24px;
  border-radius: 28px;
}

.info-list {
  margin: 16px 0 0;
  padding-left: 20px;
  color: var(--az-text-secondary);
  line-height: 1.9;
}

.space-cards {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  margin-top: 16px;
}

.space-card {
  padding: 18px;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.45);
  border: 1px solid var(--az-border-subtle);
}

.space-card strong {
  display: block;
  margin-bottom: 8px;
  color: var(--az-text-primary);
  font-size: 16px;
}

.space-card p {
  margin: 0;
  color: var(--az-text-secondary);
  font-size: 13px;
  line-height: 1.7;
}

@media (max-width: 900px) {
  .feature-grid,
  .space-cards {
    grid-template-columns: 1fr;
  }

  .about-hero {
    padding: 28px;
  }

  .hero-actions {
    flex-direction: column;
    align-items: stretch;
  }
}
</style>
