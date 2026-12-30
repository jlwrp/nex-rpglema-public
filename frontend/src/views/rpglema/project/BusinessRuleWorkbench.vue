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
        <el-col v-for="item in counters" :key="item.label" :span="6">
          <el-card shadow="never"><el-statistic :title="item.label" :value="item.value" /></el-card>
        </el-col>
      </el-row>
      <el-form :model="query" inline class="-mb-15px mb-16px">
        <el-form-item label="关键词">
          <el-input
            v-model="query.keyword"
            clearable
            placeholder="标题、摘要、字段或对象"
            @keyup.enter="search"
          />
        </el-form-item>
        <el-form-item label="类型">
          <el-select v-model="query.ruleType" clearable class="!w-150px">
            <el-option
              v-for="item in ruleTypes"
              :key="item"
              :label="typeText(item)"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="确定性">
          <el-select v-model="query.certainty" clearable class="!w-120px">
            <el-option label="高" value="HIGH" /><el-option label="中" value="MEDIUM" />
            <el-option label="低" value="LOW" />
          </el-select>
        </el-form-item>
        <el-form-item><el-button type="primary" @click="search">查询</el-button></el-form-item>
      </el-form>
      <el-table :data="rows" stripe>
        <el-table-column label="#" prop="ruleOrdinal" width="70" />
        <el-table-column label="规则" min-width="280">
          <template #default="scope">
            <div>{{ scope.row.manualTitle || scope.row.ruleTitle }}</div>
            <div class="text-12px text-gray-500">{{ scope.row.ruleSummary }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="scope">{{ typeText(scope.row.ruleType) }}</template>
        </el-table-column>
        <el-table-column label="源码行" width="100">
          <template #default="scope">{{ scope.row.startLine }}-{{ scope.row.endLine }}</template>
        </el-table-column>
        <el-table-column label="确定性" prop="certainty" width="90" />
        <el-table-column label="确认状态" width="100">
          <template #default="scope">
            <el-tag :type="decisionMeta(scope.row.decisionStatus).type">
              {{ decisionMeta(scope.row.decisionStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="openDetail(scope.row)">证据</el-button>
            <el-button v-if="canConfirm" link type="primary" @click="openDecision(scope.row)"
              >确认</el-button
            >
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        v-model:page="query.pageNo"
        v-model:limit="query.pageSize"
        :total="total"
        @pagination="loadPage"
      />
    </template>
  </div>

  <el-drawer v-model="detailVisible" title="业务规则证据" size="55%">
    <el-descriptions v-if="detail" :column="2" border>
      <el-descriptions-item label="规则编号">{{ detail.ruleNo }}</el-descriptions-item>
      <el-descriptions-item label="类型">{{ typeText(detail.ruleType) }}</el-descriptions-item>
      <el-descriptions-item label="标题" :span="2">{{
        detail.manualTitle || detail.ruleTitle
      }}</el-descriptions-item>
      <el-descriptions-item label="摘要" :span="2">{{
        detail.manualSummary || detail.ruleSummary
      }}</el-descriptions-item>
      <el-descriptions-item label="条件" :span="2">
        <pre>{{ detail.conditionText || '-' }}</pre>
      </el-descriptions-item>
      <el-descriptions-item label="原始语句" :span="2">
        <pre>{{ detail.statementText || '-' }}</pre>
      </el-descriptions-item>
      <el-descriptions-item label="证据来源">{{ detail.evidenceSource }}</el-descriptions-item>
      <el-descriptions-item label="血缘证据"
        ><ReferenceText :row="detail" field="lineageEvidenceId" :id="detail.lineageEvidenceId"
      /></el-descriptions-item>
    </el-descriptions>
  </el-drawer>

  <el-dialog
    v-model="decisionVisible"
    :before-close="decisionEdit.close"
    title="人工确认业务规则"
    width="min(560px, 94vw)"
  >
    <el-descriptions v-if="selected" :column="1" border class="mb-12px">
      <el-descriptions-item label="原始候选">{{ selected.ruleTitle }}</el-descriptions-item>
      <el-descriptions-item label="原始摘要">{{
        selected.ruleSummary || '未提供'
      }}</el-descriptions-item>
    </el-descriptions>
    <p class="text-gray-500">人工结论单独保存，原始候选与依据保留。</p>
    <el-form label-width="90px" :disabled="decisionEdit.saving.value">
      <el-form-item label="结论">
        <el-radio-group v-model="decision.decisionStatus">
          <el-radio value="CONFIRMED">确认</el-radio><el-radio value="REJECTED">不采纳</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item label="人工标题"
        ><el-input v-model="decision.manualTitle" maxlength="255"
      /></el-form-item>
      <el-form-item label="人工摘要"
        ><el-input v-model="decision.manualSummary" type="textarea" maxlength="1000"
      /></el-form-item>
      <el-form-item label="备注"
        ><el-input v-model="decision.manualRemark" type="textarea" maxlength="1000"
      /></el-form-item>
    </el-form>
    <template #footer
      ><el-button @click="decisionEdit.close()">取消</el-button
      ><el-button type="primary" :loading="decisionEdit.saving.value" @click="saveDecision"
        >保存</el-button
      ></template
    >
  </el-dialog>
</template>

<script setup lang="ts">
import { useWorkspaceEdit } from './workspaceEdits'
import ReferenceText from './ReferenceText.vue'
import { checkPermi } from '@/utils/permission'
import * as RuleApi from '@/api/rpglema/rule'
import type { RpglemaId } from '@/api/rpglema/project'

const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskStatus?: string
  projectCanConfirm: boolean
  active: boolean
}>()
const message = useMessage()
const loading = ref(false),
  rows = ref<RuleApi.BusinessRule[]>([]),
  total = ref(0)
const summary = ref<RuleApi.BusinessRuleSummary>(),
  detail = ref<RuleApi.BusinessRuleDetail>()
const detailVisible = ref(false),
  decisionVisible = ref(false),
  selected = ref<RuleApi.BusinessRule>()
const query = reactive<RuleApi.BusinessRuleQuery>({
  taskId: '',
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  ruleType: '',
  certainty: ''
})
const decision = reactive<RuleApi.BusinessRuleDecision>({
  decisionStatus: 'CONFIRMED',
  manualTitle: '',
  manualSummary: '',
  manualRemark: ''
})
const ruleTypes = ['VALIDATION', 'CALCULATION', 'STATUS', 'EXCEPTION', 'CONDITION', 'DATA_WRITE']
const canConfirm = computed(() => props.projectCanConfirm && checkPermi(['rpglema:rule:confirm']))
const counters = computed(() => [
  { label: '候选', value: summary.value?.candidateCount || 0 },
  { label: '待确认', value: summary.value?.pendingCount || 0 },
  { label: '已确认', value: summary.value?.confirmedCount || 0 },
  { label: '不采纳', value: summary.value?.rejectedCount || 0 }
])
const load = async () => {
  if (!props.active || !props.taskId) return
  loading.value = true
  try {
    query.taskId = props.taskId
    summary.value = await RuleApi.getSummary(props.projectId, props.taskId)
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
  const data = await RuleApi.getPage(props.projectId, query)
  rows.value = data.list
  total.value = data.total
}
const search = () => {
  query.pageNo = 1
  loadPage()
}
const openDetail = async (row: RuleApi.BusinessRule) => {
  detailVisible.value = true
  detail.value = await RuleApi.getDetail(props.projectId, row.taskId, row.id)
}
const openDecision = (row: RuleApi.BusinessRule) => {
  if (!canConfirm.value) return
  selected.value = row
  decision.decisionStatus = row.decisionStatus === 'REJECTED' ? 'REJECTED' : 'CONFIRMED'
  decision.manualTitle = row.manualTitle || ''
  decision.manualSummary = row.manualSummary || ''
  decision.manualRemark = row.manualRemark || ''
  decisionVisible.value = true
  decisionEdit.capture()
}
const decisionEdit = useWorkspaceEdit(
  '业务规则人工确认',
  decisionVisible,
  () => decision,
  () => saveDecision()
)
const saveDecision = async (): Promise<void> => {
  const row = selected.value,
    projectId = props.projectId
  if (!canConfirm.value) throw new Error('当前身份不能确认业务规则')
  if (!row || decisionEdit.saving.value) return
  decisionEdit.saving.value = true
  try {
    await RuleApi.decide(projectId, row.taskId, row.id, { ...decision })
    decisionEdit.capture()
    decisionVisible.value = false
    message.success('业务规则人工确认已保存')
    await load()
  } finally {
    decisionEdit.saving.value = false
  }
}
const stateText = (state: string) =>
  ({
    TASK_NOT_USABLE: '任务尚未完成，暂不能查看业务规则。',
    NOT_PUBLISHED: '该任务尚未生成业务规则候选。',
    UNSUPPORTED_VERSION: '规则快照版本暂不受支持。'
  })[state] || state
const typeText = (type: string) =>
  ({
    VALIDATION: '校验',
    CALCULATION: '计算',
    STATUS: '状态',
    EXCEPTION: '异常',
    CONDITION: '条件',
    DATA_WRITE: '数据写入'
  })[type] || type
const decisionMeta = (status: string) =>
  ({
    CONFIRMED: { label: '已确认', type: 'success' as const },
    REJECTED: { label: '不采纳', type: 'danger' as const },
    PENDING: { label: '待确认', type: 'warning' as const }
  })[status] || { label: status, type: 'info' as const }
watch(() => [props.active, props.taskId], load, { immediate: true })
</script>

<style scoped>
pre {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
