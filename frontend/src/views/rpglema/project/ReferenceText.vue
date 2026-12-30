<template>
  <span :title="id ? `内部 ID：${id}` : undefined">{{ label }}</span>
</template>
<script setup lang="ts">
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{
  row: { referenceNames?: Record<string, string> }
  field: string
  id?: RpglemaId
  fallback?: string
}>()
const label = computed(() => props.row.referenceNames?.[props.field] || props.fallback || (props.id ? '名称不可用' : '未关联'))
</script>
