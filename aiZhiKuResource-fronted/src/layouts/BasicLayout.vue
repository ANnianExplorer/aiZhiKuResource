<template>
  <div id="basicLayout">
    <a-layout style="height: 100vh">
      <a-layout-header class="header">
        <GlobalHeader />
      </a-layout-header>
      <a-layout>
        <GlobalSider class="sider" />
        <a-layout-content class="content">
          <router-view />
        </a-layout-content>
      </a-layout>
      <a-layout-footer class="footer">
        <a href="https://github.com/ANnianExplorer" target="_blank">
          程序员👩‍💻杨念
        </a>
      </a-layout-footer>
    </a-layout>
  </div>
</template>
<script setup lang="ts">
import GlobalHeader from "@/components/global/GlobalHeader.vue";
import GlobalSider from '@/components/global/GlobalSider.vue'
</script>
<style scoped>
#basicLayout {
}
#basicLayout .header {
  padding-inline: 20px;
  margin-bottom: 1px;
  color: unset;
  background: white;
}
#basicLayout .content {
  background: linear-gradient(to right, #fefefe, #fff);
  margin-bottom: 28px;
  padding: 20px;
  /* 修复全局滚动：使得 content 区块占满剩余的高度，并在内部独立滚动 */
  flex: 1;
  overflow-y: auto;
  /* 隐藏滚动条但保留滚动功能 */
  scrollbar-width: none; /* Firefox */
  -ms-overflow-style: none; /* IE and Edge */
}

/* Chrome, Safari, Opera 隐藏滚动条 */
#basicLayout .content::-webkit-scrollbar {
  display: none;
}

#basicLayout .footer {
  background: #efefef;
  padding: 16px;
  /* 移除粘性或者固定定位，直接跟随在内容流之后 */
  position: static;
  text-align: center;
}

#basicLayout .sider {
  background: #fff;
  padding-top: 20px;
  border-right: 0.5px solid #eee;
}

</style>
