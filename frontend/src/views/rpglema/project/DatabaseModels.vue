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
      title="仅成功或部分完成的任务可以查看数据库模型。"
    />
    <template v-else>
      <el-alert
        v-if="taskStatus === 'PARTIAL'"
        type="warning"
        :closable="false"
        title="当前任务部分完成，以下结果可用但可能不完整。"
        class="mb-12px"
      />
      <DatabaseStructureList
        v-if="canReadRelations"
        :project-id="projectId"
        :task-id="taskId"
        :active="active"
        @open="openDetail"
      />
      <template v-else>
        <el-alert
          type="info"
          :closable="false"
          title="当前账号可查看文件模型；查看 PF/LF 关联还需要关系查询权限。"
          class="mb-12px"
        />
        <el-form :model="query" inline class="mb-8px">
          <el-form-item label="关键词"
            ><el-input v-model="query.keyword" clearable @keyup.enter="search"
          /></el-form-item>
          <el-form-item label="对象类型"
            ><el-input v-model="query.objectType" clearable @keyup.enter="search"
          /></el-form-item>
          <el-form-item>
            <el-button type="primary" @click="search"
              ><Icon icon="ep:search" class="mr-5px" />查询</el-button
            >
            <el-button @click="resetSearch">重置</el-button>
          </el-form-item>
        </el-form>
        <el-table v-loading="loading" :data="models" stripe @row-dblclick="openDetail">
          <el-table-column label="对象名" prop="objectName" min-width="180" />
          <el-table-column label="文件描述" prop="fileDescription" min-width="220" />
          <el-table-column label="对象类型" width="120"
            ><template #default="scope">{{
              scope.row.objectType || '-'
            }}</template></el-table-column
          >
          <el-table-column label="字段数" width="95"
            ><template #default="scope">{{
              value(scope.row.fieldCount)
            }}</template></el-table-column
          >
          <el-table-column label="键字段数" width="100"
            ><template #default="scope">{{
              value(scope.row.keyFieldCount)
            }}</template></el-table-column
          >
          <el-table-column label="解析状态" width="120"
            ><template #default="scope">{{
              scope.row.sourceParseStatus || '-'
            }}</template></el-table-column
          >
          <el-table-column label="投影状态" width="120"
            ><template #default="scope">{{
              scope.row.projectionStatus || '-'
            }}</template></el-table-column
          >
          <el-table-column label="诊断码" min-width="140"
            ><template #default="scope">{{
              scope.row.diagnosticCode || '-'
            }}</template></el-table-column
          >
          <el-table-column label="操作" width="90" fixed="right"
            ><template #default="scope"
              ><el-button link type="primary" @click="openDetail(scope.row)"
                >详情</el-button
              ></template
            ></el-table-column
          >
        </el-table>
        <Pagination
          v-model:limit="query.pageSize"
          v-model:page="query.pageNo"
          :total="total"
          @pagination="loadModels"
        />
      </template>
    </template>

    <el-drawer
      v-model="detailVisible"
      :title="
        detail
          ? `${detail.objectName} · ${detail.objectType === 'DDS_LF' ? 'LF 访问路径' : 'PF 字段结构'}`
          : '数据库模型详情'
      "
      size="72%"
      destroy-on-close
      @closed="clearDetail"
    >
      <div v-loading="detailLoading">
        <el-descriptions v-if="detail" :column="2" border>
          <el-descriptions-item label="文件描述" :span="2"
            >{{
              detail.fileDescription ||
              (detail.descriptionStatus === 'PARSED' ? '未声明记录 TEXT' : '历史快照未解析')
            }}<details v-if="detail.recordDescriptions?.length"
              ><summary>记录描述依据</summary
              ><div v-for="(item, index) in detail.recordDescriptions" :key="index"
                ><b>{{ item.recordFormat }} · 行 {{ item.startLine }}–{{ item.endLine }}</b
                ><pre style="white-space: pre-wrap">{{ item.raw }}</pre>
              </div></details
            ></el-descriptions-item
          >
          <el-descriptions-item label="对象名">{{ detail.objectName }}</el-descriptions-item>
          <el-descriptions-item label="对象类型">{{
            detail.objectType || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="源码文件"
            ><ReferenceText :row="detail" field="sourceFileId" :id="detail.sourceFileId"
          /></el-descriptions-item>
          <el-descriptions-item label="解析版本"
            >{{ detail.parserVersion || '-'
            }}<details
              ><summary>追溯标识</summary>解析结果 ID：{{ detail.parseResultId }}；源码 ID：{{
                detail.sourceFileId
              }}</details
            ></el-descriptions-item
          >
          <el-descriptions-item label="解析状态">{{
            detail.sourceParseStatus || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="投影状态">{{
            detail.projectionStatus || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="分析来源">{{
            detail.analysisSource || '-'
          }}</el-descriptions-item>
          <el-descriptions-item label="诊断码">{{
            detail.diagnosticCode || '-'
          }}</el-descriptions-item>
        </el-descriptions>
        <section v-if="detailBases.length" class="mt-16px">
          <h4>基础 PF · 关联证据</h4>
          <div v-for="base in detailBases" :key="String(base.id)" class="mb-8px">
            <el-button
              v-if="
                base.resolutionStatus === 'RESOLVED' &&
                base.targetDbFileId &&
                base.referenceNames?.targetDbFileId
              "
              link
              type="primary"
              @click="openDetail({ id: base.targetDbFileId })"
              >{{ base.referenceNames.targetDbFileId }}</el-button
            >
            <span v-else
              >{{ base.referenceName }} ·
              {{
                base.resolutionStatus === 'AMBIGUOUS'
                  ? `歧义（${base.candidateCount ?? '?'} 个候选）`
                  : '未关联'
              }}</span
            >
            <span class="ml-8px text-gray-500">源码行 {{ base.sourceLine ?? '-' }}</span>
          </div>
        </section>
        <el-alert
          v-if="detail?.objectType === 'DDS_LF' && !lfPath"
          class="mt-16px"
          type="info"
          :closable="false"
          title="历史快照未提供访问路径特性，未知信息不会推断补齐。"
        />
        <template v-if="lfPath">
          <el-alert
            class="mt-16px"
            :closable="false"
            title="LF仅保留访问键；唯一声明不等同于业务主键。"
          />
          <p
            >记录格式：{{ lfPath.formats.map((f) => f.name).join(', ') }}；基础文件：{{
              lfPath.baseFiles.map((f) => f.qualifiedName).join(', ')
            }}</p
          >
          <p>UNIQUE声明行：{{ lfPath.uniqueSourceLines.join(', ') || '-' }}</p>
          <p
            >唯一约束：{{
              lfPath.uniqueState === 'DECLARED'
                ? 'UNIQUE已声明'
                : lfPath.uniqueState === 'NOT_DECLARED'
                  ? '未声明'
                  : '未知'
            }}；记录筛选：{{
              lfPath.filteringState === 'PRESENT'
                ? '有'
                : lfPath.filteringState === 'NONE'
                  ? '无'
                  : '未知'
            }}；DYNSLT：{{ lfPath.dynamicSelection ? '已声明' : '未声明' }}</p
          >
          <el-table v-if="lfPath.filters.length" :data="lfPath.filters" stripe>
            <el-table-column label="记录格式" prop="recordFormat" />
            <el-table-column label="选择/排除" prop="action" />
            <el-table-column label="组合" prop="combination" />
            <el-table-column label="条件字段" prop="fieldName" />
            <el-table-column label="条件原文" prop="expression" min-width="220" />
            <el-table-column label="解释状态"
              ><template #default="scope">{{
                scope.row.interpretation === 'DECLARED' ? '已声明' : '待解释'
              }}</template></el-table-column
            >
            <el-table-column label="源码行" prop="line" />
          </el-table>
        </template>
        <div class="mt-16px flex items-center gap-8px">
          <el-input
            v-model="fieldQuery.keyword"
            clearable
            class="!w-220px"
            :placeholder="detail?.objectType === 'DDS_LF' ? '搜索访问键' : '搜索字段名'"
            @keyup.enter="searchFields"
          />
          <el-button type="primary" @click="searchFields">{{
            detail?.objectType === 'DDS_LF' ? '查询访问键' : '查询字段'
          }}</el-button>
        </div>
        <el-table :data="fields" stripe class="mt-8px">
          <el-table-column label="顺序" width="80"
            ><template #default="scope">{{
              value(scope.row.keyOrdinal ?? scope.row.ordinalPosition)
            }}</template></el-table-column
          >
          <el-table-column
            v-if="detail?.objectType === 'DDS_LF'"
            label="升降序"
            prop="keyDirection"
            width="90"
          />
          <el-table-column label="字段名" prop="fieldName" min-width="170" />
          <el-table-column v-if="detail?.objectType !== 'DDS_LF'" label="类型" width="85"
            ><template #default="scope">{{
              scope.row.dataType ?? '未知'
            }}</template></el-table-column
          >
          <el-table-column label="列标题" min-width="180"
            ><template #default="scope"
              >{{
                scope.row.columnHeading ||
                (scope.row.descriptionStatus === 'PARSED' ? '未提供' : '历史未解析')
              }}<small
                v-if="scope.row.metadataSources?.columnHeading?.startsWith('PF ')"
                class="block text-gray-500"
                >{{ scope.row.metadataSources.columnHeading }}</small
              ></template
            ></el-table-column
          >
          <el-table-column v-if="detail?.objectType === 'DDS_LF'" label="记录格式" min-width="130"
            ><template #default="scope">{{
              scope.row.recordFormat ?? '未知'
            }}</template></el-table-column
          >
          <el-table-column v-if="detail?.objectType !== 'DDS_LF'" label="长度" width="90"
            ><template #default="scope">{{
              value(scope.row.fieldLength)
            }}</template></el-table-column
          >
          <el-table-column v-if="detail?.objectType !== 'DDS_LF'" label="键" width="75"
            ><template #default="scope">{{
              scope.row.keyFlag === undefined ? '-' : scope.row.keyFlag ? '是' : '否'
            }}</template></el-table-column
          >
          <el-table-column label="字段说明" min-width="180" show-overflow-tooltip
            ><template #default="{ row }"
              >{{ row.effectiveNote || '—'
              }}<small
                v-if="row.metadataSources?.effectiveNote?.startsWith('PF ')"
                class="block text-gray-500"
                >{{ row.metadataSources.effectiveNote }}</small
              >
              <el-tag v-if="row.noteOverridden" size="small" type="warning">人工</el-tag></template
            ></el-table-column
          >
          <el-table-column label="操作" width="90" fixed="right"
            ><template #default="{ row }"
              ><el-button link type="primary" @click="selectedField = row"
                >详情</el-button
              ></template
            ></el-table-column
          >
        </el-table>
        <Pagination
          v-model:limit="fieldQuery.pageSize"
          v-model:page="fieldQuery.pageNo"
          :total="fieldTotal"
          @pagination="loadFields"
        />
      </div>
    </el-drawer>
    <FieldDocumentation
      :project-id="projectId"
      :field="selectedField"
      @close="selectedField = undefined"
      @saved="fieldSaved"
    />
  </div>
</template>

<script setup lang="ts">
import FieldDocumentation from './FieldDocumentation.vue'
import ReferenceText from './ReferenceText.vue'
import DatabaseStructureList from './DatabaseStructureList.vue'
import { checkPermi } from '@/utils/permission'
import type { DbFileRelationVO } from '@/api/rpglema/relation'
import type { RpglemaId } from '@/api/rpglema/project'
import type { AnalysisTaskStatus } from '@/api/rpglema/analysis'
import * as ModelApi from '@/api/rpglema/model'

defineOptions({ name: 'RpglemaDatabaseModels' })
interface LfAccessPath {
  baseFiles: { qualifiedName: string }[]
  formats: { name: string }[]
  uniqueSourceLines: number[]
  uniqueState: string
  filteringState: string
  dynamicSelection: boolean
  filters: {
    recordFormat?: string
    action: string
    combination: string
    fieldName?: string
    expression: string
    interpretation: string
    line: number
  }[]
}
const lfPath = computed<LfAccessPath | undefined>(() => {
  if (!detail.value?.lfAccessPathJson) return undefined
  try {
    return JSON.parse(detail.value.lfAccessPathJson)
  } catch {
    return undefined
  }
})
const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskStatus?: AnalysisTaskStatus
  active: boolean
}>()
const canReadRelations = computed(() => checkPermi(['rpglema:relation:query']))
const usable = computed(() => props.taskStatus === 'SUCCESS' || props.taskStatus === 'PARTIAL')
const loading = ref(false)
const models = ref<ModelApi.DbFileModelVO[]>([])
const total = ref(0)
const query = reactive<Omit<ModelApi.DbFileModelPageReqVO, 'taskId'> & { taskId?: RpglemaId }>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  objectType: ''
})
let generation = 0
const clearResults = () => {
  generation++
  models.value = []
  total.value = 0
  clearDetail()
}
const loadModels = async () => {
  if (canReadRelations.value || !props.active || !props.taskId || !usable.value) return
  // Keep the total during paging; zeroing it makes Pagination reset the current page.
  const current = ++generation
  clearDetail()
  loading.value = true
  try {
    const data = await ModelApi.getDbFilePage(props.projectId, { ...query, taskId: props.taskId })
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
  Object.assign(query, { pageNo: 1, keyword: '', objectType: '' })
  loadModels()
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<ModelApi.DbFileModelVO>()
const detailBases = ref<DbFileRelationVO[]>([])
let detailGeneration = 0
let fieldGeneration = 0
const selectedField = ref<ModelApi.DbFieldModelVO>()
const fieldSaved = (updated: ModelApi.DbFieldModelVO) => {
  selectedField.value = updated
  fields.value = fields.value.map((field) =>
    String(field.id) === String(updated.id) ? updated : field
  )
}
const fields = ref<ModelApi.DbFieldModelVO[]>([])
const fieldTotal = ref(0)
const fieldQuery = reactive<PageParam & { keyword?: string }>({
  pageNo: 1,
  pageSize: 20,
  keyword: ''
})
const clearDetail = () => {
  selectedField.value = undefined
  detailGeneration++
  fieldGeneration++
  detailBases.value = []
  detailLoading.value = false
  detailVisible.value = false
  detail.value = undefined
  fields.value = []
  fieldTotal.value = 0
}
const loadFields = async () => {
  if (!detail.value || !props.taskId) return
  const current = generation,
    detailCurrent = detailGeneration,
    fieldCurrent = ++fieldGeneration
  const data = await ModelApi.getDbFields(props.projectId, detail.value.id, {
    ...fieldQuery,
    taskId: props.taskId
  })
  if (
    current !== generation ||
    detailCurrent !== detailGeneration ||
    fieldCurrent !== fieldGeneration ||
    !detailVisible.value
  )
    return
  fields.value = data.list
  fieldTotal.value = data.total
}
const openDetail = async (row: { id: RpglemaId; baseRelations?: DbFileRelationVO[] }) => {
  if (!props.taskId) return
  clearDetail()
  const current = generation,
    detailCurrent = detailGeneration
  detailBases.value = row.baseRelations || []
  detailVisible.value = true
  detailLoading.value = true
  detail.value = undefined
  fields.value = []
  Object.assign(fieldQuery, { pageNo: 1, keyword: '' })
  try {
    const model = await ModelApi.getDbFile(props.projectId, row.id, props.taskId)
    if (current !== generation || detailCurrent !== detailGeneration || !detailVisible.value) return
    detail.value = model
    await loadFields()
  } finally {
    if (current === generation && detailCurrent === detailGeneration) detailLoading.value = false
  }
}
const searchFields = () => {
  fieldQuery.pageNo = 1
  loadFields()
}
const value = (input?: number) => input ?? '-'

watch(
  () => [props.projectId, props.taskId, props.taskStatus],
  () => {
    clearResults()
    loading.value = false
    Object.assign(query, { pageNo: 1, keyword: '', objectType: '' })
    loadModels()
  },
  { immediate: true }
)
watch(
  () => props.active,
  (active) => {
    if (active && !models.value.length) void loadModels()
  }
)
onBeforeUnmount(clearResults)
</script>
