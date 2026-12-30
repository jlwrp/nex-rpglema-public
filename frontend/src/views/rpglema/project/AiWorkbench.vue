<template>
  <div v-loading="loading">
    <el-alert v-if="!taskId" type="info" :closable="false" title="请先选择一个分析任务。" />
    <template v-else>
      <el-alert :type="status?.enabled ? 'success' : 'info'" :closable="false" :title="statusText" class="mb-12px" />
      <div class="mb-12px"><el-button v-if="canGenerate" type="primary" :disabled="!status?.enabled" @click="dialogVisible = true">生成 AI 建议</el-button><el-button @click="load">刷新</el-button></div>
      <el-table :data="records" stripe><el-table-column label="目标" min-width="150"><template #default="scope">{{ targetLabels[scope.row.targetType] || scope.row.targetType }} / <ReferenceText :row="scope.row" field="targetId" :id="scope.row.targetId" :fallback="scope.row.targetId ? undefined : '该类型全部对象'" /></template></el-table-column>
        <el-table-column label="类型" prop="generationType" width="120" /><el-table-column label="上下文摘要" prop="promptSummary" min-width="240" show-overflow-tooltip />
        <el-table-column label="状态" width="110"><template #default="scope"><el-tag :type="scope.row.generationStatus === 'SUCCESS' ? 'success' : scope.row.generationStatus === 'DISABLED' ? 'info' : 'danger'">{{ scope.row.generationStatus }}</el-tag></template></el-table-column>
        <el-table-column label="人工结论" prop="confirmStatus" width="110" /><el-table-column label="输出/错误" min-width="320" show-overflow-tooltip><template #default="scope">{{ scope.row.outputContent || scope.row.errorMessage || '-' }}</template></el-table-column>
        <el-table-column label="操作" width="190" fixed="right"><template #default="scope"><el-button v-if="canGenerate" link :disabled="!status?.enabled" @click="retry(scope.row)">重试</el-button><el-button v-if="canConfirm && scope.row.generationStatus === 'SUCCESS' && scope.row.confirmStatus === 'PENDING'" link type="primary" @click="confirm(scope.row, 'CONFIRMED')">确认</el-button><el-button v-if="canConfirm && scope.row.generationStatus === 'SUCCESS' && scope.row.confirmStatus === 'PENDING'" link @click="confirm(scope.row, 'IGNORED')">忽略</el-button></template></el-table-column>
      </el-table>
    </template>
  </div>
  <el-dialog v-model="dialogVisible" title="生成 AI 辅助建议" width="560px"><el-form label-width="100px"><el-form-item label="目标类型"><el-select v-model="form.targetType"><el-option v-for="item in targetTypes" :key="item" :label="targetLabels[item]" :value="item" /></el-select></el-form-item><el-form-item label="目标对象"><ObjectReferenceSelect v-model="form.targetId" :project-id="projectId" :task-id="taskId" :kind="form.targetType" placeholder="按名称选择；留空表示该类型全部对象" /></el-form-item><el-form-item label="生成类型"><el-select v-model="form.generationType"><el-option label="摘要" value="SUMMARY" /><el-option label="解释" value="EXPLANATION" /><el-option label="建议" value="SUGGESTION" /></el-select></el-form-item><el-form-item label="事实摘要"><el-input v-model="form.promptSummary" type="textarea" :rows="5" maxlength="2000" show-word-limit /></el-form-item></el-form><template #footer><el-button @click="dialogVisible = false">取消</el-button><el-button type="primary" @click="generate">生成</el-button></template></el-dialog>
</template>
<script setup lang="ts">
import ReferenceText from './ReferenceText.vue'
import ObjectReferenceSelect from './ObjectReferenceSelect.vue'
import { checkPermi } from '@/utils/permission'
import * as AiApi from '@/api/rpglema/ai'
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{ projectId: RpglemaId; taskId?: RpglemaId; active: boolean }>()
const message = useMessage(), loading = ref(false), status = ref<AiApi.AiStatus>(), records = ref<AiApi.AiRecord[]>([]), dialogVisible = ref(false)
const canGenerate = computed(() => checkPermi(['rpglema:ai:generate'])), canConfirm = computed(() => checkPermi(['rpglema:ai:confirm']))
const statusText = computed(() => !status.value ? '正在读取 AI 配置。' : status.value.enabled ? `AI 已启用：${status.value.provider} / ${status.value.model}；所有输出仍需人工确认。` : 'AI 默认关闭；确定性分析、迁移规划和 UAT 不依赖外部模型。')
const targetLabels: Record<string, string> = { PROGRAM: '程序', RULE: '业务规则', RISK: '风险', MIGRATION: '迁移建议', TEST: '测试建议', ROADMAP: '路线图阶段', REPORT: '报告' }
const targetTypes = ['PROGRAM', 'RULE', 'RISK', 'MIGRATION', 'TEST', 'ROADMAP', 'REPORT']
const form = reactive({ targetType: 'PROGRAM', targetId: '', generationType: 'SUMMARY', promptSummary: '' })
const load = async () => { if (!props.active || !props.taskId) return; loading.value = true; try { [status.value, records.value] = await Promise.all([AiApi.getStatus(props.projectId), AiApi.getRecords(props.projectId, props.taskId)]) } finally { loading.value = false } }
const generate = async () => { if (!props.taskId || !form.promptSummary) return message.warning('请填写事实摘要'); await AiApi.generate(props.projectId, { taskId: props.taskId, targetType: form.targetType, targetId: form.targetId || undefined, generationType: form.generationType, promptSummary: form.promptSummary }); dialogVisible.value = false; message.success('AI 尝试已记录'); await load() }
const retry = async (row: AiApi.AiRecord) => { await AiApi.retry(props.projectId, row.id); message.success('重试记录已创建'); await load() }
const confirm = async (row: AiApi.AiRecord, confirmStatus: 'CONFIRMED' | 'IGNORED') => { await AiApi.confirm(props.projectId, row.id, { confirmStatus }); message.success('人工结论已保存'); await load() }
watch(() => [props.active, props.taskId], load, { immediate: true })
</script>
