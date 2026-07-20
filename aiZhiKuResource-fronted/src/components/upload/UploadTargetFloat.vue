<template>
  <Teleport to="body">
    <aside
      class="upload-target-float"
      :class="[`upload-target-float--${variant}`, { 'upload-target-float--edit': isEdit }]"
      role="status"
      aria-live="polite"
    >
      <div class="upload-target-float__shine" />
      <div class="upload-target-float__head">
        <span class="upload-target-float__icon">{{ meta.icon }}</span>
        <div>
          <span class="upload-target-float__eyebrow">{{ meta.eyebrow }}</span>
          <strong class="upload-target-float__title">{{ meta.title }}</strong>
        </div>
      </div>
      <p class="upload-target-float__desc">{{ meta.description }}</p>
      <a v-if="spaceHref" :href="spaceHref" class="upload-target-float__link">
        进入空间：{{ spaceName || '当前空间' }}
      </a>
      <span v-if="variant === 'loading'" class="upload-target-float__loading">正在识别空间类型…</span>
    </aside>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getSpaceVoById } from '@/api/spaceController'
import { SPACE_TYPE_ENUM } from '@/constants/space'

const props = withDefaults(
  defineProps<{
    resourceLabel?: string
    spaceId?: string
    spaceType?: number
    isEdit?: boolean
  }>(),
  {
    resourceLabel: '资源',
    isEdit: false,
  },
)

const spaceName = ref('')
const resolvedSpaceType = ref<number | undefined>(props.spaceType)

const variant = computed(() => {
  if (!props.spaceId) return 'public'
  if (resolvedSpaceType.value === SPACE_TYPE_ENUM.PRIVATE) return 'private'
  if (resolvedSpaceType.value === SPACE_TYPE_ENUM.TEAM) return 'team'
  return 'loading'
})

const spaceHref = computed(() => (props.spaceId ? `/space/${props.spaceId}` : undefined))

const meta = computed(() => {
  const action = props.isEdit ? '编辑' : '上传'
  const resource = props.resourceLabel

  if (variant.value === 'public') {
    return {
      icon: '🌐',
      eyebrow: `${action}目标 · 公共库`,
      title: '公共知识库',
      description: `${resource}将发布到首页公共广场，提交后需管理员审核通过方可对外展示。`,
    }
  }
  if (variant.value === 'private') {
    return {
      icon: '🔒',
      eyebrow: `${action}目标 · 私密空间`,
      title: spaceName.value || '私密空间',
      description: `默认仅空间内可见；若选择「公开分享」，需审核后才会出现在首页。`,
    }
  }
  if (variant.value === 'team') {
    return {
      icon: '👥',
      eyebrow: `${action}目标 · 团队空间`,
      title: spaceName.value || '团队空间',
      description: `支持团队可见或公开分享；成员协作管理，公开分享同样需审核。`,
    }
  }
  return {
    icon: '⏳',
    eyebrow: `${action}目标 · 空间`,
    title: spaceName.value || '资源空间',
    description: `正在加载空间信息，请稍候…`,
  }
})

const loadSpaceInfo = async (id: string) => {
  try {
    const res = await getSpaceVoById({ id })
    if (res.data.code === 0 && res.data.data) {
      spaceName.value = res.data.data.spaceName || ''
      if (props.spaceType == null) {
        resolvedSpaceType.value = res.data.data.spaceType
      }
    }
  } catch {
    // 降级展示 loading 文案
  }
}

watch(
  () => [props.spaceId, props.spaceType] as const,
  ([id, type]) => {
    resolvedSpaceType.value = type
    if (!id) {
      spaceName.value = ''
      resolvedSpaceType.value = undefined
      return
    }
    if (type != null) {
      loadSpaceInfo(id)
      return
    }
    resolvedSpaceType.value = undefined
    loadSpaceInfo(id)
  },
  { immediate: true },
)
</script>

<style>
.upload-target-float {
  position: fixed;
  right: 24px;
  bottom: 28px;
  z-index: 1000;
  width: min(360px, calc(100vw - 32px));
  padding: 18px 20px;
  border-radius: 24px;
  border: 1px solid rgba(255, 255, 255, 0.72);
  background: rgba(255, 255, 255, 0.82);
  backdrop-filter: blur(18px);
  box-shadow:
    0 22px 48px rgba(40, 60, 50, 0.16),
    inset 0 1px 0 rgba(255, 255, 255, 0.9);
  animation: upload-target-float-in 420ms var(--az-ease-soft, ease) both,
    upload-target-bob 4.8s ease-in-out 420ms infinite;
  overflow: hidden;
}

.upload-target-float__shine {
  position: absolute;
  inset: 0 auto 0 0;
  width: 5px;
  border-radius: 24px 0 0 24px;
  background: var(--upload-target-accent, #7f9b8a);
}

.upload-target-float--public {
  --upload-target-accent: #5b8def;
}

.upload-target-float--private {
  --upload-target-accent: #9b7ed9;
}

.upload-target-float--team {
  --upload-target-accent: #3aa88a;
}

.upload-target-float--loading {
  --upload-target-accent: #8a96a6;
}

.upload-target-float--edit .upload-target-float__eyebrow::after {
  content: ' · 编辑中';
  opacity: 0.75;
}

.upload-target-float__head {
  display: flex;
  align-items: flex-start;
  gap: 12px;
}

.upload-target-float__icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 42px;
  height: 42px;
  border-radius: 14px;
  font-size: 22px;
  background: color-mix(in srgb, var(--upload-target-accent) 14%, white);
  flex-shrink: 0;
}

.upload-target-float__eyebrow {
  display: block;
  color: var(--upload-target-accent, var(--az-accent-strong));
  font-size: 11px;
  font-weight: 800;
  letter-spacing: 0.14em;
  text-transform: uppercase;
}

.upload-target-float__title {
  display: block;
  margin-top: 2px;
  color: var(--az-text-primary);
  font-size: 18px;
  line-height: 1.25;
  letter-spacing: -0.03em;
}

.upload-target-float__desc {
  margin: 12px 0 0;
  color: var(--az-text-secondary);
  font-size: 13px;
  line-height: 1.65;
}

.upload-target-float__link {
  display: inline-flex;
  margin-top: 12px;
  color: var(--upload-target-accent, var(--az-accent-strong));
  font-size: 13px;
  font-weight: 700;
}

.upload-target-float__link:hover {
  text-decoration: underline;
}

.upload-target-float__loading {
  display: inline-block;
  margin-top: 10px;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

@keyframes upload-target-float-in {
  from {
    opacity: 0;
    transform: translateY(16px) scale(0.96);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
  }
}

@keyframes upload-target-bob {
  0%,
  100% {
    transform: translateY(0);
  }
  50% {
    transform: translateY(-6px);
  }
}

@media (max-width: 720px) {
  .upload-target-float {
    right: 12px;
    left: 12px;
    bottom: 16px;
    width: auto;
  }
}
</style>
