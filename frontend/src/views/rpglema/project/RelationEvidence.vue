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
      title="仅成功或部分完成的任务可以查看关系。"
    />
    <template v-else>
      <el-alert
        v-if="taskStatus === 'PARTIAL'"
        type="warning"
        :closable="false"
        title="当前任务部分完成，以下关系可用但可能不完整；未解析与歧义关系不会被猜测。"
        class="mb-12px"
      />
      <el-tabs v-model="relationTab" @tab-change="changeTab">
        <el-tab-pane label="COPY / INCLUDE" name="copies" />
        <el-tab-pane label="程序调用" name="calls" />
        <el-tab-pane label="文件访问" name="file-accesses" />
      </el-tabs>
      <el-form :model="query" inline class="mb-8px">
        <el-form-item
          :label="
            relationTab === 'copies'
              ? '被引用 COPY 名'
              : relationTab === 'calls'
                ? '被调用名称'
                : '访问对象名'
          "
          ><el-input
            v-model="query.name"
            placeholder="匹配名称片段，不查询来源程序或路径"
            clearable
            @keyup.enter="search"
        /></el-form-item>
        <el-form-item label="解析状态">
          <el-select
            v-model="query.resolutionStatus"
            clearable
            placeholder="全部状态"
            class="!w-180px"
          >
            <el-option label="已关联源码" value="RESOLVED" />
            <el-option label="未关联目标" value="UNRESOLVED" />
            <el-option label="目标有歧义" value="AMBIGUOUS" />
            <el-option v-if="relationTab === 'calls'" label="已识别外部依赖" value="EXTERNAL" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="relationTab === 'calls'" label="调用类型"
          ><el-input v-model="query.callType" clearable @keyup.enter="search"
        /></el-form-item>
        <el-form-item v-if="relationTab === 'file-accesses'" label="访问类型"
          ><el-input v-model="query.accessType" clearable @keyup.enter="search"
        /></el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search"
            ><Icon icon="ep:search" class="mr-5px" />查询</el-button
          >
          <el-button @click="resetSearch">重置</el-button>
        </el-form-item>
      </el-form>

      <p
        >每行是一处直接引用。COPY
        查询只匹配被引用成员名；来源程序、源码路径请使用“依赖与影响分析”选择对象。</p
      >
      <el-table v-loading="loading" :data="rows" stripe>
        <template v-if="relationTab === 'copies'">
          <el-table-column label="引用名" min-width="170"
            ><template #default="scope">{{
              copy(scope.row).referenceName
            }}</template></el-table-column
          >
          <el-table-column label="限定名" min-width="180"
            ><template #default="scope">{{
              copy(scope.row).qualifiedName || '-'
            }}</template></el-table-column
          >
          <el-table-column label="所属程序" min-width="210" show-overflow-tooltip
            ><template #default="{ row }"
              ><ReferenceText
                :row="row"
                field="ownerProgramId"
                :id="copy(row).ownerProgramId" /></template
          ></el-table-column>
          <el-table-column label="目标源码" min-width="210" show-overflow-tooltip
            ><template #default="{ row }"
              ><ReferenceText
                :row="row"
                field="targetSourceFileId"
                :id="copy(row).targetSourceFileId" /></template
          ></el-table-column>
        </template>
        <template v-else-if="relationTab === 'calls'">
          <el-table-column label="调用名" min-width="170"
            ><template #default="scope">{{ call(scope.row).callName }}</template></el-table-column
          >
          <el-table-column label="实际入口" min-width="150"
            ><template #default="scope">{{
              call(scope.row).externalName || '-'
            }}</template></el-table-column
          >
          <el-table-column label="原型绑定" min-width="130"
            ><template #default="scope">{{
              call(scope.row).externalBinding || '-'
            }}</template></el-table-column
          >
          <el-table-column label="原型来源" min-width="220"
            ><template #default="scope"
              >{{ call(scope.row).prototypeSourcePath || '-' }}:{{
                call(scope.row).prototypeLine || '-'
              }}</template
            ></el-table-column
          >
          <el-table-column label="调用分类" width="150"
            ><template #default="scope">{{
              callCategoryLabel(call(scope.row))
            }}</template></el-table-column
          >
          <el-table-column label="调用类型" width="120"
            ><template #default="scope">{{
              call(scope.row).callType || '-'
            }}</template></el-table-column
          >
          <el-table-column label="目标类型" width="120"
            ><template #default="scope">{{
              call(scope.row).targetKind || '-'
            }}</template></el-table-column
          >
          <el-table-column label="目标程序" min-width="210" show-overflow-tooltip
            ><template #default="{ row }"
              ><ReferenceText
                :row="row"
                field="targetProgramId"
                :id="call(row).targetProgramId" /></template
          ></el-table-column>
        </template>
        <template v-else-if="relationTab === 'file-accesses'">
          <el-table-column label="对象名" min-width="170"
            ><template #default="scope">{{
              access(scope.row).objectName
            }}</template></el-table-column
          >
          <el-table-column label="访问类型" width="120"
            ><template #default="scope">{{
              access(scope.row).accessType || '-'
            }}</template></el-table-column
          >
          <el-table-column label="操作" width="120"
            ><template #default="scope">{{
              access(scope.row).operation || '-'
            }}</template></el-table-column
          >
          <el-table-column label="目标文件" min-width="210" show-overflow-tooltip
            ><template #default="{ row }"
              ><ReferenceText
                :row="row"
                field="targetDbFileId"
                :id="access(row).targetDbFileId" /></template
          ></el-table-column>
        </template>
        <el-table-column label="来源源码" min-width="240" show-overflow-tooltip
          ><template #default="{ row }"
            ><ReferenceText :row="row" field="sourceFileId" :id="row.sourceFileId" /></template
        ></el-table-column>
        <el-table-column label="源码行" width="90"
          ><template #default="scope">{{ value(scope.row.sourceLine) }}</template></el-table-column
        >
        <el-table-column label="解析状态" width="125">
          <template #default="scope"
            ><el-tag :type="resolutionType(scope.row.resolutionStatus)">{{
              resolutionLabel(scope.row)
            }}</el-tag></template
          >
        </el-table-column>
        <el-table-column label="候选数" width="90"
          ><template #default="scope">{{
            value(scope.row.candidateCount)
          }}</template></el-table-column
        >
        <el-table-column label="事实序号" width="95"
          ><template #default="scope">{{ value(scope.row.factOrdinal) }}</template></el-table-column
        >
      </el-table>
      <Pagination
        v-model:limit="query.pageSize"
        v-model:page="query.pageNo"
        :total="total"
        @pagination="loadRows"
      />
    </template>
  </div>
</template>

<script setup lang="ts">
import ReferenceText from './ReferenceText.vue'
import type { RpglemaId } from '@/api/rpglema/project'
import type { AnalysisTaskStatus } from '@/api/rpglema/analysis'
import * as RelationApi from '@/api/rpglema/relation'

defineOptions({ name: 'RpglemaRelationEvidence' })
type RelationTab = 'copies' | 'calls' | 'file-accesses'
type RelationRow =
  | RelationApi.CopyRelationVO
  | RelationApi.CallRelationVO
  | RelationApi.FileAccessRelationVO
const props = defineProps<{
  projectId: RpglemaId
  taskId?: RpglemaId
  taskStatus?: AnalysisTaskStatus
  active: boolean
}>()
const usable = computed(() => props.taskStatus === 'SUCCESS' || props.taskStatus === 'PARTIAL')
const relationTab = ref<RelationTab>('copies')
const loading = ref(false)
const rows = ref<RelationRow[]>([])
const total = ref(0)
const query = reactive<Omit<RelationApi.RelationPageReqVO, 'taskId'> & { taskId?: RpglemaId }>({
  pageNo: 1,
  pageSize: 20,
  name: '',
  resolutionStatus: '',
  callType: '',
  accessType: '',
  relationType: ''
})
let generation = 0
const clearResults = () => {
  generation++
  rows.value = []
  total.value = 0
}
const loadRows = async () => {
  if (!props.active || !props.taskId || !usable.value) return
  const current = ++generation
  const params = { ...query, taskId: props.taskId }
  loading.value = true
  try {
    let data: PageResult<RelationRow[]>
    if (relationTab.value === 'copies')
      data = await RelationApi.getCopyPage(props.projectId, params)
    else if (relationTab.value === 'calls')
      data = await RelationApi.getCallPage(props.projectId, params)
    else data = await RelationApi.getFileAccessPage(props.projectId, params)
    if (current !== generation) return
    rows.value = data.list
    total.value = data.total
  } finally {
    if (current === generation) loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  loadRows()
}
const resetSearch = () => {
  Object.assign(query, {
    pageNo: 1,
    name: '',
    resolutionStatus: '',
    callType: '',
    accessType: '',
    relationType: ''
  })
  loadRows()
}
const changeTab = (_name: string | number) => {
  clearResults()
  resetSearch()
}
const copy = (row: RelationRow) => row as RelationApi.CopyRelationVO
const call = (row: RelationRow) => row as RelationApi.CallRelationVO
const access = (row: RelationRow) => row as RelationApi.FileAccessRelationVO
const value = (input?: number) => input ?? '-'
const callCategoryLabel = (row: RelationApi.CallRelationVO) => {
  const category =
    row.callCategory ||
    (row.callType === 'DYNAMIC'
      ? 'DYNAMIC'
      : row.resolutionStatus === 'RESOLVED'
        ? 'LOCAL'
        : 'UNKNOWN_EXTERNAL')
  return (
    (
      {
        LOCAL: '本地调用',
        DYNAMIC: '动态调用',
        SYSTEM: '已识别外部依赖',
        UNKNOWN_EXTERNAL: '未知外部调用'
      } as Record<string, string>
    )[category] || category
  )
}
const resolutionLabel = (row: RelationRow) => {
  if (relationTab.value === 'calls' && call(row).callType === 'DYNAMIC') return '运行时目标未知'
  return (
    (
      {
        RESOLVED: '已关联源码',
        UNRESOLVED: '未关联目标',
        AMBIGUOUS: '目标有歧义',
        EXTERNAL: '系统依赖，无需本地源码'
      } as Record<string, string>
    )[row.resolutionStatus || ''] || '-'
  )
}
const resolutionType = (status?: string) => {
  if (status === 'RESOLVED') return 'success' as const
  if (status === 'AMBIGUOUS') return 'warning' as const
  if (status === 'UNRESOLVED') return 'danger' as const
  return 'info' as const
}

watch(
  () => [props.projectId, props.taskId, props.taskStatus, props.active],
  () => {
    clearResults()
    loading.value = false
    Object.assign(query, {
      pageNo: 1,
      name: '',
      resolutionStatus: '',
      callType: '',
      accessType: '',
      relationType: ''
    })
    loadRows()
  },
  { immediate: true }
)
onBeforeUnmount(clearResults)
</script>
