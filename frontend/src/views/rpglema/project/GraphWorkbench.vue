<template>
  <div v-loading="loading">
    <el-alert v-if="!taskId" type="info" :closable="false" title="请先选择一个分析任务。" />
    <template v-else>
      <el-form inline class="mb-12px"><el-form-item label="图类型"><el-select v-model="query.graphType" class="!w-150px"><el-option label="系统全图" value="SYSTEM" /><el-option label="调用图" value="CALL" /><el-option label="数据访问图" value="DATA_ACCESS" /><el-option label="数据库文件图" value="DB_FILE" /><el-option label="字段血缘图" value="FIELD_LINEAGE" /></el-select></el-form-item>
        <el-form-item label="方向"><el-select v-model="query.direction" class="!w-120px"><el-option label="双向" value="BOTH" /><el-option label="正向" value="FORWARD" /><el-option label="反向" value="REVERSE" /></el-select></el-form-item>
        <el-form-item label="根节点类型"><el-select v-model="query.rootType" clearable class="!w-140px"><el-option label="程序" value="PROGRAM" /><el-option label="数据库文件" value="DB_FILE" /><el-option label="字段" value="FIELD" /></el-select></el-form-item>
        <el-form-item v-if="query.rootType" label="根节点"><ObjectReferenceSelect v-model="query.rootId" :project-id="projectId" :task-id="taskId" :kind="query.rootType" class="!w-300px" /></el-form-item><el-form-item label="深度"><el-input-number v-model="query.depth" :min="1" :max="10" /></el-form-item>
        <el-form-item label="节点上限"><el-input-number v-model="query.nodeLimit" :min="1" :max="1000" /></el-form-item><el-form-item><el-button type="primary" @click="load">查询图谱</el-button></el-form-item></el-form>
      <el-alert v-if="result?.truncated" type="warning" :closable="false" title="结果达到节点上限，已截断；请指定根节点缩小范围。" class="mb-12px" />
      <el-row :gutter="12"><el-col :span="10"><el-card shadow="never"><template #header>节点（{{ result?.nodes.length || 0 }}）</template><el-table :data="result?.nodes || []" max-height="560"><el-table-column label="类型" prop="type" width="110" /><el-table-column label="名称" min-width="180"><template #default="{ row }"><span :title="`内部 ID：${row.objectId || row.key}`">{{ row.name }}</span></template></el-table-column><el-table-column label="子类型" prop="subtype" width="100" /></el-table></el-card></el-col>
        <el-col :span="14"><el-card shadow="never"><template #header>关系（{{ result?.edges.length || 0 }}）</template><el-table :data="result?.edges || []" max-height="560"><el-table-column label="来源" min-width="180"><template #default="{ row }"><span :title="row.source">{{ nodeName(row.source) }}</span></template></el-table-column><el-table-column label="关系" prop="type" width="130" /><el-table-column label="目标" min-width="180"><template #default="{ row }"><span :title="row.target">{{ nodeName(row.target) }}</span></template></el-table-column><el-table-column label="事实" prop="label" min-width="120" /></el-table></el-card></el-col></el-row>
    </template>
  </div>
</template>
<script setup lang="ts">
import ObjectReferenceSelect from './ObjectReferenceSelect.vue'
import * as GraphApi from '@/api/rpglema/graph'
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{ projectId: RpglemaId; taskId?: RpglemaId; active: boolean }>()
const loading = ref(false), result = ref<GraphApi.GraphResult>()
const query = reactive({ graphType: 'SYSTEM', direction: 'BOTH', rootType: '', rootId: '', depth: 3, nodeLimit: 300 })
const nodeNames = computed(() => new Map(result.value?.nodes.map(i => [i.key, i.name]) || []))
const nodeName = (key: string) => nodeNames.value.get(key) || '节点未载入'
watch(() => query.rootType, () => { query.rootId = '' })
const load = async () => { if (!props.active || !props.taskId) return; loading.value = true; try { result.value = await GraphApi.getGraph(props.projectId, { taskId: props.taskId, graphType: query.graphType, direction: query.direction, rootType: query.rootType || undefined, rootId: query.rootId || undefined, depth: query.depth, nodeLimit: query.nodeLimit }) } finally { loading.value = false } }
watch(() => [props.active, props.taskId], load, { immediate: true })
</script>
