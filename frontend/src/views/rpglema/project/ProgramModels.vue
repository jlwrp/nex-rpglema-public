<template>
  <div>
    <el-alert
      v-if="!taskId"
      type="info"
      :closable="false"
      title="请先在“分析任务”中明确选择一个任务。"
    />
    <el-alert
      v-else-if="!usable"
      type="warning"
      :closable="false"
      title="仅成功或部分完成的任务可以查看程序模型。"
    />
    <template v-else>
      <div v-show="!detail" ref="listElement">
        <el-alert
          v-if="taskStatus === 'PARTIAL'"
          type="warning"
          :closable="false"
          title="当前任务部分完成，以下结果可用但可能不完整。"
          class="mb-12px"
        />
        <el-form :model="query" inline class="mb-8px">
          <el-form-item label="关键词">
            <el-input v-model="query.keyword" clearable @keyup.enter="search" />
          </el-form-item>
          <el-form-item label="程序类型">
            <el-input v-model="query.programType" clearable @keyup.enter="search" />
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="search"
              ><Icon icon="ep:search" class="mr-5px" />查询</el-button
            >
            <el-button @click="resetSearch">重置</el-button>
          </el-form-item>
        </el-form>
        <el-table v-loading="loading" :data="models" stripe @row-dblclick="openDetail">
          <el-table-column label="程序名" min-width="170"
            ><template #default="{ row }"
              ><el-button link type="primary" @click="openDetail(row)">{{
                row.programName
              }}</el-button></template
            ></el-table-column
          >
          <el-table-column label="类型" width="110">
            <template #default="scope">{{ scope.row.programType || '-' }}</template>
          </el-table-column>
          <el-table-column label="能力" width="140"
            ><template #default="scope">{{
              scope.row.analysisScope === 'IDENTIFICATION_ONLY' ? '仅识别' : '静态分析'
            }}</template></el-table-column
          >
          <el-table-column label="行数" width="85"
            ><template #default="scope">{{ value(scope.row.lineCount) }}</template></el-table-column
          >
          <el-table-column label="过程" width="85"
            ><template #default="scope">{{
              value(scope.row.procedureCount)
            }}</template></el-table-column
          >
          <el-table-column label="COPY" width="85"
            ><template #default="scope">{{
              value(scope.row.copyReferenceCount)
            }}</template></el-table-column
          >
          <el-table-column label="调用" width="85"
            ><template #default="scope">{{
              value(scope.row.outboundCallCount)
            }}</template></el-table-column
          >
          <el-table-column label="文件访问" width="100"
            ><template #default="scope">{{
              value(scope.row.fileAccessCount)
            }}</template></el-table-column
          >
          <el-table-column label="SQL" width="75"
            ><template #default="scope">{{
              value(scope.row.sqlAccessCount)
            }}</template></el-table-column
          >
          <el-table-column label="投影状态" width="115"
            ><template #default="scope">{{
              scope.row.projectionStatus || '-'
            }}</template></el-table-column
          >
          <el-table-column label="操作" width="170" fixed="right">
            <template #default="scope">
              <el-button link type="primary" @click="openDetail(scope.row)">程序全览</el-button>
              <el-button v-if="canViewSource" link type="primary" @click="openSource(scope.row)">
                查看代码
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <Pagination
          v-model:limit="query.pageSize"
          v-model:page="query.pageNo"
          :total="total"
          @pagination="loadModels"
        />
      </div>
    </template>

    <ProgramWorkbench
      v-if="detail && taskId"
      :key="`${projectId}:${taskId}:${detail.id}`"
      :project-id="projectId"
      :task-id="taskId"
      :task-status="taskStatus"
      :task-name="taskName"
      :initial-program="detail"
      :can-view-source="canViewSource"
      :initial-source="initialSource"
      @close="closeDetail"
      @explore="emit('explore', $event)"
    />
  </div>
</template>

<script setup lang="ts">
import ProgramWorkbench from './ProgramWorkbench.vue'
import type { RpglemaId } from '@/api/rpglema/project'
import type { AnalysisTaskStatus } from '@/api/rpglema/analysis'
import * as ModelApi from '@/api/rpglema/model'

defineOptions({ name: 'RpglemaProgramModels' })
const emit = defineEmits<{ explore: [seed: import('@/api/rpglema/dependency').DependencySeed] }>()
const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskName?: string
  taskStatus?: AnalysisTaskStatus
  active: boolean
  canViewSource: boolean
}>()
const usable = computed(() => props.taskStatus === 'SUCCESS' || props.taskStatus === 'PARTIAL')
const loading = ref(false)
const models = ref<ModelApi.ProgramModelVO[]>([])
const total = ref(0)
const query = reactive<Omit<ModelApi.ProgramModelPageReqVO, 'taskId'> & { taskId?: RpglemaId }>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  programType: ''
})
let generation = 0

const clearResults = () => {
  generation++
  models.value = []
  total.value = 0
  clearDetail()
}
const loadModels = async () => {
  if (!props.active || !props.taskId || !usable.value) return
  const current = ++generation
  loading.value = true
  try {
    const data = await ModelApi.getProgramPage(props.projectId, { ...query, taskId: props.taskId })
    if (current !== generation) return
    models.value = data.list
    total.value = data.total
  } finally {
    if (current === generation) loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  loadModels()
}
const resetSearch = () => {
  Object.assign(query, { pageNo: 1, keyword: '', programType: '' })
  loadModels()
}

const detail = ref<ModelApi.ProgramModelVO>()
const initialSource = ref(false)
let listScroll = 0
const listElement = ref<HTMLElement>()
let listTrigger: HTMLElement | undefined
const rememberList = () => {
  listScroll =
    listElement.value?.closest('[data-workspace-scroll], .el-drawer__body')?.scrollTop || 0
  listTrigger = document.activeElement instanceof HTMLElement ? document.activeElement : undefined
}
const clearDetail = () => {
  detail.value = undefined
}
const openDetail = (row: ModelApi.ProgramModelVO) => {
  rememberList()
  initialSource.value = false
  detail.value = row
}
const openSource = (row: ModelApi.ProgramModelVO) => {
  rememberList()
  initialSource.value = true
  detail.value = row
}
const closeDetail = async () => {
  clearDetail()
  await nextTick()
  listElement.value
    ?.closest('[data-workspace-scroll], .el-drawer__body')
    ?.scrollTo({ top: listScroll })
  listTrigger?.focus()
}
const value = (input?: number) => input ?? '-'

watch(
  () => [props.projectId, props.taskId, props.taskStatus],
  () => {
    clearResults()
    Object.assign(query, { pageNo: 1, keyword: '', programType: '' })
    loadModels()
  },
  { immediate: true }
)
watch(
  () => props.active,
  (active) => {
    if (active && !models.value.length) loadModels()
  }
)
onBeforeUnmount(() => {
  clearResults()
})
</script>
