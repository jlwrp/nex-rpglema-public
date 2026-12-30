<template>
  <section
    ref="workspace"
    class="lineage-workspace"
    :style="{ height: `${workspaceHeight}px` }"
    aria-label="数据使用与流向证据工作台"
  >
    <header class="purpose">
      <div
        ><h3>数据在哪里被使用，依据是哪条语句？</h3>
        <p>选择程序，或搜索变量、字段、文件名称，核对赋值、计算、条件、参数与写入证据。</p></div
      >
      <el-popover placement="bottom-end" trigger="click" :width="350">
        <template #reference><el-button plain size="small">用途与范围</el-button></template>
        <p>先在“依赖与影响”找需要检查的对象，再在这里核对程序内具体的数据处理语句。</p>
        <p
          >这里逐条展示当前任务已识别的静态证据，尚不自动串联完整的跨程序数据流。条件使用不等于数据流，文件写入不等于字段值来源。</p
        >
        <p
          >“写入/更新/删除”包含 WRITE、INSERT、UPDATE、DELETE、MERGE；“返回输出”只指
          RETURN，不代表屏幕或打印输出。一条语句可产生多条证据，没有查到不代表没有使用。</p
        >
      </el-popover>
    </header>
    <el-alert
      v-if="!taskId"
      title="请先在分析任务中选择一个任务，再查看数据使用证据。"
      type="info"
      :closable="false"
    />
    <div v-else-if="error" role="alert"
      ><el-alert :title="error" type="error" :closable="false" /><el-button
        class="mt-8px"
        @click="load"
        >重试</el-button
      ></div
    >
    <el-alert
      v-else-if="summary && summary.state !== 'AVAILABLE'"
      :title="stateText[summary.state]"
      type="info"
      :closable="false"
    />
    <template v-else-if="summary?.state === 'AVAILABLE'">
      <div class="task-context">
        <span>当前任务：<ReferenceText :row="summary" field="taskId" :id="summary.taskId" /></span>
        <el-tag v-if="summary.taskStatus === 'PARTIAL'" type="warning" size="small"
          >部分完成 · 证据可能不完整</el-tag
        >
        <el-popover placement="bottom" trigger="click" :width="340">
          <template #reference><el-button link size="small">任务追溯信息</el-button></template>
          <p>仅查看当前任务已发布的证据，不自动重新解析。</p>
          <p
            >证据版本：{{ summary.projectionVersion }}；语义快照：{{
              summary.semanticSnapshotCount
            }}
            个</p
          >
          <p class="break-all">校验摘要：{{ summary.lineageDigest }}</p>
        </el-popover>
      </div>
      <el-form class="search-form" label-position="top" @submit.prevent="search">
        <el-form-item label="所属程序" class="program-filter">
          <ObjectReferenceSelect
            v-model="query.ownerProgramId"
            :selected-label="filterNames.ownerProgramId"
            :project-id="projectId"
            :task-id="taskId"
            kind="PROGRAM"
            placeholder="按程序名称或源码路径选择"
            @selected="selectProgram"
          />
        </el-form-item>
        <el-form-item label="语句涉及名称" class="name-filter">
          <el-input
            v-model="nameInput"
            aria-label="语句涉及名称"
            clearable
            maxlength="128"
            placeholder="变量、字段或文件名，如 CUSTOMER"
            @keyup.enter="search"
            @clear="search"
          />
        </el-form-item>
        <div class="search-actions"
          ><el-button type="primary" :loading="loading" @click="search">查询证据</el-button
          ><el-button @click="resetSearch">重置</el-button>
          <el-button
            :type="advanced || query.edgeRole || query.resolutionStatus ? 'primary' : 'default'"
            plain
            :aria-expanded="advanced"
            @click="advanced = !advanced"
            >更多筛选</el-button
          ></div
        >
      </el-form>
      <p class="search-help"
        >名称按来源或目标名称模糊匹配；程序名请在“所属程序”选择。多个条件同时生效。</p
      >
      <div v-if="advanced" class="advanced-filters">
        <el-select
          v-model="query.edgeRole"
          clearable
          aria-label="证据用途"
          placeholder="全部证据用途"
          @change="search"
          ><el-option v-for="(label, role) in roleLabels" :key="role" :label="label" :value="role"
        /></el-select>
        <el-select
          v-model="query.resolutionStatus"
          clearable
          aria-label="数据库关联情况"
          placeholder="全部数据库关联情况"
          @change="search"
          ><el-option
            v-for="(label, status) in resolutions"
            :key="status"
            :label="label"
            :value="status"
        /></el-select>
        <span>数据库关联只核对文件／字段是否匹配，不评价整条语句是否正确。</span>
      </div>
      <div class="type-filters" aria-label="证据类型筛选">
        <span>任务内证据</span>
        <el-button
          size="small"
          :type="!query.relationType ? 'primary' : 'default'"
          :aria-pressed="!query.relationType"
          @click="selectType('')"
          >全部 {{ summary.totalEvidenceCount }}</el-button
        >
        <el-button
          v-for="item in typeCounts"
          :key="item.type"
          size="small"
          :type="query.relationType === item.type ? 'primary' : 'default'"
          :aria-pressed="query.relationType === item.type"
          @click="selectType(item.type)"
          >{{ factLabels[item.type] }} {{ item.count }}</el-button
        >
      </div>
      <div v-if="activeFilters.length" class="active-filters" aria-label="已应用筛选">
        <span>当前条件</span
        ><el-tag v-for="item in activeFilters" :key="item.key"
          >{{ item.label
          }}<el-button
            link
            size="small"
            :aria-label="`取消${item.label}`"
            @click="clearFilter(item.key)"
            >×</el-button
          ></el-tag
        >
      </div>
      <div class="result-heading" aria-live="polite"
        ><strong>{{ loading ? '正在查询证据…' : `匹配 ${total} 条证据` }}</strong
        ><span>计数为证据条数，不是程序数或语句数。点击“查看语句”核对依据。</span></div
      >
      <div v-loading="loading" class="result-table">
        <el-table
          :data="rows"
          stripe
          height="100%"
          row-key="id"
          empty-text="没有匹配的证据；请尝试去掉类型或关联条件，或缩短名称。未命中不代表未使用。"
        >
          <el-table-column label="所属程序" min-width="155"
            ><template #default="{ row }"
              ><span :title="row.referenceNames?.ownerProgramId || row.ownerProgramName">{{
                row.ownerProgramName ||
                row.referenceNames?.ownerProgramId?.split(' / ')[0] ||
                '名称不可用'
              }}</span></template
            ></el-table-column
          >
          <el-table-column label="使用方式" width="105"
            ><template #default="{ row }"
              ><el-tag size="small" effect="plain">{{ factLabel(row) }}</el-tag></template
            ></el-table-column
          >
          <el-table-column label="数据使用说明" min-width="330"
            ><template #default="{ row }"
              ><div class="usage-text">{{ usageText(row) }}</div
              ><div class="row-hint">{{
                factShortHints[row.relationType] || '请结合原始语句核对。'
              }}</div></template
            ></el-table-column
          >
          <el-table-column label="数据库关联" min-width="165"
            ><template #default="{ row }"
              ><span
                :class="{
                  'needs-review': row.resolutionStatus && row.resolutionStatus !== 'RESOLVED'
                }"
                >{{ databaseText(row) }}</span
              ><div v-if="row.resolutionExplanation" class="row-hint">{{
                row.resolutionExplanation
              }}</div
              ><div v-if="row.resolvedDbFileId || row.resolvedDbFieldId" class="row-hint"
                ><ReferenceText
                  v-if="row.resolvedDbFileId"
                  :row="row"
                  field="resolvedDbFileId"
                  :id="row.resolvedDbFileId"
                  :fallback="row.resolvedDbFileName" /><template v-if="row.resolvedDbFieldId">
                  /
                  <ReferenceText
                    :row="row"
                    field="resolvedDbFieldId"
                    :id="row.resolvedDbFieldId"
                    :fallback="row.resolvedDbFieldName" /></template></div></template
          ></el-table-column>
          <el-table-column label="源码行" width="85"
            ><template #default="{ row }">{{ lineRange(row) }}</template></el-table-column
          >
          <el-table-column label="操作" width="108" fixed="right"
            ><template #default="{ row }"
              ><el-button
                link
                type="primary"
                :disabled="!canReadSource"
                :title="canReadSource ? '核对当前任务保存的原始语句' : '需要源码查询权限'"
                @click="openDetail(row)"
                >查看语句</el-button
              ><el-button
                link
                type="primary"
                @click="
                  only(
                    'ownerProgramId',
                    row.ownerProgramId,
                    row.referenceNames?.ownerProgramId || row.ownerProgramName || '名称不可用'
                  )
                "
                >仅此程序</el-button
              ></template
            ></el-table-column
          >
        </el-table>
      </div>
      <Pagination
        v-model:page="query.pageNo"
        v-model:limit="query.pageSize"
        :total="total"
        @pagination="load"
      />
    </template>
    <div
      v-else-if="loading"
      v-loading="true"
      class="initial-loading"
      aria-label="正在读取数据使用证据"
    ></div>
    <el-drawer
      v-model="detailVisible"
      title="核对数据使用证据"
      size="min(760px, 100vw)"
      destroy-on-close
    >
      <div v-loading="detailLoading" class="detail-body" v-if="detailVisible">
        <el-alert
          v-if="detailError"
          :title="detailError"
          type="error"
          :closable="false"
        /><el-button v-if="detailError" @click="retryDetail">重试读取语句</el-button>
        <template v-if="detail">
          <el-tag>{{ factLabel(detail) }}</el-tag>
          <h3>{{ usageText(detail) }}</h3>
          <p>{{ factHints[detail.relationType] }}</p>
          <p
            ><ReferenceText
              :row="detail"
              field="ownerProgramId"
              :id="detail.ownerProgramId"
              :fallback="detail.ownerProgramName"
            />
            · <ReferenceText :row="detail" field="sourceFileId" :id="detail.sourceFileId" /> · 第
            {{ lineRange(detail) }} 行</p
          >
          <h4>原始语句</h4
          ><p class="row-hint">来自当前任务保存的源码快照，用于核对当时的分析依据。</p>
          <el-alert
            v-if="detail.statementTruncated"
            :title="`语句已截断，原始 ${detail.statementOriginalBytes} 字节，请核对完整源码。`"
            type="warning"
            :closable="false"
          />
          <pre class="evidence-text">{{ detail.statementText || '未提供原始语句' }}</pre>
          <template v-if="detail.expressionText || detail.expressionTruncated"
            ><h4>识别到的表达式</h4
            ><el-alert
              v-if="detail.expressionTruncated"
              :title="`表达式已截断，原始 ${detail.expressionOriginalBytes} 字节。`"
              type="warning"
              :closable="false"
            /><pre class="evidence-text">{{ detail.expressionText || '未提供' }}</pre>
          </template>
          <h4>数据库关联</h4><p>{{ databaseText(detail) }}</p>
          <p v-if="detail.resolutionExplanation">{{ detail.resolutionExplanation }}</p>
          <p v-if="detail.resolutionStatus"
            >匹配候选 {{ detail.candidateCount }} 个。未找到或存在多个候选时，不自动选定目标。</p
          >
          <p v-if="detail.resolvedDbFileId"
            ><ReferenceText
              :row="detail"
              field="resolvedDbFileId"
              :id="detail.resolvedDbFileId"
              :fallback="detail.resolvedDbFileName" /><template v-if="detail.resolvedDbFieldId">
              /
              <ReferenceText
                :row="detail"
                field="resolvedDbFieldId"
                :id="detail.resolvedDbFieldId"
                :fallback="detail.resolvedDbFieldName" /></template
          ></p>
          <div class="detail-actions"
            ><el-button
              v-if="detail.resolvedDbFieldId"
              @click="
                only(
                  'resolvedDbFieldId',
                  detail.resolvedDbFieldId,
                  detail.referenceNames?.resolvedDbFieldId ||
                    detail.resolvedDbFieldName ||
                    '名称不可用'
                )
              "
              >筛选该字段证据</el-button
            ><el-button
              v-else-if="detail.resolvedDbFileId"
              @click="
                only(
                  'resolvedDbFileId',
                  detail.resolvedDbFileId,
                  detail.referenceNames?.resolvedDbFileId ||
                    detail.resolvedDbFileName ||
                    '名称不可用'
                )
              "
              >筛选该文件证据</el-button
            ></div
          >
          <details class="trace-details"
            ><summary>技术字段与来源追溯</summary>
            <el-descriptions :column="1" border>
              <el-descriptions-item label="原始事实类型">{{
                detail.relationType
              }}</el-descriptions-item>
              <el-descriptions-item label="具体操作">{{
                detail.operation || '未确认或不适用'
              }}</el-descriptions-item>
              <el-descriptions-item v-if="detail.resolutionReasonCode" label="未关联原因标识">{{
                detail.resolutionReasonCode
              }}</el-descriptions-item>
              <el-descriptions-item label="证据用途"
                >{{ roleLabels[detail.edgeRole] || detail.edgeRole }}（{{
                  detail.edgeRole
                }}）</el-descriptions-item
              >
              <el-descriptions-item label="原始来源 / 类型"
                >{{ detail.sourceName || '未记录' }} /
                {{ detail.sourceKind || '不适用' }}</el-descriptions-item
              >
              <el-descriptions-item label="原始目标 / 类型"
                >{{ detail.targetName || '未记录' }} /
                {{ detail.targetKind || '不适用' }}</el-descriptions-item
              >
              <el-descriptions-item label="分析任务"
                ><ReferenceText :row="detail" field="taskId" :id="detail.taskId"
              /></el-descriptions-item>
              <el-descriptions-item label="上传批次"
                ><ReferenceText :row="detail" field="uploadBatchId" :id="detail.uploadBatchId"
              /></el-descriptions-item>
              <el-descriptions-item label="所属过程"
                ><ReferenceText
                  :row="detail"
                  field="ownerProcedureId"
                  :id="detail.ownerProcedureId"
              /></el-descriptions-item>
              <el-descriptions-item label="语义版本 / 来源 / 确定性"
                >{{ detail.semanticVersion }} / {{ detail.evidenceSource }} /
                {{ detail.certainty }}</el-descriptions-item
              >
              <el-descriptions-item label="数据流边标记">{{
                detail.traversableFlag
                  ? '可作为数据流边的证据；当前页面不自动追踪'
                  : '不是可遍历的数据流边'
              }}</el-descriptions-item>
              <el-descriptions-item label="数据库关联原始状态">{{
                detail.resolutionStatus || '不适用'
              }}</el-descriptions-item>
              <el-descriptions-item label="源码校验值"
                ><span class="break-all">{{ detail.sourceChecksum }}</span></el-descriptions-item
              >
              <el-descriptions-item label="追溯标识"
                ><span class="break-all"
                  >任务：{{ detail.taskId }}；源码：{{ detail.sourceFileId }}；快照：{{
                    detail.semanticSnapshotId
                  }}；解析：{{ detail.parseResultId }}；事实序号：{{ detail.factOrdinal }}</span
                ></el-descriptions-item
              >
            </el-descriptions>
          </details>
        </template>
      </div>
    </el-drawer>
  </section>
</template>

<script setup lang="ts">
import ReferenceText from './ReferenceText.vue'
import ObjectReferenceSelect from './ObjectReferenceSelect.vue'
import { checkPermi } from '@/utils/permission'
import type { RpglemaId } from '@/api/rpglema/project'
import * as Api from '@/api/rpglema/lineage'
import {
  factLabels,
  factLabel,
  roleLabels,
  factHints,
  factShortHints,
  usageText,
  databaseText
} from './lineagePresentation'
const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskStatus?: string
  active: boolean
}>()
const canReadSource = computed(() => checkPermi(['rpglema:source:query']))
const resolutions: Record<string, string> = {
  RESOLVED: '已唯一关联',
  UNRESOLVED: '未找到匹配对象',
  AMBIGUOUS: '多个候选待核对'
}
const stateText: Record<string, string> = {
  TASK_NOT_USABLE: '该任务尚不能查看证据，请选择成功或部分完成的任务。',
  NOT_PUBLISHED: '该任务尚未发布血缘证据；此页面不会自动重新解析。',
  UNSUPPORTED_VERSION: '当前任务的证据版本或发布状态暂不支持查看。'
}
const initialQuery = () => ({
  pageNo: 1,
  pageSize: 20,
  name: '',
  relationType: '',
  edgeRole: '',
  resolutionStatus: '',
  ownerProgramId: undefined as RpglemaId | undefined,
  resolvedDbFileId: undefined as RpglemaId | undefined,
  resolvedDbFieldId: undefined as RpglemaId | undefined
})
const filterNames = reactive<Record<string, string>>({})
const query = reactive(initialQuery()),
  advanced = ref(false),
  nameInput = ref('')
const summary = ref<Api.LineageSummary>(),
  rows = ref<Api.LineageEvidence[]>([]),
  total = ref(0),
  loading = ref(false),
  error = ref('')
const detail = ref<Api.LineageDetail>(),
  detailVisible = ref(false),
  detailLoading = ref(false),
  detailError = ref(''),
  detailRow = ref<Api.LineageEvidence>()
let generation = 0,
  detailGeneration = 0
const typeCounts = computed(() => [
  { type: 'ASSIGN', count: summary.value?.assignCount || 0 },
  { type: 'COMPUTE', count: summary.value?.computeCount || 0 },
  { type: 'CONDITION', count: summary.value?.conditionCount || 0 },
  { type: 'PARAM', count: summary.value?.paramCount || 0 },
  { type: 'OUTPUT', count: summary.value?.outputCount || 0 },
  { type: 'FILE_FIELD_USE', count: summary.value?.fieldUseCount || 0 },
  { type: 'DATA_WRITE', count: summary.value?.dataWriteCount || 0 }
])
type FilterKey =
  | 'ownerProgramId'
  | 'resolvedDbFileId'
  | 'resolvedDbFieldId'
  | 'name'
  | 'relationType'
  | 'edgeRole'
  | 'resolutionStatus'
const activeFilters = computed(() => {
  const items: { key: FilterKey; label: string }[] = []
  if (query.ownerProgramId)
    items.push({
      key: 'ownerProgramId',
      label: `程序：${filterNames.ownerProgramId || '已选程序'}`
    })
  if (query.resolvedDbFileId)
    items.push({
      key: 'resolvedDbFileId',
      label: `文件：${filterNames.resolvedDbFileId || '已选文件'}`
    })
  if (query.resolvedDbFieldId)
    items.push({
      key: 'resolvedDbFieldId',
      label: `字段：${filterNames.resolvedDbFieldId || '已选字段'}`
    })
  if (query.name) items.push({ key: 'name', label: `名称：${query.name}` })
  if (query.relationType)
    items.push({ key: 'relationType', label: `类型：${factLabels[query.relationType]}` })
  if (query.edgeRole) items.push({ key: 'edgeRole', label: `用途：${roleLabels[query.edgeRole]}` })
  if (query.resolutionStatus)
    items.push({ key: 'resolutionStatus', label: `关联：${resolutions[query.resolutionStatus]}` })
  return items
})
const lineRange = (row: Api.LineageEvidence) =>
  row.startLine === row.endLine ? String(row.startLine) : `${row.startLine}–${row.endLine}`
const clearDetail = () => {
  detailGeneration++
  detail.value = undefined
  detailVisible.value = false
  detailLoading.value = false
  detailError.value = ''
  detailRow.value = undefined
}
const load = async () => {
  const current = ++generation
  clearDetail()
  error.value = ''
  if (!props.active || !props.taskId) {
    loading.value = false
    return
  }
  const projectId = props.projectId,
    taskId = props.taskId
  loading.value = true
  try {
    const result = await Api.getSummary(projectId, taskId)
    if (current !== generation) return
    summary.value = result
    if (result.state !== 'AVAILABLE') {
      rows.value = []
      total.value = 0
      return
    }
    const page = await Api.getPage(projectId, { ...query, taskId })
    if (current !== generation) return
    rows.value = page.list
    total.value = page.total
  } catch {
    if (current === generation) {
      summary.value = undefined
      rows.value = []
      total.value = 0
      error.value = '证据读取失败，请重试。'
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
const search = () => {
  query.name = nameInput.value.trim()
  query.pageNo = 1
  void load()
}
const selectType = (type: string) => {
  query.relationType = type
  search()
}
const resetSearch = () => {
  Object.keys(filterNames).forEach((key) => delete filterNames[key])
  Object.assign(query, initialQuery())
  nameInput.value = ''
  void load()
}
const selectProgram = (item?: { name: string }) => {
  filterNames.ownerProgramId = item?.name || ''
  search()
}
const clearFilter = (key: FilterKey) => {
  if (key === 'ownerProgramId' || key === 'resolvedDbFileId' || key === 'resolvedDbFieldId') {
    query[key] = undefined
    delete filterNames[key]
  } else {
    query[key] = ''
    if (key === 'name') nameInput.value = ''
  }
  search()
}
const only = (
  field: 'ownerProgramId' | 'resolvedDbFileId' | 'resolvedDbFieldId',
  id: RpglemaId,
  label: string
) => {
  filterNames[field] = label
  query[field] = id
  search()
}
const openDetail = async (row: Api.LineageEvidence) => {
  if (!props.active || !props.taskId || !canReadSource.value) return
  const current = generation,
    detailCurrent = ++detailGeneration
  detailRow.value = row
  detail.value = undefined
  detailError.value = ''
  detailVisible.value = true
  detailLoading.value = true
  try {
    const result = await Api.getDetail(props.projectId, props.taskId, row.id)
    if (current === generation && detailCurrent === detailGeneration && detailVisible.value)
      detail.value = result
  } catch {
    if (current === generation && detailCurrent === detailGeneration && detailVisible.value)
      detailError.value = '原始语句读取失败，可重试；列表与筛选已保留。'
  } finally {
    if (detailCurrent === detailGeneration) detailLoading.value = false
  }
}
const retryDetail = () => {
  if (detailRow.value) void openDetail(detailRow.value)
}
watch(detailVisible, (visible) => {
  if (!visible) {
    detailGeneration++
    detailLoading.value = false
  }
})
watch(
  () => [props.projectId, props.taskId, props.taskStatus],
  () => {
    generation++
    clearDetail()
    summary.value = undefined
    rows.value = []
    total.value = 0
    error.value = ''
    loading.value = false
    Object.keys(filterNames).forEach((key) => delete filterNames[key])
    Object.assign(query, initialQuery())
    advanced.value = false
    nameInput.value = ''
    if (props.active) void load()
  },
  { immediate: true, flush: 'sync' }
)
watch(
  () => props.active,
  (active) => {
    if (active) {
      void load()
      void nextTick(resizeWorkspace)
    } else {
      generation++
      loading.value = false
      clearDetail()
    }
  }
)
const workspace = ref<HTMLElement>(),
  workspaceHeight = ref(550)
const resizeWorkspace = () => {
  if (workspace.value && props.active)
    workspaceHeight.value = Math.max(
      440,
      window.innerHeight - workspace.value.getBoundingClientRect().top - 24
    )
}
let observer: ResizeObserver | undefined
onMounted(() => {
  observer = new ResizeObserver(resizeWorkspace)
  if (workspace.value?.parentElement) observer.observe(workspace.value.parentElement)
  window.addEventListener('resize', resizeWorkspace)
  resizeWorkspace()
})
onBeforeUnmount(() => {
  generation++
  clearDetail()
  observer?.disconnect()
  window.removeEventListener('resize', resizeWorkspace)
})
</script>
<style scoped>
.lineage-workspace {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 440px;
}
.purpose {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}
.purpose h3 {
  margin: 0 0 5px;
  font-size: 17px;
}
.purpose p,
.search-help {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.task-context,
.search-actions,
.advanced-filters,
.type-filters,
.active-filters,
.result-heading {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.task-context,
.result-heading,
.advanced-filters,
.type-filters,
.active-filters {
  font-size: 12px;
}
.task-context {
  color: var(--el-text-color-secondary);
}
.search-form {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: 12px;
}
.search-form :deep(.el-form-item) {
  margin: 0;
}
.search-form :deep(.el-form-item__label) {
  margin-bottom: 4px;
  padding: 0;
  line-height: 20px;
}
.program-filter {
  flex: 1;
  min-width: 230px;
}
.program-filter :deep(.el-form-item__content > div) {
  width: 100%;
}
.name-filter {
  flex: 1;
  min-width: 230px;
}
.search-actions {
  padding-bottom: 0;
}
.search-actions .el-button,
.type-filters .el-button {
  margin-left: 0;
}
.advanced-filters {
  padding: 10px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
}
.advanced-filters .el-select {
  width: 200px;
}
.advanced-filters span,
.result-heading span,
.row-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.active-filters .el-tag {
  max-width: 100%;
  height: auto;
  white-space: normal;
}
.result-heading {
  justify-content: space-between;
}
.result-table {
  flex: 1;
  min-height: 170px;
}
.usage-text {
  overflow-wrap: anywhere;
  line-height: 1.6;
}
.row-hint {
  line-height: 1.5;
  overflow-wrap: anywhere;
  margin-top: 4px;
}
.needs-review {
  color: var(--el-color-warning-dark-2);
}
.lineage-workspace :deep(.el-pagination) {
  margin: 0;
  padding-top: 0;
}
.detail-body {
  min-height: 160px;
  overflow-wrap: anywhere;
}
.detail-body h3 {
  font-size: 17px;
  line-height: 1.6;
}
.detail-body h4 {
  margin: 20px 0 8px;
}
.detail-body p {
  line-height: 1.7;
}
.detail-actions {
  margin-bottom: 20px;
}
.trace-details {
  border-top: 1px solid var(--el-border-color);
  padding-top: 16px;
  margin-top: 24px;
}
.trace-details summary {
  cursor: pointer;
  margin-bottom: 14px;
  color: var(--el-text-color-secondary);
}
.evidence-text {
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  padding: 14px;
  border-radius: 6px;
  background: var(--el-fill-color-light);
  line-height: 1.7;
}
.initial-loading {
  flex: 1;
  min-height: 160px;
}
@media (max-width: 760px) {
  .lineage-workspace {
    height: auto !important;
  }
  .result-table {
    flex: none;
    height: 400px;
  }
  .search-actions {
    width: 100%;
  }
  .purpose {
    gap: 8px;
  }
}
</style>
