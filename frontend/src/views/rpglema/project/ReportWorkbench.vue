<template>
  <div>
    <el-alert
      v-if="selectedTask?.taskStatus === 'PARTIAL'"
      type="warning"
      :closable="false"
      title="当前选中任务部分完成；允许生成报告，但内容可能不完整。"
      class="mb-12px"
    />

    <div class="mb-12px flex flex-wrap items-center gap-8px">
      <el-button v-if="canGenerateForTask" type="primary" @click="openGenerate">
        <Icon icon="ep:document-add" class="mr-5px" />生成报告
      </el-button>
      <el-button :loading="loading" @click="loadReports">
        <Icon icon="ep:refresh" class="mr-5px" />刷新
      </el-button>
      <span v-if="selectedTask" class="text-13px text-gray-500">
        当前任务：{{ selectedTask.taskNo }}（{{ taskStatusLabel(selectedTask.taskStatus) }}）
      </span>
      <span v-else class="text-13px text-gray-500">
        阅读已有报告不依赖分析任务权限或任务选择。
      </span>
    </div>

    <el-form :model="query" inline class="mb-8px">
      <el-form-item label="报告类型">
        <el-select v-model="query.reportType" clearable class="!w-150px">
          <el-option v-for="item in reportTypes" :key="item.value" v-bind="item" />
        </el-select>
      </el-form-item>
      <el-form-item v-if="selectedTask" label="任务范围">
        <el-switch
          v-model="filterCurrentTask"
          active-text="仅当前任务"
          inactive-text="全部任务"
          @change="search"
        />
      </el-form-item>
      <el-form-item label="生成时间">
        <el-date-picker
          v-model="generatedTimeRange"
          type="datetimerange"
          value-format="YYYY-MM-DD HH:mm:ss"
          start-placeholder="开始时间"
          end-placeholder="结束时间"
          range-separator="至"
          class="!w-360px"
        />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" @click="search">
          <Icon icon="ep:search" class="mr-5px" />查询
        </el-button>
        <el-button @click="resetSearch">重置</el-button>
      </el-form-item>
    </el-form>

    <el-table
      v-loading="loading"
      :data="reports"
      stripe
      highlight-current-row
      row-key="id"
      :current-row-key="selectedReport?.id"
      @row-click="selectReport"
      @row-dblclick="openPreview"
    >
      <el-table-column label="报告号" prop="reportNo" min-width="210" />
      <el-table-column label="报告名称" prop="reportName" min-width="190" show-overflow-tooltip />
      <el-table-column label="类型" width="125">
        <template #default="scope">{{ reportTypeLabel(scope.row.reportType) }}</template>
      </el-table-column>
      <el-table-column label="状态" prop="reportStatus" width="105" />
      <el-table-column label="分析任务" min-width="190">
        <template #default="scope"
          ><ReferenceText :row="scope.row" field="taskId" :id="scope.row.taskId"
        /></template>
      </el-table-column>
      <el-table-column label="证据行" width="90">
        <template #default="scope">{{ displayNumber(scope.row.renderedEvidenceRows) }}</template>
      </el-table-column>
      <el-table-column
        label="生成时间"
        prop="generatedTime"
        :formatter="dateFormatter"
        min-width="180"
      />
      <el-table-column label="操作" width="170" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click.stop="openPreview(scope.row)">预览</el-button>
          <el-button
            v-if="canExport && supportsFormat(scope.row, preferredDownloadFormat(scope.row))"
            link
            type="primary"
            @click.stop="download(scope.row, preferredDownloadFormat(scope.row))"
          >
            下载
          </el-button>
        </template>
      </el-table-column>
    </el-table>
    <Pagination
      v-model:limit="query.pageSize"
      v-model:page="query.pageNo"
      :total="total"
      @pagination="loadReports"
    />

    <Dialog
      v-model="generateVisible"
      title="生成确定性报告"
      width="min(560px, 94vw)"
      :before-close="closeGenerate"
    >
      <p>生成新记录并固定两种格式，已有报告和下载文件保留。</p>
      <el-alert
        v-if="generationHint"
        :title="generationHint"
        type="warning"
        :closable="false"
        class="mb-12px"
      />
      <el-alert
        v-if="selectedTask?.taskStatus === 'PARTIAL'"
        type="warning"
        :closable="false"
        title="报告将基于部分完成的任务生成，可能包含不完整数据。"
        class="mb-12px"
      />
      <el-form
        ref="generateFormRef"
        :model="generateData"
        :disabled="generating"
        :rules="generateRules"
        label-width="100px"
      >
        <el-form-item label="分析任务">
          <el-input :model-value="selectedTask?.taskNo || ''" disabled />
        </el-form-item>
        <el-form-item label="报告类型" prop="reportType">
          <el-select v-model="generateData.reportType" class="w-100%">
            <el-option v-for="item in reportTypes" :key="item.value" v-bind="item" />
          </el-select>
        </el-form-item>
        <el-form-item label="报告名称" prop="reportName">
          <el-input v-model="generateData.reportName" maxlength="128" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button
          type="primary"
          :loading="generating"
          :disabled="!canGenerateForTask"
          @click="generate"
        >
          确定
        </el-button>
        <el-button :disabled="generating" @click="generateVisible = false">取消</el-button>
      </template>
    </Dialog>

    <el-drawer
      v-model="previewVisible"
      :title="selectedReport ? `${selectedReport.reportNo} · 报告预览` : '报告预览'"
      size="min(1100px, 96vw)"
      destroy-on-close
      @closed="handlePreviewClosed"
    >
      <div v-loading="detailLoading || contentLoading">
        <template v-if="selectedReport">
          <div class="report-comparison mb-12px" aria-label="报告一致性">
            <div class="mb-8px flex flex-wrap items-center gap-8px">
              <el-tag
                v-if="comparison"
                :type="
                  comparison.state === 'MATCHED'
                    ? 'success'
                    : comparison.state === 'CHANGED'
                      ? 'warning'
                      : 'info'
                "
                >{{ comparisonLabel }}</el-tag
              >
              <span v-else>{{ comparisonError || '尚未检查当前一致性' }}</span>
              <el-button :loading="comparing" @click="checkComparison">检查当前一致性</el-button>
            </div>
            <p>{{ comparisonExplanation }}</p>
            <p v-if="comparison"
              >检查于 {{ formatNullableDate(comparison.checkedTime) }}；修改后可再次检查。</p
            >
            <p
              >比较使用此报告的原任务，仅覆盖实际收录内容及截断范围；已有报告内容与下载文件保持生成时版本。</p
            >
          </div>
          <el-descriptions :column="1" border class="mb-12px">
            <el-descriptions-item label="报告类型">{{
              reportTypeLabel(selectedReport.reportType)
            }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{
              selectedReport.reportStatus
            }}</el-descriptions-item>
            <el-descriptions-item label="分析任务"
              ><ReferenceText :row="selectedReport" field="taskId" :id="selectedReport.taskId"
            /></el-descriptions-item>
            <el-descriptions-item label="渲染版本">{{
              selectedReport.rendererVersion || '-'
            }}</el-descriptions-item>
            <el-descriptions-item label="关系投影版本">{{
              selectedReport.relationProjectionVersion || '-'
            }}</el-descriptions-item>
            <el-descriptions-item label="证据行">{{
              displayNumber(selectedReport.renderedEvidenceRows)
            }}</el-descriptions-item>
            <el-descriptions-item label="Markdown 字节">{{
              displayNumber(selectedReport.markdownBytes)
            }}</el-descriptions-item>
            <el-descriptions-item label="HTML 字节">{{
              displayNumber(selectedReport.htmlBytes)
            }}</el-descriptions-item>
            <el-descriptions-item label="生成时间">{{
              formatNullableDate(selectedReport.generatedTime)
            }}</el-descriptions-item>
            <el-descriptions-item label="输入摘要" :span="3">
              {{ selectedReport.inputDigest || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="关系摘要" :span="3">
              {{ selectedReport.relationDigest || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="Markdown 摘要" :span="3">
              {{ selectedReport.markdownDigest || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="HTML 摘要" :span="3">
              {{ selectedReport.htmlDigest || '-' }}
            </el-descriptions-item>
          </el-descriptions>

          <div class="mb-12px flex flex-wrap items-center gap-8px">
            <el-radio-group v-model="previewFormat" @change="() => loadContent()">
              <el-radio-button
                v-for="format in supportedFormats(selectedReport)"
                :key="format"
                :value="format"
              >
                {{ formatLabel(format) }}
              </el-radio-button>
            </el-radio-group>
            <el-button
              v-if="canExport && previewFormat"
              type="primary"
              plain
              @click="download(selectedReport, previewFormat)"
            >
              下载当前格式
            </el-button>
            <span v-if="content" class="text-13px text-gray-500">
              内容摘要：{{ content.digest || '-' }}
            </span>
          </div>

          <SafeReportMarkdown v-if="content?.format === 'MARKDOWN'" :content="content.content" />
          <iframe
            v-else-if="content?.format === 'HTML'"
            class="report-html-preview"
            title="受限报告 HTML 预览"
            sandbox=""
            referrerpolicy="no-referrer"
            :srcdoc="htmlPreviewDocument"
          ></iframe>
          <el-empty v-else-if="!contentLoading" description="暂无可预览内容" />
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import ReferenceText from './ReferenceText.vue'
import type { FormInstance, FormRules } from 'element-plus'
import type { AnalysisTaskVO } from '@/api/rpglema/analysis'
import type { RpglemaId } from '@/api/rpglema/project'
import * as ReportApi from '@/api/rpglema/report'
import { dateFormatter, formatNullableDate } from '@/utils/formatTime'
import SafeReportMarkdown from './SafeReportMarkdown.vue'

defineOptions({ name: 'RpglemaReportWorkbench' })

const props = defineProps<{
  projectId: RpglemaId
  selectedTask?: AnalysisTaskVO
  canGenerate: boolean
  canExport: boolean
  active: boolean
}>()

const message = useMessage()
const reportTypes: { label: string; value: ReportApi.ReportType }[] = [
  { label: '完整迁移报告', value: 'FULL' },
  { label: '摘要', value: 'SUMMARY' },
  { label: '调用关系', value: 'CALL' },
  { label: '数据访问', value: 'DATA_ACCESS' }
]
const allowedFormats: ReportApi.ReportFormat[] = ['MARKDOWN', 'HTML']
const reports = ref<ReportApi.ReportVO[]>([])
const total = ref(0)
const loading = ref(false)
const filterCurrentTask = ref(false)
const generatedTimeRange = ref<[string, string]>()
const query = reactive<ReportApi.ReportPageReqVO>({
  pageNo: 1,
  pageSize: 10,
  reportType: ''
})
let requestGeneration = 0
let listRequestGeneration = 0

const canGenerateForTask = computed(
  () =>
    props.canGenerate &&
    Boolean(props.selectedTask) &&
    ['SUCCESS', 'PARTIAL'].includes(props.selectedTask?.taskStatus || '')
)

const buildQuery = (): ReportApi.ReportPageReqVO => ({
  pageNo: query.pageNo,
  pageSize: query.pageSize,
  reportType: query.reportType || undefined,
  taskId: filterCurrentTask.value ? props.selectedTask?.id : undefined,
  generatedTimeStart: generatedTimeRange.value?.[0],
  generatedTimeEnd: generatedTimeRange.value?.[1]
})

const loadReports = async () => {
  const generation = ++listRequestGeneration
  loading.value = true
  try {
    const data = await ReportApi.getReportPage(props.projectId, buildQuery())
    if (generation !== listRequestGeneration) return
    reports.value = data.list
    total.value = data.total
    if (selectedReport.value && !data.list.some((item) => item.id === selectedReport.value?.id)) {
      clearPreview()
    }
  } finally {
    if (generation === listRequestGeneration) loading.value = false
  }
}

const search = () => {
  if (generatedTimeRange.value && generatedTimeRange.value[0] > generatedTimeRange.value[1]) {
    message.warning('生成时间范围无效')
    return
  }
  query.pageNo = 1
  loadReports()
}

const resetSearch = () => {
  query.pageNo = 1
  query.reportType = ''
  filterCurrentTask.value = false
  generatedTimeRange.value = undefined
  loadReports()
}

const selectedReport = ref<ReportApi.ReportVO>()
const previewVisible = ref(false)
const detailLoading = ref(false)
const contentLoading = ref(false)
const previewFormat = ref<ReportApi.ReportFormat>()
const content = ref<ReportApi.ReportContentVO>()

const comparison = ref<ReportApi.ReportComparisonVO>()
const comparing = ref(false)
const comparisonError = ref('')
let comparisonGeneration = 0
const clearComparison = () => {
  comparisonGeneration++
  comparison.value = undefined
  comparisonError.value = ''
  comparing.value = false
}
const comparisonLabel = computed(() =>
  comparison.value
    ? { MATCHED: '与当前一致', CHANGED: '已变化', UNKNOWN: '无法判断' }[comparison.value.state]
    : ''
)
const comparisonExplanation = computed(() => {
  if (!comparison.value) return '检查此报告与原任务当前可比较的内容。'
  if (comparison.value.state === 'MATCHED')
    return '本次检查时，报告已收录内容与原任务当前内容一致；不表示全部分析或业务结论已验收。'
  if (comparison.value.state === 'CHANGED')
    return '原任务中报告已收录的内容发生变化。可选择原任务生成新报告，历史报告继续保留。'
  return (
    {
      LEGACY_BASELINE: '此历史报告没有兼容的内容基准，仍可预览、下载；不会被判为过期。',
      PERMISSION_REQUIRED: '当前身份缺少比较所需的细分查询权限，仍按既有权限阅读历史报告。',
      BASELINE_INVALID: '报告比较基准未通过校验，请保留原记录并核对。',
      INPUT_UNAVAILABLE: '原任务的可比较输入不可用或未通过校验，无法确认是否变化。'
    }[comparison.value.reason] || '当前无法安全比较，未推断为一致或已变化。'
  )
})
const checkComparison = async () => {
  const report = selectedReport.value,
    projectId = props.projectId
  if (!report || comparing.value) return
  const generation = ++comparisonGeneration
  comparing.value = true
  comparison.value = undefined
  comparisonError.value = ''
  try {
    const result = await ReportApi.compareReport(projectId, report.id)
    if (
      generation !== comparisonGeneration ||
      projectId !== props.projectId ||
      report.id !== selectedReport.value?.id
    )
      return
    if (result.reportId !== report.id || result.taskId !== report.taskId) {
      comparisonError.value = '比较结果上下文不符，请重新检查。'
      return
    }
    comparison.value = result
  } catch {
    if (generation === comparisonGeneration)
      comparisonError.value = '检查失败，可重试；报告内容仍可按既有权限阅读。'
  } finally {
    if (generation === comparisonGeneration) comparing.value = false
  }
}

const supportedFormats = (report: ReportApi.ReportVO) =>
  allowedFormats.filter((format) => report.formats?.includes(format))
const supportsFormat = (report: ReportApi.ReportVO, format: ReportApi.ReportFormat) =>
  supportedFormats(report).includes(format)
const preferredDownloadFormat = (report: ReportApi.ReportVO): ReportApi.ReportFormat =>
  supportsFormat(report, 'MARKDOWN') ? 'MARKDOWN' : 'HTML'

const selectReport = (report: ReportApi.ReportVO) => {
  if (selectedReport.value?.id !== report.id) clearComparison()
  selectedReport.value = report
}

const openPreview = async (report: ReportApi.ReportVO) => {
  const generation = ++requestGeneration
  clearComparison()
  previewVisible.value = true
  selectedReport.value = report
  content.value = undefined
  detailLoading.value = true
  try {
    const detail = await ReportApi.getReport(props.projectId, report.id)
    if (generation !== requestGeneration || report.id !== selectedReport.value?.id) return
    selectedReport.value = detail
    previewFormat.value = supportedFormats(detail)[0]
    await Promise.all([
      previewFormat.value ? loadContent(generation) : Promise.resolve(),
      checkComparison()
    ])
  } finally {
    if (generation === requestGeneration) detailLoading.value = false
  }
}

const loadContent = async (existingGeneration?: number) => {
  if (!selectedReport.value || !previewFormat.value) return
  const reportId = selectedReport.value.id
  const format = previewFormat.value
  const generation = existingGeneration ?? ++requestGeneration
  content.value = undefined
  contentLoading.value = true
  try {
    const result = await ReportApi.getReportContent(props.projectId, reportId, format)
    if (
      generation !== requestGeneration ||
      reportId !== selectedReport.value?.id ||
      format !== previewFormat.value
    )
      return
    content.value = result
  } finally {
    if (generation === requestGeneration) contentLoading.value = false
  }
}

const clearPreview = () => {
  clearComparison()
  requestGeneration++
  previewVisible.value = false
  selectedReport.value = undefined
  previewFormat.value = undefined
  content.value = undefined
  detailLoading.value = false
  contentLoading.value = false
}
const handlePreviewClosed = () => {
  // A closing animation can finish after another report has already opened.
  // Only clean up a drawer that is still closed, never the newly selected report.
  if (!previewVisible.value) clearPreview()
}

const previewCsp = [
  "default-src 'none'",
  "style-src 'unsafe-inline'",
  "img-src 'none'",
  "font-src 'none'",
  "connect-src 'none'",
  "media-src 'none'",
  "object-src 'none'",
  "frame-src 'none'",
  "form-action 'none'",
  "base-uri 'none'",
  "navigate-to 'none'"
].join('; ')
const htmlPreviewDocument = computed(() => {
  if (content.value?.format !== 'HTML') return ''
  return `<!doctype html><html><head><meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="${previewCsp}"><meta name="referrer" content="no-referrer"><style>body{font-family:system-ui,sans-serif;margin:16px;overflow-wrap:anywhere}table{border-collapse:collapse;max-width:100%}th,td{border:1px solid #dcdfe6;padding:6px 10px}pre{overflow:auto}</style></head><body>${content.value.content}</body></html>`
})

const generateVisible = ref(false)
const generating = ref(false)
const generationHint = ref('')
const closeGenerate = (done: () => void) => {
  if (!generating.value) done()
}
const generateFormRef = ref<FormInstance>()
const generateData = reactive<{ reportName: string; reportType: ReportApi.ReportType }>({
  reportName: '',
  reportType: 'SUMMARY'
})
const generateRules = reactive<FormRules>({
  reportName: [
    { required: true, message: '请输入报告名称' },
    { max: 128, message: '报告名称不能超过 128 个字符' }
  ],
  reportType: [{ required: true, message: '请选择报告类型' }]
})

const openGenerate = () => {
  if (!canGenerateForTask.value) return
  if (generating.value) return
  generationHint.value = ''
  generateData.reportName = ''
  generateData.reportType = 'SUMMARY'
  generateVisible.value = true
}

const generate = async () => {
  if (generating.value) return
  await generateFormRef.value?.validate()
  if (generating.value) return
  const taskId = props.selectedTask?.id
  const projectId = props.projectId
  const reportName = generateData.reportName.trim()
  if (!reportName) {
    message.warning('报告名称不能为空')
    return
  }
  if (!taskId || !canGenerateForTask.value) return
  clearPreview()
  const generation = ++requestGeneration
  generating.value = true
  try {
    const reportId = await ReportApi.generateReport(projectId, {
      taskId,
      reportName,
      reportType: generateData.reportType
    })
    if (generation !== requestGeneration || projectId !== props.projectId) return
    generateVisible.value = false
    query.pageNo = 1
    query.reportType = generateData.reportType
    filterCurrentTask.value = true
    generatedTimeRange.value = undefined
    await loadReports()
    const created = await ReportApi.getReport(projectId, reportId)
    if (
      generation !== requestGeneration ||
      projectId !== props.projectId ||
      created.taskId !== taskId
    )
      return
    const existing = reports.value.findIndex((item) => item.id === created.id)
    if (existing >= 0) reports.value.splice(existing, 1, created)
    else reports.value.unshift(created)
    await openPreview(created)
    message.success('报告已生成')
  } catch {
    generationHint.value =
      '生成结果尚未确认，请先刷新报告列表核对是否已有新记录，再决定是否重新生成。'
    if (projectId === props.projectId) await loadReports()
  } finally {
    generating.value = false
  }
}

const download = async (report: ReportApi.ReportVO, format: ReportApi.ReportFormat) => {
  if (!props.canExport || !supportsFormat(report, format)) return
  const projectId = props.projectId
  const blob = await ReportApi.downloadReport(projectId, report.id, format)
  if (projectId !== props.projectId) return
  const url = URL.createObjectURL(blob)
  try {
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = `${report.reportNo}.${format === 'MARKDOWN' ? 'md' : 'html'}`
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
  } finally {
    URL.revokeObjectURL(url)
  }
}

const reportTypeLabel = (type: ReportApi.ReportType) =>
  reportTypes.find((item) => item.value === type)?.label || type
const formatLabel = (format: ReportApi.ReportFormat) =>
  format === 'MARKDOWN' ? 'Markdown' : 'HTML'
const displayNumber = (value?: number) => value ?? '-'
const taskStatusLabel = (status: AnalysisTaskVO['taskStatus']) =>
  ({
    PENDING: '待处理',
    RUNNING: '运行中',
    SUCCESS: '成功',
    PARTIAL: '部分完成',
    FAILED: '失败'
  })[status]

watch(
  () => props.projectId,
  () => {
    listRequestGeneration++
    loading.value = false
    clearPreview()
    Object.assign(query, { pageNo: 1, pageSize: 10, reportType: '' })
    filterCurrentTask.value = false
    generatedTimeRange.value = undefined
    reports.value = []
    total.value = 0
    if (props.active) loadReports()
  },
  { immediate: true }
)
watch(
  () => props.selectedTask?.id,
  () => {
    clearPreview()
    query.pageNo = 1
    if (filterCurrentTask.value) loadReports()
  }
)
watch(
  () => props.active,
  (active) => {
    if (active) loadReports()
    else {
      listRequestGeneration++
      loading.value = false
      clearPreview()
    }
  }
)
onBeforeUnmount(clearPreview)
</script>

<style scoped>
.report-html-preview {
  width: 100%;
  min-height: 620px;
  background: white;
  border: 1px solid var(--el-border-color);
  border-radius: 4px;
}
</style>
