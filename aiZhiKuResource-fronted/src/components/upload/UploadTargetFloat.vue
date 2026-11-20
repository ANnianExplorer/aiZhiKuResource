<template>
  <Teleport to="body">
    <details class="upload-target-float">
      <summary>
        <span class="target-icon" aria-hidden="true">
          <GlobalOutlined v-if="variant === 'public'" />
          <LockOutlined v-else-if="variant === 'private'" />
          <TeamOutlined v-else-if="variant === 'team'" />
          <FolderOutlined v-else />
        </span>
        <span class="target-label">
          <small>{{ meta.eyebrow }}</small>
          <strong :title="meta.title">{{ meta.title }}</strong>
        </span>
        <UpOutlined class="target-chevron" aria-hidden="true" />
      </summary>
      <div class="target-content">
        <p>{{ meta.description }}</p>
        <RouterLink v-if="spaceHref" :to="spaceHref">
          进入空间 <ArrowRightOutlined aria-hidden="true" />
        </RouterLink>
      </div>
    </details>
  </Teleport>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowRightOutlined, FolderOutlined, GlobalOutlined, LockOutlined, TeamOutlined, UpOutlined } from '@ant-design/icons-vue'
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

      eyebrow: `${action}目标 · 公共库`,
      title: '公共知识库',
      description: `${resource}将发布到首页公共广场，提交后需管理员审核通过方可对外展示。`,
    }
  }
  if (variant.value === 'private') {
    return {

      eyebrow: `${action}目标 · 私密空间`,
      title: spaceName.value || '私密空间',
      description: `默认仅空间内可见；若选择「公开分享」，需审核后才会出现在首页。`,
    }
  }
  if (variant.value === 'team') {
    return {

      eyebrow: `${action}目标 · 团队空间`,
      title: spaceName.value || '团队空间',
      description: `支持团队可见或公开分享；成员协作管理，公开分享同样需审核。`,
    }
  }
  return {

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

<style scoped>
.upload-target-float {
  position: fixed;
  right: max(46px, env(safe-area-inset-right));
  bottom: max(16px, env(safe-area-inset-bottom));
  z-index: 1000;
  width: min(238px, calc(100vw - 64px));
  border: 1px solid var(--az-border-subtle);
  border-radius: 15px;
  background: #fbfcfa;
  box-shadow: 0 8px 28px rgba(40, 60, 50, 0.14);
}

.upload-target-float summary {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 10px;
  border-radius: inherit;
  list-style: none;
  cursor: pointer;
}

.upload-target-float summary::-webkit-details-marker { display: none; }

.target-icon {
  display: grid;
  place-items: center;
  flex: 0 0 32px;
  height: 32px;
  border-radius: 9px;
  background: #e6eee8;
  color: #315844;
}

.target-label {
  display: grid;
  flex: 1;
  min-width: 0;
}

.target-label small { color: var(--az-text-secondary); }
.target-label strong {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.target-chevron { color: var(--az-text-secondary); font-size: 11px; }
.upload-target-float[open] .target-chevron { transform: rotate(180deg); }

.target-content {
  margin: 0 10px;
  padding: 9px 0 12px;
  border-top: 1px solid var(--az-border-subtle);
  font-size: 13px;
}

.target-content p {
  margin: 0;
  color: var(--az-text-secondary);
}

.target-content a {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  margin-top: 8px;
  color: #315844;
  font-weight: 600;
}
</style>
