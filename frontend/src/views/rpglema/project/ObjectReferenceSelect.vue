<template>
  <div>
    <ObjectReferenceSelect v-if="kind === 'FIELD'" v-model="dbFileId" :project-id="projectId" :task-id="taskId" kind="DB_FILE" placeholder="先选择字段所属文件" />
    <el-select
      v-model="selection" filterable remote clearable :remote-method="search" :loading="loading"
      :disabled="!allowed || !taskId || (kind === 'FIELD' && !dbFileId)" :placeholder="allowed ? placeholder : '需要对应对象的查询权限'"
      class="w-100%" @visible-change="onVisible" @change="onSelected">
      <el-option v-if="selectedLabel && selection && !options.some(item => String(item.id) === selection)" :value="selection" :label="selectedLabel" />
      <el-option v-for="item in visibleOptions" :key="String(item.id)" :value="String(item.id)" :label="item.label" />
      <template #footer>
        <span>{{ error || `已载入 ${options.length} / ${total} 个对象` }}</span>
        <span v-if="localSearch">；搜索当前已载入对象</span>
        <el-button v-if="options.length < total" link :disabled="loading" @click="loadMore">加载更多</el-button>
        <el-button v-if="error" link @click="search(keyword)">重试</el-button>
      </template>
    </el-select>
  </div>
</template>
<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import type { RpglemaId } from '@/api/rpglema/project'
import * as Model from '@/api/rpglema/model'
import * as Rule from '@/api/rpglema/rule'
import * as Risk from '@/api/rpglema/risk'
import * as Planning from '@/api/rpglema/planning'
import * as Report from '@/api/rpglema/report'
defineOptions({ name: 'ObjectReferenceSelect' })
const props = withDefaults(defineProps<{ modelValue?: RpglemaId; projectId: RpglemaId; taskId?: RpglemaId; kind: string; placeholder?: string; selectedLabel?: string }>(), { placeholder: '按名称搜索并选择对象' })
const emit = defineEmits<{ 'update:modelValue': [value: string]; selected: [value?: { id: RpglemaId; label: string; name: string }] }>()
const selection = computed({ get: () => props.modelValue == null ? '' : String(props.modelValue), set: value => emit('update:modelValue', value || '') })
const permissions: Record<string, string> = { PROGRAM: 'model:query', DB_FILE: 'model:query', FIELD: 'model:query', RULE: 'rule:query', RISK: 'risk:query', MIGRATION: 'migration:query', TEST: 'test:query', ROADMAP: 'roadmap:query', REPORT: 'report:query' }
const allowed = computed(() => !!permissions[props.kind] && checkPermi([`rpglema:${permissions[props.kind]}`]))
const localSearch = computed(() => ['MIGRATION', 'TEST', 'ROADMAP', 'REPORT'].includes(props.kind))
const options = ref<{ id: RpglemaId; label: string; name: string }[]>([])
const visibleOptions = computed(() => localSearch.value ? options.value.filter(i => i.label.toLowerCase().includes(keyword.value.toLowerCase())) : options.value)
const loading = ref(false), error = ref(''), total = ref(0), keyword = ref(''), pageNo = ref(1), dbFileId = ref('')
let generation = 0
const load = async (append = false) => {
  const current = ++generation
  if (!allowed.value || !props.taskId || props.kind === 'FIELD' && !dbFileId.value) return
  loading.value = true; error.value = ''
  try {
    const params = { taskId: props.taskId, pageNo: pageNo.value, pageSize: 100 }
    let rows: { id: RpglemaId; label: string; name: string }[] = [], count = 0
    if (props.kind === 'PROGRAM') {
      const data = await Model.getProgramPage(props.projectId, { ...params, keyword: keyword.value })
      rows = data.list.map(i => ({ id: i.id, name: i.programName, label: `${i.programName} · ${i.sourceRelativePath || i.programType || ''}` })); count = data.total
    } else if (props.kind === 'DB_FILE') {
      const data = await Model.getDbFilePage(props.projectId, { ...params, keyword: keyword.value })
      rows = data.list.map(i => ({ id: i.id, name: i.objectName, label: `${i.objectName} · ${i.referenceNames?.sourceFileId || i.objectType || ''}` })); count = data.total
    } else if (props.kind === 'FIELD') {
      const data = await Model.getDbFields(props.projectId, dbFileId.value, { ...params, keyword: keyword.value })
      rows = data.list.map(i => ({ id: i.id, name: i.fieldName, label: `${i.fieldName} · ${i.recordFormat || ''} · 行 ${i.sourceLine || '-'}` })); count = data.total
    } else if (props.kind === 'RULE') {
      const data = await Rule.getPage(props.projectId, { ...params, keyword: keyword.value })
      rows = data.list.map(i => ({ id: i.id, name: i.manualTitle || i.ruleTitle, label: `${i.ruleNo} · ${i.manualTitle || i.ruleTitle}` })); count = data.total
    } else if (props.kind === 'RISK') {
      const data = await Risk.getPage(props.projectId, { ...params, keyword: keyword.value })
      rows = data.list.map(i => ({ id: i.id, name: i.riskTitle, label: `${i.riskNo} · ${i.riskTitle}` })); count = data.total
    } else if (props.kind === 'MIGRATION') {
      const data = await Planning.getMigrationPage(props.projectId, params)
      rows = data.list.map(i => ({ id: i.id, name: i.sourceName, label: `${i.suggestionNo} · ${i.sourceName}` })); count = data.total
    } else if (props.kind === 'TEST') {
      const data = await Planning.getTestPage(props.projectId, params)
      rows = data.list.map(i => ({ id: i.id, name: i.caseName, label: `${i.caseNo} · ${i.caseName}` })); count = data.total
    } else if (props.kind === 'ROADMAP') {
      const data = await Planning.getSnapshot(props.projectId, props.taskId)
      rows = data.stages.map(i => ({ id: i.id, name: i.stageName, label: `阶段 ${i.stageNo} · ${i.stageName}` })); count = rows.length
    } else if (props.kind === 'REPORT') {
      const data = await Report.getReportPage(props.projectId, params)
      rows = data.list.map(i => ({ id: i.id, name: i.reportName, label: `${i.reportNo} · ${i.reportName}` })); count = data.total
    }
    if (current !== generation) return
    options.value = append ? [...options.value, ...rows] : rows; total.value = count
  } catch { if (current === generation) error.value = '对象列表读取失败' }
  finally { if (current === generation) loading.value = false }
}
const search = (text: string) => { keyword.value = text; if (localSearch.value && options.value.length) return; pageNo.value = 1; void load() }
const onVisible = (visible: boolean) => { if (visible && !options.value.length) void load() }
const onSelected = (value: string) => emit('selected', options.value.find(i => String(i.id) === value))
const loadMore = async () => { pageNo.value++; await load(true); if (error.value) pageNo.value-- }
watch(() => [props.projectId, props.taskId, props.kind, dbFileId.value], () => {
  generation++; options.value = []; total.value = 0; pageNo.value = 1; keyword.value = ''; loading.value = false; error.value = ''
  selection.value = ''; emit('selected', undefined)
  void load()
})
</script>
