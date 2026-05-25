<template>
  <div id="basicLayout">
    <div class="ambient ambient-one"></div>
    <div class="ambient ambient-two"></div>

    <header class="header-shell az-glass">
        <GlobalHeader />
    </header>

    <div class="layout-body">
      <aside class="sider-shell">
        <GlobalSider />
      </aside>

      <main ref="contentShellRef" class="content-shell az-scrollbar-hidden">
        <div class="content-inner">
          <router-view />
        </div>
      </main>
    </div>

    <footer class="footer-shell">
      <span>aiZhiKu Resource</span>
      <a href="https://github.com/ANnianExplorer" target="_blank">ANnianExplorer</a>
    </footer>
  </div>
</template>
<script setup lang="ts">
import { nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import GlobalHeader from '@/components/global/GlobalHeader.vue'
import GlobalSider from '@/components/global/GlobalSider.vue'

const route = useRoute()
const contentShellRef = ref<HTMLElement | null>(null)

watch(
  () => route.fullPath,
  async () => {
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
  margin: 14px auto 0;
  padding: 0 18px;
  border-radius: var(--az-radius-xl);
}

.layout-body {
  position: relative;
  z-index: 1;
  display: flex;
  gap: 20px;
  height: calc(100vh - 102px);
  width: min(1480px, calc(100% - 32px));
  margin: 16px auto 0;
}

.sider-shell {
  width: 228px;
  flex: 0 0 228px;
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
    top: 10px;
    width: calc(100% - 20px);
    height: auto;
    min-height: 64px;
    padding: 8px 12px;
  }

  .layout-body {
    width: calc(100% - 20px);
    height: calc(100vh - 92px);
  }

  .sider-shell {
    display: none;
  }

  .footer-shell {
    display: none;
  }
}

</style>
