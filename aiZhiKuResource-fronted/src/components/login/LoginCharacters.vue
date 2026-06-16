<template>
  <!--
    缩放包装：PeekFreeChars 固定输出 550×400 的容器。
    这里用 transform: scale 缩小至适配左侧面板宽度，
    同时将 overflow: hidden 的外层裁剪到缩放后的视觉高度。
  -->
  <div class="chars-outer">
    <div class="chars-scaled">
      <PeekFreeChars
        :is-typing="isTyping"
        :show-password="showPassword"
        :password-length="passwordLength"
        :is-password-guard-mode="passwordFocused"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import PeekFreeChars from './PeekFreeChars.vue'

defineProps<{
  /** 密码框聚焦时角色集体看向左上（防偷看模式） */
  passwordFocused: boolean
  /** 正在输入账号（角色互相对视） */
  isTyping?: boolean
  /** 密码是否处于明文可见状态 */
  showPassword?: boolean
  /** 密码当前长度（用于触发窥视/遮挡动画） */
  passwordLength?: number
}>()
</script>

<style scoped>
/* 原始尺寸 550 × 400，缩放系数 0.62，视觉尺寸约 341 × 248 */
.chars-outer {
  width: 100%;
  /* 与 scale 后的视觉高度保持一致，避免多余留白 */
  height: 368px;
  overflow: hidden;
  position: relative;
  display: flex;
  justify-content: center;
  align-items: flex-end;
}

.chars-scaled {
  /* 绝对定位，底部对齐，水平居中 */
  position: absolute;
  bottom: 0;
  left: 50%;
  width: 550px;
  height: 500px;
  /* 先居中再缩放，transform-origin 底部中心保证角色"站"在底部 */
  transform: translateX(-50%) scaleX(0.62) scaleY(0.62);
  transform-origin: bottom center;
}
</style>
