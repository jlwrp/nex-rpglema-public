<template>
  <el-card class="mb-12px" shadow="never">
    <template #header>源码版本：维护文件 → 核对差异 → 发布 → 创建分析任务</template>
    <p v-if="currentVersion"
      >当前已发布：{{ currentVersion.versionName }} ·
      {{ currentVersion.fileCount }} 个文件。发布新版本不会改变历史任务的输入。</p
    >
    <p v-if="!rows.some((row) => row.currentVersion)" class="text-13px text-gray-500"
      >当前源码尚未保存为版本，请导入、核对差异并发布首个版本。</p
    >
    <el-form v-if="canUpload" inline>
      <el-form-item label="导入用途"
        ><el-select v-model="mode" style="width: 210px"
          ><el-option label="补充或更新，保留其他文件" value="MERGE" /><el-option
            label="完整归档，以本次文件为准"
            value="REPLACE" /></el-select
      ></el-form-item>
      <el-form-item label="单文件目标目录"
        ><el-input v-model="directory" placeholder="如 cis/QRPGLESRC"
      /></el-form-item>
      <el-button :loading="busy" @click="single?.click()">补充 / 替换文件</el-button>
      <el-button :loading="busy" @click="folder?.click()">导入目录</el-button>
      <el-button :loading="busy" @click="zip?.click()">导入 ZIP</el-button>
      <input
        ref="single"
        type="file"
        multiple
        hidden
        @change="prepareImport($event, false, false)"
      />
      <input
        ref="folder"
        type="file"
        multiple
        webkitdirectory
        hidden
        @change="prepareImport($event, true, false)"
      />
      <input
        ref="zip"
        type="file"
        accept=".zip"
        hidden
        @change="prepareImport($event, false, true)"
      />
    </el-form>
    <el-card v-if="pendingImport" class="mb-12px" shadow="never" aria-label="待导入文件确认">
      <p
        >待导入{{ pendingImport.isZip ? '归档' : pendingImport.isDirectory ? '目录' : '文件' }}：{{
          pendingImport.files.length
        }}
        个选择项 · {{ pendingImport.files.reduce((sum, file) => sum + file.size, 0) }} 字节</p
      >
      <p
        v-for="file in pendingImport.files.slice(0, 10)"
        :key="file.webkitRelativePath || file.name"
        >{{ file.webkitRelativePath || file.name }} · {{ file.size }} 字节</p
      >
      <p v-if="pendingImport.files.length > 10"
        >另有 {{ pendingImport.files.length - 10 }} 个文件。</p
      >
      <p>请核对文件名称与大小。开始导入后生成差异草稿，发布仍需查看差异并确认。</p>
      <el-button type="primary" :disabled="busy" @click="confirmImport">开始导入</el-button>
      <el-button :disabled="busy" @click="pendingImport = undefined">取消本次选择</el-button>
    </el-card>
    <el-alert
      v-if="operationHint"
      type="warning"
      :closable="false"
      :title="operationHint"
      class="mb-12px"
    />
    <el-alert
      v-if="loadError"
      type="error"
      :closable="false"
      title="版本记录加载失败；已保留最后一次结果，可刷新重试。"
      class="mb-12px"
    />
    <el-alert
      v-if="busy"
      :title="
        creatingTaskId
          ? '正在创建分析任务，请等待结果。'
          : publishing
            ? '正在发布完整版本，请等待结果。'
            : '正在保存源码并计算差异，请等待；完成后可在版本列表继续发布。'
      "
      :closable="false"
    />
    <el-button class="mb-8px" :loading="loading" @click="load">查询版本与导入状态</el-button>
    <el-button v-if="jobs.length > 5" class="mb-8px" @click="allJobs = !allJobs">{{
      allJobs ? '收起导入记录' : '查看全部返回的导入记录'
    }}</el-button>
    <el-table
      v-if="jobs.length"
      :data="allJobs ? jobs : jobs.slice(0, 5)"
      size="small"
      class="mb-8px"
    >
      <el-table-column label="最近导入"
        ><template #default="{ row }"
          >{{ row.versionName || '源码导入'
          }}<small class="block">处理记录 {{ row.id }}</small></template
        ></el-table-column
      >
      <el-table-column label="处理状态"
        ><template #default="{ row }">{{
          jobLabels[row.jobStatus] || row.jobStatus
        }}</template></el-table-column
      >
      <el-table-column label="关联结果"
        ><template #default="{ row }"
          ><el-button
            v-if="rows.some((version) => version.id === row.versionId)"
            link
            @click="preview = rows.find((version) => version.id === row.versionId)"
            >查看对应版本</el-button
          ><span v-else>尚无可核对版本，请继续查询原记录</span></template
        ></el-table-column
      >
    </el-table>
    <el-table :data="rows">
      <el-table-column prop="versionName" label="版本号" min-width="220" /><el-table-column
        label="变更摘要"
        min-width="200"
        ><template #default="{ row }">{{ summary(row) }}</template></el-table-column
      ><el-table-column prop="fileCount" label="完整文件数" width="110" />
      <el-table-column label="状态"
        ><template #default="{ row }">{{
          row.versionStatus === 'PUBLISHED'
            ? row.currentVersion
              ? '当前版本，可分析'
              : '历史版本，可分析'
            : '待确认差异'
        }}</template></el-table-column
      >
      <el-table-column label="操作" width="290"
        ><template #default="{ row }">
          <el-button link @click="preview = row">查看差异</el-button>
          <el-button
            v-if="canUpload && row.versionStatus === 'DRAFT'"
            link
            :loading="publishing === row.id"
            :disabled="busy || !canPublish(row)"
            @click="publish(row)"
            >确认并发布</el-button
          >
          <el-button
            v-if="canRun && row.versionStatus === 'PUBLISHED'"
            link
            :disabled="busy"
            @click="analyze(row)"
            >创建分析任务</el-button
          >
        </template></el-table-column
      >
    </el-table>
    <el-dialog v-model="previewVisible" title="导入差异" width="min(900px, 94vw)">
      <p
        >版本：{{ preview?.versionName }} ·
        {{ preview?.importMode === 'REPLACE' ? '完整归档' : '补充或更新' }}</p
      >
      <el-alert
        v-if="preview && stalePreview(preview)"
        type="warning"
        :closable="false"
        title="草稿基准已过期。请查看当前版本，重新准备导入并核对新差异；不能直接发布旧差异。"
        class="mb-12px"
      />
      <p
        >{{
          preview?.importMode === 'REPLACE'
            ? '本次未提供的文件将在新版本中移除，历史版本保留。'
            : '本次未提供的文件继续保留，不计作移除。'
        }}按完整相对路径匹配，请确认目录前缀一致。</p
      >
      <p
        >新增 {{ counts.ADDED }} · 修改 {{ counts.MODIFIED }} · 相同 {{ counts.SAME }} ·
        {{ preview?.importMode === 'REPLACE' ? '将移除' : '保留未提供' }}
        {{ counts.NOT_PROVIDED }}</p
      >
      <template #footer
        ><el-button @click="previewVisible = false">关闭，保留记录</el-button
        ><el-button
          v-if="preview?.versionStatus === 'DRAFT' && canUpload"
          type="primary"
          :disabled="busy || !canPublish(preview)"
          @click="publish(preview)"
          >确认差异并发布</el-button
        ></template
      >
      <el-select
        v-model="changeFilter"
        class="mb-8px"
        style="width: 180px"
        aria-label="筛选变化类型"
      >
        <el-option label="全部变化" value="ALL" /><el-option
          v-for="(label, key) in labels"
          :key="key"
          :label="label"
          :value="key"
        />
      </el-select>
      <el-table :data="filteredChanges" max-height="450"
        ><el-table-column prop="path" label="相对路径" /><el-table-column label="变化"
          ><template #default="{ row }">{{ labels[row.change] }}</template></el-table-column
        ></el-table
      >
    </el-dialog>
  </el-card>
</template>
<script setup lang="ts">
import request from '@/config/axios'
import type { RpglemaId } from '@/api/rpglema/project'
import { createAnalysisTask } from '@/api/rpglema/analysis'
interface Version {
  id: RpglemaId
  versionName: string
  fileCount: number
  versionStatus: string
  currentVersion?: boolean
  previewJson: string
  importMode: string
  analysisBatchId: RpglemaId
  baseVersionId?: RpglemaId
}
interface ImportJob {
  id: RpglemaId
  versionName: string
  jobStatus: string
  versionId?: RpglemaId
}
const props = defineProps<{ projectId: RpglemaId; canUpload: boolean; canRun: boolean }>()
const emit = defineEmits<{
  published: []
  taskCreated: [taskId: RpglemaId, projectId: RpglemaId]
}>()
const rows = ref<Version[]>([]),
  mode = ref('MERGE'),
  directory = ref(''),
  busy = ref(false)
const publishing = ref<RpglemaId>()
const creatingTaskId = ref<RpglemaId>()
const loading = ref(false),
  loadError = ref(false),
  allJobs = ref(false),
  operationHint = ref('')
const currentVersion = computed(() => rows.value.find((row) => row.currentVersion))
const stalePreview = (row: Version) =>
  row.versionStatus === 'DRAFT' && (row.baseVersionId || undefined) !== currentVersion.value?.id
const canPublish = (row: Version) =>
  props.canUpload &&
  row.versionStatus === 'DRAFT' &&
  reviewedVersion.value === row.id &&
  !stalePreview(row) &&
  !loadError.value
const single = ref<HTMLInputElement>(),
  folder = ref<HTMLInputElement>(),
  zip = ref<HTMLInputElement>()
const preview = ref<Version>()
const reviewedVersion = ref<RpglemaId>()
watch(preview, (value) => {
  if (value?.versionStatus === 'DRAFT') reviewedVersion.value = value.id
})
const previewVisible = computed({
  get: () => !!preview.value,
  set: (value: boolean) => {
    if (!value) preview.value = undefined
  }
})
const changes = computed(
  () => JSON.parse(preview.value?.previewJson || '[]') as Array<{ path: string; change: string }>
)
const labels: Record<string, string> = {
  ADDED: '新增',
  MODIFIED: '修改',
  SAME: '相同',
  NOT_PROVIDED: '本次未提供'
}
const changeFilter = ref('ALL')
const filteredChanges = computed(() =>
  changeFilter.value === 'ALL'
    ? changes.value
    : changes.value.filter((item) => item.change === changeFilter.value)
)
const counts = computed(() =>
  Object.fromEntries(
    Object.keys(labels).map((key) => [
      key,
      changes.value.filter((item) => item.change === key).length
    ])
  )
)
watch(preview, () => {
  changeFilter.value = 'ALL'
})
const summary = (row: Version) => {
  const items = JSON.parse(row.previewJson || '[]') as Array<{ change: string }>
  const count = (kind: string) => items.filter((item) => item.change === kind).length
  const parts = [`新增 ${count('ADDED')}`, `修改 ${count('MODIFIED')}`]
  if (row.importMode === 'REPLACE') parts.push(`移除 ${count('NOT_PROVIDED')}`)
  return parts.join(' · ')
}
const jobLabels: Record<string, string> = {
  WAITING: '等待上传',
  PROCESSING: '正在处理',
  SUCCESS: '已完成',
  FAILED: '处理失败',
  UNKNOWN: '结果待核对：请查看版本列表，避免重复上传'
}
const jobs = ref<ImportJob[]>([])
const message = useMessage(),
  base = () => `/rpglema/projects/${props.projectId}/source-versions`
let loadGeneration = 0
let alive = true
const load = async () => {
  const generation = ++loadGeneration
  loading.value = true
  try {
    const [result, jobResult] = await Promise.all([
      request.get<Version[]>({ url: base() }),
      request.get<ImportJob[]>({ url: `${base()}/jobs` })
    ])
    if (generation === loadGeneration) {
      rows.value = result
      jobs.value = jobResult
      loadError.value = false
      if (preview.value) preview.value = result.find((row) => row.id === preview.value?.id)
    }
  } catch {
    if (generation === loadGeneration) loadError.value = true
  } finally {
    if (generation === loadGeneration) loading.value = false
  }
}
const pendingImport = ref<{ files: File[]; isDirectory: boolean; isZip: boolean }>()
const prepareImport = (event: Event, isDirectory: boolean, isZip: boolean) => {
  const input = event.target as HTMLInputElement
  if (!alive || busy.value || !props.canUpload || !input.files?.length) return
  pendingImport.value = { files: Array.from(input.files), isDirectory, isZip }
  input.value = ''
}
const confirmImport = async () => {
  const selection = pendingImport.value
  if (!selection || !alive || busy.value || !props.canUpload) return
  pendingImport.value = undefined
  // Copy the selected File objects before clearing the picker, so a later picker
  // event cannot silently replace the reviewed input while a request is queued.
  await importFiles(
    { target: { files: selection.files, value: '' } } as unknown as Event,
    selection.isDirectory,
    selection.isZip
  )
}
const importFiles = async (event: Event, isDirectory: boolean, isZip: boolean) => {
  const input = event.target as HTMLInputElement,
    selected = Array.from(input.files || [])
  if (!alive || !selected.length || busy.value || !props.canUpload) return
  operationHint.value = ''
  const importMode = mode.value,
    importBase = base()
  const data = new FormData()
  data.append('mode', importMode)
  if (isZip) data.append('archive', selected[0])
  else
    selected.forEach((file) => {
      data.append('files', file)
      data.append(
        'relativePaths',
        isDirectory
          ? file.webkitRelativePath
          : directory.value.replace(/\/$/, '')
            ? `${directory.value.replace(/\/$/, '')}/${file.name}`
            : file.name
      )
    })
  busy.value = true
  try {
    const jobId = await request.post<RpglemaId>({
      url: `${importBase}/jobs`,
      params: { mode: importMode }
    })
    if (!alive || importBase !== base()) return
    data.append('jobId', String(jobId))
    const id = await request.post<RpglemaId>({
      url: `${importBase}/import`,
      data,
      headersType: 'multipart/form-data',
      timeout: 300000
    })
    if (!alive || importBase !== base()) return
    await load()
    if (importBase !== base() || loadError.value) {
      operationHint.value = '导入请求已返回，请查询原导入记录与版本确认结果，勿重复上传。'
      return
    }
    const result = rows.value.find((row) => row.id === id)
    if (result?.versionStatus === 'PUBLISHED') {
      message.info('导入内容与当前版本一致，无需发布')
    } else {
      preview.value = result
      message.success('已保存，核对差异后发布')
    }
  } catch {
    if (alive && importBase === base()) {
      operationHint.value =
        '导入请求未取得确定结果。请先查询原导入记录和关联版本，核对前勿重复上传。'
      await load()
    }
  } finally {
    busy.value = false
    input.value = ''
  }
}
const publish = async (row: Version) => {
  if (!alive || busy.value || !canPublish(row)) return
  const publishBase = base()
  let submitted = false
  busy.value = true
  publishing.value = row.id
  try {
    await message.confirm(
      row.importMode === 'REPLACE'
        ? '确认发布此完整归档？新版本将移除本次未提供的文件，历史版本保留。'
        : '确认发布补充版本？本次未提供的文件会保留。'
    )
    if (!alive || publishBase !== base() || !canPublish(row)) return
    submitted = true
    await request.post({ url: `${publishBase}/${row.id}/publish`, timeout: 300000 })
    if (!alive || publishBase !== base()) return
    await load()
    emit('published')
    preview.value = undefined
    operationHint.value = ''
    message.success('版本已发布')
  } catch {
    if (alive && submitted && publishBase === base()) {
      operationHint.value =
        '发布未取得确定结果或基准已过期。请先查询版本状态；若基准变化，请重新准备导入，不要重复提交旧差异。'
      reviewedVersion.value = undefined
      await load()
    }
  } finally {
    busy.value = false
    publishing.value = undefined
  }
}
const analyze = async (row: Version) => {
  if (!alive || busy.value || !props.canRun) return
  const projectId = props.projectId
  busy.value = true
  creatingTaskId.value = row.id
  try {
    const taskId = await createAnalysisTask(projectId, {
      uploadBatchId: row.analysisBatchId,
      taskName: `${row.versionName}分析`
    })
    if (!alive || projectId !== props.projectId) return
    emit('taskCreated', taskId, projectId)
    message.success('分析任务已创建')
  } catch {
    if (alive && projectId === props.projectId)
      operationHint.value = '创建任务未取得确定结果。请到分析任务核对是否已创建，勿直接重复提交。'
  } finally {
    busy.value = false
    creatingTaskId.value = undefined
  }
}
watch(
  () => props.projectId,
  () => {
    rows.value = []
    preview.value = undefined
    reviewedVersion.value = undefined
    void load()
  },
  { immediate: true }
)
defineExpose({ load })
onBeforeUnmount(() => {
  alive = false
  loadGeneration++
})
</script>
