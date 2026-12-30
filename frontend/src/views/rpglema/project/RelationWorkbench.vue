<template>
  <div>
    <el-alert v-if="!taskId" title="请先在分析任务中选择一个任务。" type="info" :closable="false" />
    <el-alert
      v-else-if="!usable"
      title="仅成功或部分完成的任务可以分析关系。"
      type="warning"
      :closable="false"
    />
    <DependencyWorkbench
      v-else
      :project-id="projectId"
      :project-name="projectName"
      :task-id="taskId"
      :task-name="taskName"
      :active="active"
      :seed="seed"
    />
  </div>
</template>
<script setup lang="ts">
import DependencyWorkbench from './DependencyWorkbench.vue'
import type { RpglemaId } from '@/api/rpglema/project'
import type { DependencySeed } from '@/api/rpglema/dependency'
import type { AnalysisTaskStatus } from '@/api/rpglema/analysis'
const props = defineProps<{
  projectId: RpglemaId
  projectName?: string
  taskId?: RpglemaId
  taskName?: string
  taskStatus?: AnalysisTaskStatus
  active: boolean
  seed?: DependencySeed
}>()
const usable = computed(() => props.taskStatus === 'SUCCESS' || props.taskStatus === 'PARTIAL')
</script>
