<template>
  <div v-loading="loading">
    <el-alert v-if="!taskId" type="info" :closable="false" title="请先选择一个分析任务。" />
    <el-alert
      v-else-if="summary && summary.state !== 'AVAILABLE'"
      type="warning"
      :closable="false"
      :title="stateText(summary.state)"
    />
    <template v-else-if="summary?.state === 'AVAILABLE'">
      <el-row :gutter="12" class="mb-12px">
        <el-col v-for="item in counters" :key="item.label" :span="4"
          ><el-card shadow="never"><el-statistic :title="item.label" :value="item.value" /></el-card
        ></el-col>
      </el-row>
      <el-form :model="query" inline class="-mb-15px mb-16px">
        <el-form-item label="关键词"
          ><el-input
            v-model="query.keyword"
            clearable
            placeholder="标题或描述"
            @keyup.enter="search"
        /></el-form-item>
        <el-form-item label="分类"
          ><el-select v-model="query.riskCategory" clearable class="!w-150px"
            ><el-option
              v-for="item in categories"
              :key="item"
              :label="categoryText(item)"
              :value="item" /></el-select
        ></el-form-item>
        <el-form-item label="等级"
          ><el-select v-model="query.riskLevel" clearable class="!w-110px"
            ><el-option v-for="item in levels" :key="item" :label="item" :value="item" /></el-select
        ></el-form-item>
        <el-form-item label="状态"
          ><el-select v-model="query.decisionStatus" clearable class="!w-110px"
            ><el-option label="待处置" value="PENDING" /><el-option
              label="已确认"
              value="CONFIRMED" /><el-option label="已忽略" value="IGNORED" /><el-option
              label="已解决"
              value="RESOLVED" /></el-select
        ></el-form-item>
        <el-form-item
          ><el-button type="primary" @click="search">查询</el-button
          ><el-button v-if="canHandle" @click="recalculate">重算分数</el-button></el-form-item
        >
      </el-form>
      <el-table :data="rows" stripe>
        <el-table-column label="#" prop="riskOrdinal" width="70" />
        <el-table-column label="风险" min-width="300"
          ><template #default="scope"
            ><div>{{ scope.row.riskTitle }}</div
            ><div class="text-12px text-gray-500">{{ scope.row.riskDescription }}</div></template
          ></el-table-column
        >
        <el-table-column label="分类" width="120"
          ><template #default="scope">{{
            categoryText(scope.row.riskCategory)
          }}</template></el-table-column
        >
        <el-table-column label="等级" width="100"
          ><template #default="scope"
            ><el-tag :type="levelType(scope.row.effectiveLevel)">{{
              scope.row.effectiveLevel
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="状态" width="100"
          ><template #default="scope"
            ><el-tag :type="statusMeta(scope.row.decisionStatus).type">{{
              statusMeta(scope.row.decisionStatus).label
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="源码行" prop="sourceLine" width="90" />
        <el-table-column label="操作" width="150" fixed="right"
          ><template #default="scope"
            ><el-button link type="primary" @click="openDetail(scope.row)">证据</el-button
            ><el-button v-if="canHandle" link type="primary" @click="openDecision(scope.row)"
              >处置</el-button
            ></template
          ></el-table-column
        >
      </el-table>
      <Pagination
        v-model:page="query.pageNo"
        v-model:limit="query.pageSize"
        :total="total"
        @pagination="loadPage"
      />
    </template>
  </div>
  <el-drawer v-model="detailVisible" title="风险证据" size="55%"
    ><el-descriptions v-if="detail" :column="2" border>
      <el-descriptions-item label="风险编号">{{ detail.riskNo }}</el-descriptions-item
      ><el-descriptions-item label="证据"
        >{{ detail.evidenceType }} /
        <ReferenceText :row="detail" field="evidenceId" :id="detail.evidenceId"
      /></el-descriptions-item>
      <el-descriptions-item label="描述" :span="2">{{
        detail.riskDescription
      }}</el-descriptions-item
      ><el-descriptions-item label="影响" :span="2">{{
        detail.impact || '-'
      }}</el-descriptions-item>
      <el-descriptions-item label="建议" :span="2">{{
        detail.suggestion || '-'
      }}</el-descriptions-item
      ><el-descriptions-item label="原始语句" :span="2">
        <pre>{{ detail.statementText || '-' }}</pre>
      </el-descriptions-item>
    </el-descriptions></el-drawer
  >
  <el-dialog
    v-model="decisionVisible"
    :before-close="decisionEdit.close"
    title="处置风险"
    width="min(520px, 94vw)"
  >
    <el-descriptions v-if="selected" :column="1" border class="mb-12px">
      <el-descriptions-item label="原始风险">{{ selected.riskTitle }}</el-descriptions-item>
      <el-descriptions-item label="原始等级">{{ selected.riskLevel }}</el-descriptions-item>
      <el-descriptions-item label="当前有效等级">{{
        selected.effectiveLevel
      }}</el-descriptions-item>
    </el-descriptions>
    <p class="text-gray-500">调整等级单独保存，原始风险与依据保留。</p>
    <el-form label-width="90px" :disabled="decisionEdit.saving.value">
      <el-form-item label="处置状态"
        ><el-radio-group v-model="decision.decisionStatus"
          ><el-radio value="CONFIRMED">确认</el-radio><el-radio value="IGNORED">忽略</el-radio
          ><el-radio value="RESOLVED">已解决</el-radio></el-radio-group
        ></el-form-item
      >
      <el-form-item label="调整等级"
        ><el-select v-model="decision.manualLevel" clearable
          ><el-option v-for="item in levels" :key="item" :label="item" :value="item" /></el-select
      ></el-form-item>
      <el-form-item label="备注"
        ><el-input v-model="decision.manualRemark" type="textarea" maxlength="1000"
      /></el-form-item> </el-form
    ><template #footer
      ><el-button @click="decisionEdit.close()">取消</el-button
      ><el-button type="primary" :loading="decisionEdit.saving.value" @click="saveDecision"
        >保存</el-button
      ></template
    ></el-dialog
  >
</template>

<script setup lang="ts">
import { useWorkspaceEdit } from './workspaceEdits'
import ReferenceText from './ReferenceText.vue'
import { checkPermi } from '@/utils/permission'
import * as RiskApi from '@/api/rpglema/risk'
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskStatus?: string
  active: boolean
}>()
const message = useMessage(),
  loading = ref(false),
  rows = ref<RiskApi.RiskItem[]>([]),
  total = ref(0)
const summary = ref<RiskApi.RiskSummary>(),
  detail = ref<RiskApi.RiskDetail>(),
  detailVisible = ref(false),
  decisionVisible = ref(false),
  selected = ref<RiskApi.RiskItem>()
const query = reactive<RiskApi.RiskQuery>({
  taskId: '',
  pageNo: 1,
  pageSize: 20,
  riskCategory: '',
  riskLevel: '',
  decisionStatus: '',
  keyword: ''
})
const decision = reactive<RiskApi.RiskDecision>({
  decisionStatus: 'CONFIRMED',
  manualLevel: '',
  manualRemark: ''
})
const categories = [
    'PARSE_COMPLETENESS',
    'DEPENDENCY',
    'DYNAMIC',
    'DATA',
    'LINEAGE',
    'RULE',
    'MIGRATION',
    'TEST'
  ],
  levels = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW']
const canHandle = computed(() => checkPermi(['rpglema:risk:handle']))
const counters = computed(() => [
  { label: '风险分', value: summary.value?.riskScore || 0 },
  { label: '总数', value: summary.value?.riskCount || 0 },
  { label: '严重', value: summary.value?.criticalCount || 0 },
  { label: '高', value: summary.value?.highCount || 0 },
  { label: '待处置', value: summary.value?.pendingCount || 0 },
  { label: '已解决', value: summary.value?.resolvedCount || 0 }
])
const load = async () => {
  if (!props.active || !props.taskId) return
  loading.value = true
  try {
    query.taskId = props.taskId
    summary.value = await RiskApi.getSummary(props.projectId, props.taskId)
    if (summary.value.state === 'AVAILABLE') await loadPage()
    else {
      rows.value = []
      total.value = 0
    }
  } finally {
    loading.value = false
  }
}
const loadPage = async () => {
  const data = await RiskApi.getPage(props.projectId, query)
  rows.value = data.list
  total.value = data.total
}
const search = () => {
  query.pageNo = 1
  loadPage()
}
const openDetail = async (row: RiskApi.RiskItem) => {
  detailVisible.value = true
  detail.value = await RiskApi.getDetail(props.projectId, row.taskId, row.id)
}
const openDecision = (row: RiskApi.RiskItem) => {
  selected.value = row
  decision.decisionStatus =
    row.decisionStatus === 'PENDING'
      ? 'CONFIRMED'
      : (row.decisionStatus as RiskApi.RiskDecision['decisionStatus'])
  decision.manualLevel = row.manualLevel || ''
  decision.manualRemark = row.manualRemark || ''
  decisionVisible.value = true
  decisionEdit.capture()
}
const decisionEdit = useWorkspaceEdit(
  '风险处置',
  decisionVisible,
  () => decision,
  () => saveDecision()
)
const saveDecision = async (): Promise<void> => {
  const row = selected.value,
    projectId = props.projectId
  if (!row || decisionEdit.saving.value) return
  decisionEdit.saving.value = true
  try {
    await RiskApi.handle(projectId, row.taskId, row.id, { ...decision })
    decisionEdit.capture()
    decisionVisible.value = false
    message.success('风险处置已保存')
    await load()
  } finally {
    decisionEdit.saving.value = false
  }
}
const recalculate = async () => {
  if (!props.taskId) return
  await RiskApi.recalculate(props.projectId, props.taskId)
  message.success('风险分已重算')
  await load()
}
const stateText = (state: string) =>
  ({
    TASK_NOT_USABLE: '任务尚未完成，暂不能查看风险。',
    NOT_PUBLISHED: '该任务尚未生成风险快照。',
    UNSUPPORTED_VERSION: '风险快照版本暂不受支持。'
  })[state] || state
const categoryText = (value: string) =>
  ({
    PARSE_COMPLETENESS: '解析完整性',
    DEPENDENCY: '依赖',
    DYNAMIC: '动态行为',
    DATA: '数据操作',
    LINEAGE: '血缘',
    RULE: '业务规则',
    MIGRATION: '迁移',
    TEST: '测试'
  })[value] || value
const levelType = (value: string) =>
  value === 'CRITICAL'
    ? 'danger'
    : value === 'HIGH'
      ? 'warning'
      : value === 'MEDIUM'
        ? 'primary'
        : 'info'
const statusMeta = (value: string) =>
  ({
    PENDING: { label: '待处置', type: 'warning' as const },
    CONFIRMED: { label: '已确认', type: 'danger' as const },
    IGNORED: { label: '已忽略', type: 'info' as const },
    RESOLVED: { label: '已解决', type: 'success' as const }
  })[value] || { label: value, type: 'info' as const }
watch(() => [props.active, props.taskId], load, { immediate: true })
</script>
<style scoped>
pre {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
