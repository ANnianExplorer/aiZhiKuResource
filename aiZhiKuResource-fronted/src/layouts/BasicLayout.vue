<template>
  <div id="basicLayout" @keydown.esc="closeSider">
    <div class="ambient ambient-one"></div>
    <div class="ambient ambient-two"></div>

    <header class="header-shell az-glass" :inert="siderOpen">
      <GlobalHeader />
    </header>

    <div class="layout-body" :class="{ 'layout-home': route.path === '/' }" :inert="siderOpen">
      <main ref="contentShellRef" class="content-shell az-scrollbar-hidden">
        <div class="content-inner">
          <router-view />
        </div>
      </main>
    </div>

    <footer class="footer-shell" :inert="siderOpen">
      <span>aiZhiKu Resource</span>
      <a href="https://github.com/ANnianExplorer" target="_blank">ANnianExplorer</a>
    </footer>

    <template v-if="loginUserId">
      <Transition name="sider-backdrop">
        <div v-if="siderOpen" class="sider-backdrop" aria-hidden="true" @click="closeSider()" />
      </Transition>
      <div class="sider-shell" :class="{ 'sider-open': siderOpen }">
        <button
          ref="siderToggle"
          class="sider-toggle"
          type="button"
          aria-controls="workspace-sider"
          :aria-expanded="siderOpen"
          :aria-label="siderOpen ? '收起侧边栏' : '展开侧边栏'"
          :title="siderOpen ? '收起侧边栏' : '展开侧边栏'"
          @click="toggleSider"
        >
          <RightOutlined aria-hidden="true" class="sider-chevron" />
        </button>
        <aside id="workspace-sider" class="sider-panel" aria-label="资源空间" :inert="!siderOpen">
          <GlobalSider @navigate="closeSider()" />
        </aside>
      </div>
    </template>
  </div>
</template>
<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { RightOutlined } from '@ant-design/icons-vue'
import GlobalHeader from '@/components/global/GlobalHeader.vue'
import GlobalSider from '@/components/global/GlobalSider.vue'
import { useLoginUserStore } from '@/stores/useLoginUserStore'

const route = useRoute()
const contentShellRef = ref<HTMLElement | null>(null)
const loginUserStore = useLoginUserStore()
const loginUserId = computed(() => loginUserStore.loginUser.id)
const siderOpen = ref(false)
const siderToggle = ref<HTMLButtonElement | null>(null)

const closeSider = () => {
  if (!siderOpen.value) return
  siderOpen.value = false
  siderToggle.value?.focus()
}

const toggleSider = () => {
  if (siderOpen.value) closeSider()
  else siderOpen.value = true
}

watch(loginUserId, () => {
  siderOpen.value = false
})

watch(
  () => route.fullPath,
  async () => {
    closeSider()
    await nextTick()
    contentShellRef.value?.scrollTo({
      top: 0,
      behavior: 'smooth',
    })
  },
)
</script>
<style scoped>
#basicLayout {
  position: relative;
  height: 100vh;
  height: 100dvh;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  color: var(--az-text-primary);
}

.ambient {
  position: fixed;
  pointer-events: none;
  filter: blur(4px);
  opacity: 0.7;
  z-index: 0;
}

.ambient-one {
  top: -120px;
  left: -80px;
  width: 360px;
  height: 360px;
  border-radius: 50%;
  background: rgba(127, 155, 138, 0.24);
}

.ambient-two {
  right: -120px;
  bottom: 8vh;
  width: 420px;
  height: 420px;
  border-radius: 50%;
  background: rgba(181, 166, 203, 0.18);
}

.header-shell {
  position: sticky;
  top: 14px;
  z-index: 20;
  width: min(1440px, calc(100% - 32px));
  height: 72px;
  flex-shrink: 0;
  margin: 14px auto 0;
  padding: 0 18px;
  border-radius: var(--az-radius-xl);
}

.layout-body {
  position: relative;
  z-index: 1;
  display: flex;
  flex: 1;
  min-height: 0;
  width: min(1480px, calc(100% - 32px));
  margin: 16px auto 0;
}

.layout-body.layout-home {
  width: min(1440px, calc(100% - 64px));
}

.sider-shell {
  position: fixed;
  z-index: 41;
  inset: 0 auto 0 0;
  width: min(256px, calc(100% - 48px));
  transform: translateX(-100%);
  transition: transform 240ms var(--az-ease-soft);
}

.sider-shell.sider-open {
  transform: translateX(0);
}

.sider-panel {
  height: 100%;
  overflow: auto;
  overscroll-behavior: contain;
  background: var(--az-page-bg);
  border-right: 1px solid var(--az-border-subtle);
}

.sider-backdrop {
  position: fixed;
  z-index: 40;
  inset: 0;
  background: rgba(24, 43, 33, 0.24);
}

.sider-backdrop-enter-active,
.sider-backdrop-leave-active {
  transition: opacity 240ms ease;
}

.sider-backdrop-enter-from,
.sider-backdrop-leave-to {
  opacity: 0;
}

.sider-toggle {
  position: absolute;
  top: 45%;
  left: 100%;
  display: grid;
  place-items: center;
  width: 24px;
  height: 48px;
  padding: 0;
  border: 0;
  border-radius: 0 10px 10px 0;
  background: #466454;
  color: #fff;
  box-shadow: 2px 2px 10px rgba(47, 58, 52, 0.16);
  cursor: pointer;
}

.sider-toggle:focus-visible {
  outline: 2px solid var(--az-text-primary);
  outline-offset: 2px;
}

.sider-chevron {
  animation: sider-nudge 3s ease-in-out infinite;
}

.sider-open .sider-chevron {
  animation: none;
  transform: rotate(180deg);
}

@keyframes sider-nudge {
  0%, 28%, 100% { transform: translateX(0); }
  14% { transform: translateX(3px); }
}

@media (prefers-reduced-motion: reduce) {
  .sider-shell,
  .sider-backdrop-enter-active,
  .sider-backdrop-leave-active {
    transition: none;
  }

  .sider-chevron {
    animation: none;
  }
}

.content-shell {
  flex: 1;
  min-width: 0;
  overflow-y: auto;
  padding-bottom: 64px;
}

.content-inner {
  min-height: 100%;
}

.footer-shell {
  position: fixed;
  right: 28px;
  bottom: 18px;
  z-index: 4;
  display: flex;
  align-items: center;
  gap: 10px;
  color: var(--az-text-tertiary);
  font-size: 12px;
}

.footer-shell a {
  color: var(--az-accent-strong);
}

@media (max-width: 960px) {
  .header-shell {
    top: 8px;
    width: calc(100% - 20px);
    height: 56px;
    margin-top: 8px;
    padding: 0 10px;
  }

  .layout-body {
    width: calc(100% - 20px);
  }

  .footer-shell {
    display: none;
  }
}

@media (max-width: 620px) {
  .layout-body.layout-home {
    width: calc(100% - 48px);
    margin-top: 10px;
  }
}

</style>
