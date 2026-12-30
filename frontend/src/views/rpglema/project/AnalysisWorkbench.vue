<template>
  <div>
    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-button v-if="canRun" type="primary" @click="openCreate">
        <Icon icon="ep:video-play" class="mr-5px" />新建分析
      </el-button>
      <el-button :loading="loading" @click="refreshTasks(true)">
        <Icon icon="ep:refresh" class="mr-5px" />刷新
      </el-button>
      <el-select v-model="query.taskStatus" clearable class="!w-150px" @change="search">
        <el-option v-for="item in statusOptions" :key="item.value" v-bind="item" />
      </el-select>
      <span class="text-13px text-gray-500"
        >模型和关系绑定工作台顶部所选任务；翻页不会更换结果来源。</span
      >
    </div>

    <el-alert
      v-if="pollingStopped"
      type="warning"
      :closable="false"
      title="连续 3 次刷新失败，自动轮询已停止；已保留最后一次成功结果。"
      class="mb-12px"
    >
      <template #default
        ><el-button link type="primary" @click="refreshTasks(true)">手动重试</el-button></template
      >
    </el-alert>

    <el-table
      v-loading="loading"
      :data="tasks"
      highlight-current-row
      row-key="id"
      :current-row-key="selectedTask?.id"
      @row-click="selectTask"
    >
      <el-table-column label="任务号" prop="taskNo" min-width="190" />
      <el-table-column label="任务名称" min-width="150" show-overflow-tooltip>
        <template #default="scope">{{ scope.row.taskName || '-' }}</template>
      </el-table-column>
      <el-table-column label="状态" width="105">
        <template #default="scope">
          <el-tag :type="statusMeta(scope.row.taskStatus).type">
            {{ statusMeta(scope.row.taskStatus).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="进度" width="150">
        <template #default="scope">
          <el-progress :percentage="scope.row.progress || 0" :stroke-width="8" />
        </template>
      </el-table-column>
      <el-table-column label="阶段" min-width="130">
        <template #default="scope">{{ scope.row.currentStage || '-' }}</template>
      </el-table-column>
      <el-table-column label="完整度" width="100">
        <template #default="scope">{{ displayNumber(scope.row.completenessScore) }}</template>
      </el-table-column>
      <el-table-column
        label="创建时间"
        prop="createTime"
        :formatter="dateFormatter"
        min-width="180"
      />
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click.stop="openLogs(scope.row)">日志</el-button>
          <el-button
            v-if="canRun && isTerminal(scope.row.taskStatus)"
            link
            type="primary"
            @click.stop="rerun(scope.row)"
          >
            重跑
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="query.pageSize"
      v-model:page="query.pageNo"
      :total="total"
      @pagination="refreshTasks(false)"
    />

    <el-card v-if="selectedTask" shadow="never" class="mt-12px">
      <template #header>
        <div class="flex items-center justify-between">
          <span>当前任务：{{ selectedTask.taskNo }}</span>
          <el-tag v-if="selectedTask.taskStatus === 'PARTIAL'" type="warning"
            >部分完成，结果可查看但不完整</el-tag
          >
        </div>
      </template>
      <el-descriptions :column="4" border>
        <el-descriptions-item label="文件总数">{{
          displayNumber(selectedTask.totalFileCount)
        }}</el-descriptions-item>
        <el-descriptions-item label="成功">{{
          displayNumber(selectedTask.successFileCount)
        }}</el-descriptions-item>
        <el-descriptions-item label="部分">{{
          displayNumber(selectedTask.partialFileCount)
        }}</el-descriptions-item>
        <el-descriptions-item label="失败">{{
          displayNumber(selectedTask.failedFileCount)
        }}</el-descriptions-item>
        <el-descriptions-item label="开始时间">{{
          formatNullableDate(selectedTask.startTime)
        }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{
          formatNullableDate(selectedTask.endTime)
        }}</el-descriptions-item>
        <el-descriptions-item label="耗时">{{
          formatDuration(selectedTask.durationMs)
        }}</el-descriptions-item>
        <el-descriptions-item label="上传批次"
          ><ReferenceText
            :row="selectedTask"
            field="uploadBatchId"
            :id="selectedTask.uploadBatchId"
        /></el-descriptions-item>
        <el-descriptions-item v-if="selectedTask.errorMessage" label="错误" :span="4">
          {{ safeText(selectedTask.errorMessage) }}
        </el-descriptions-item>
      </el-descriptions>
    </el-card>

    <Dialog v-model="createVisible" title="新建分析任务" width="560px">
      <el-form ref="createFormRef" :model="createData" :rules="createRules" label-width="100px">
        <el-form-item label="上传批次" prop="uploadBatchId">
          <el-select v-model="createData.uploadBatchId" class="w-100%" placeholder="选择成功批次">
            <el-option
              v-for="batch in successfulBatches"
              :key="batch.id"
              :label="`${batch.batchNo}（${batch.fileCount} 个文件）`"
              :value="batch.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="任务名称" prop="taskName">
          <el-input v-model="createData.taskName" maxlength="128" show-word-limit />
        </el-form-item>
      </el-form>
      <el-empty v-if="!successfulBatches.length" description="暂无可分析的成功上传批次" />
      <template #footer>
        <el-button
          type="primary"
          :loading="creating"
          :disabled="!successfulBatches.length"
          @click="createTask"
          >确定</el-button
        >
        <el-button @click="createVisible = false">取消</el-button>
      </template>
    </Dialog>

    <el-drawer
      v-model="logsVisible"
      title="分析日志"
      size="72%"
      destroy-on-close
      @closed="clearLogs"
    >
      <el-table v-loading="logsLoading" :data="logs" stripe>
        <el-table-column label="阶段" prop="stage" width="130" />
        <el-table-column label="级别" prop="logLevel" width="90" />
        <el-table-column label="源码文件" min-width="240" show-overflow-tooltip>
          <template #default="scope"
            ><ReferenceText
              :row="scope.row"
              field="sourceFileId"
              :id="scope.row.sourceFileId"
              :fallback="scope.row.sourceFileId ? undefined : '任务日志'"
          /></template>
        </el-table-column>
        <el-table-column label="行" width="75">
          <template #default="scope">{{ displayNumber(scope.row.lineNo) }}</template>
        </el-table-column>
        <el-table-column label="消息" min-width="220">
          <template #default="scope">{{ safeText(scope.row.message) || '-' }}</template>
        </el-table-column>
        <el-table-column label="详情" min-width="260" show-overflow-tooltip>
          <template #default="scope">{{ safeText(scope.row.detail) || '-' }}</template>
        </el-table-column>
        <el-table-column
          label="时间"
          prop="createTime"
          :formatter="dateFormatter"
          min-width="180"
        />
      </el-table>
      <Pagination
        v-model:limit="logQuery.pageSize"
        v-model:page="logQuery.pageNo"
        :total="logTotal"
        @pagination="loadLogs"
      />
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import ReferenceText from './ReferenceText.vue'
import type { FormInstance, FormRules } from 'element-plus'
import type { RpglemaId } from '@/api/rpglema/project'
import * as AnalysisApi from '@/api/rpglema/analysis'
import * as SourceApi from '@/api/rpglema/source'
import { dateFormatter, formatNullableDate } from '@/utils/formatTime'

defineOptions({ name: 'RpglemaAnalysisWorkbench' })

const props = defineProps<{
  projectId: RpglemaId
  latestTaskId?: RpglemaId
  selectedTaskId?: RpglemaId
  canRun: boolean
  active: boolean
}>()
const emit = defineEmits<{ taskChange: [task?: AnalysisApi.AnalysisTaskVO] }>()
const message = useMessage()
const statusOptions = [
  { label: '待处理', value: 'PENDING' },
  { label: '运行中', value: 'RUNNING' },
  { label: '成功', value: 'SUCCESS' },
  { label: '部分完成', value: 'PARTIAL' },
  { label: '失败', value: 'FAILED' }
]
const query = reactive<AnalysisApi.AnalysisTaskPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  taskStatus: ''
})
const tasks = ref<AnalysisApi.AnalysisTaskVO[]>([])
const total = ref(0)
const loading = ref(false)
const selectedTask = ref<AnalysisApi.AnalysisTaskVO>()
let requestGeneration = 0
let pollGeneration = 0
let pollTimer: ReturnType<typeof setTimeout> | undefined
let pollFailures = 0
const pollingStopped = ref(false)

const isActive = (status: AnalysisApi.AnalysisTaskStatus) => ['PENDING', 'RUNNING'].includes(status)
const isTerminal = (status: AnalysisApi.AnalysisTaskStatus) => !isActive(status)
const stopPolling = () => {
  pollGeneration++
  if (pollTimer) clearTimeout(pollTimer)
  pollTimer = undefined
}
const schedulePoll = () => {
  stopPolling()
  if (
    !props.active ||
    !selectedTask.value ||
    !isActive(selectedTask.value.taskStatus) ||
    pollingStopped.value
  )
    return
  const generation = pollGeneration
  pollTimer = setTimeout(async () => {
    if (generation !== pollGeneration || !selectedTask.value) return
    try {
      const task = await AnalysisApi.getAnalysisTask(props.projectId, selectedTask.value.id)
      if (generation !== pollGeneration) return
      pollFailures = 0
      selectedTask.value = task
      tasks.value = tasks.value.map((item) => (item.id === task.id ? task : item))
      emit('taskChange', task)
      schedulePoll()
    } catch {
      if (generation !== pollGeneration) return
      pollFailures++
      if (pollFailures >= 3) pollingStopped.value = true
      else schedulePoll()
    }
  }, 2000)
}
const setSelectedTask = (task?: AnalysisApi.AnalysisTaskVO) => {
  stopPolling()
  selectedTask.value = task
  emit('taskChange', task)
  schedulePoll()
}
const selectTask = (task: AnalysisApi.AnalysisTaskVO) => {
  if (task.id === selectedTask.value?.id) return
  setSelectedTask(task)
}

const refreshTasks = async (resumePolling: boolean) => {
  const generation = ++requestGeneration
  stopPolling()
  if (resumePolling) {
    pollFailures = 0
    pollingStopped.value = false
  }
  loading.value = true
  try {
    const data = await AnalysisApi.getAnalysisTaskPage(props.projectId, query)
    if (generation !== requestGeneration) return
    tasks.value = data.list
    total.value = data.total
    const task = data.list.find((item) => item.id === props.selectedTaskId)
    if (generation !== requestGeneration) return
    if (task) setSelectedTask(task)
    else schedulePoll()
  } finally {
    if (generation === requestGeneration) loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  setSelectedTask(undefined)
  refreshTasks(true)
}

const createVisible = ref(false)
const creating = ref(false)
const successfulBatches = ref<SourceApi.UploadBatchVO[]>([])
const createFormRef = ref<FormInstance>()
const createData = reactive<AnalysisApi.AnalysisTaskCreateReqVO>({
  uploadBatchId: '',
  taskName: ''
})
const createRules = reactive<FormRules>({
  uploadBatchId: [{ required: true, message: '请选择上传批次' }]
})
const openCreate = async () => {
  Object.assign(createData, { uploadBatchId: '', taskName: '' })
  successfulBatches.value = (await SourceApi.getUploadBatches(props.projectId)).filter(
    (batch) => batch.uploadStatus === 'SUCCESS'
  )
  const versions = await SourceApi.getSourceVersions(props.projectId)
  const published = versions.filter((v) => v.versionStatus === 'PUBLISHED')
  if (published.length) {
    successfulBatches.value = successfulBatches.value
      .filter((batch) => published.some((v) => v.analysisBatchId === batch.id))
      .map((batch) => ({
        ...batch,
        batchNo: published.find((v) => v.analysisBatchId === batch.id)!.versionName
      }))
  }
  createVisible.value = true
}
const createTask = async () => {
  await createFormRef.value?.validate()
  creating.value = true
  try {
    const taskId = await AnalysisApi.createAnalysisTask(props.projectId, {
      uploadBatchId: createData.uploadBatchId,
      taskName: createData.taskName?.trim() || undefined
    })
    createVisible.value = false
    query.pageNo = 1
    await refreshTasks(true)
    const created = await AnalysisApi.getAnalysisTask(props.projectId, taskId)
    setSelectedTask(created)
    message.success('分析任务已创建')
  } finally {
    creating.value = false
  }
}
const rerun = async (task: AnalysisApi.AnalysisTaskVO) => {
  try {
    await message.confirm(`确认基于任务“${task.taskNo}”创建新的重跑任务吗？`)
    const taskId = await AnalysisApi.rerunAnalysisTask(props.projectId, task.id)
    query.pageNo = 1
    await refreshTasks(true)
    setSelectedTask(await AnalysisApi.getAnalysisTask(props.projectId, taskId))
    message.success('重跑任务已创建')
  } catch {}
}

const logsVisible = ref(false)
const logsLoading = ref(false)
const logTaskId = ref<RpglemaId>()
const logs = ref<AnalysisApi.AnalysisTaskLogVO[]>([])
const logTotal = ref(0)
const logQuery = reactive<PageParam>({ pageNo: 1, pageSize: 20 })
const loadLogs = async () => {
  if (!logTaskId.value) return
  logsLoading.value = true
  try {
    const data = await AnalysisApi.getAnalysisTaskLogs(props.projectId, logTaskId.value, logQuery)
    logs.value = data.list
    logTotal.value = data.total
  } finally {
    logsLoading.value = false
  }
}
const openLogs = (task: AnalysisApi.AnalysisTaskVO) => {
  logTaskId.value = task.id
  logQuery.pageNo = 1
  logsVisible.value = true
  loadLogs()
}
const clearLogs = () => {
  logTaskId.value = undefined
  logs.value = []
  logTotal.value = 0
}

const statusMeta = (status: AnalysisApi.AnalysisTaskStatus) => {
  const values = {
    PENDING: { label: '待处理', type: 'info' as const },
    RUNNING: { label: '运行中', type: 'warning' as const },
    SUCCESS: { label: '成功', type: 'success' as const },
    PARTIAL: { label: '部分完成', type: 'warning' as const },
    FAILED: { label: '失败', type: 'danger' as const }
  }
  return values[status]
}
const displayNumber = (value?: number) => value ?? '-'
const formatDuration = (value?: number) => (value === undefined ? '-' : `${value} ms`)
const safeText = (value?: string) => value?.replace(/[<>]/g, '') || ''

let selectionGeneration = 0
watch(
  () => [props.projectId, props.selectedTaskId],
  async () => {
    const generation = ++selectionGeneration
    stopPolling()
    if (!props.selectedTaskId) {
      setSelectedTask(undefined)
      return
    }
    if (selectedTask.value?.id === props.selectedTaskId) {
      schedulePoll()
      return
    }
    selectedTask.value = undefined
    try {
      const task = await AnalysisApi.getAnalysisTask(props.projectId, props.selectedTaskId)
      if (generation === selectionGeneration) setSelectedTask(task)
    } catch {
      /* The parent keeps the selected task and provides an explicit retry. */
    }
  },
  { immediate: true }
)
watch(
  () => props.projectId,
  () => {
    requestGeneration++
    stopPolling()
    Object.assign(query, { pageNo: 1, taskStatus: '' })
    tasks.value = []
    total.value = 0
    refreshTasks(true)
  },
  { immediate: true }
)
watch(
  () => props.active,
  (active) => (active ? refreshTasks(false) : stopPolling())
)
onBeforeUnmount(() => {
  requestGeneration++
  selectionGeneration++
  stopPolling()
  emit('taskChange', undefined)
})
</script>
