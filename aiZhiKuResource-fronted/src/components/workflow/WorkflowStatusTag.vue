<template>
  <a-tag :color="WF_STATUS_COLOR_MAP[status] || 'default'">
    {{ WF_STATUS_MAP[status] || status }}
  </a-tag>
</template>

<script setup lang="ts">
import { WF_STATUS_COLOR_MAP, WF_STATUS_MAP } from '@/constants/workflow'

defineProps<{
  status: string
}>()
</script>
