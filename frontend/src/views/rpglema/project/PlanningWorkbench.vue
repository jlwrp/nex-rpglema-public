<template>
  <div v-loading="loading">
    <el-alert v-if="!taskId" type="info" :closable="false" title="请先选择一个已完成的分析任务。" />
    <template v-else>
      <div class="mb-12px">
        <el-button v-if="canGenerate" type="primary" @click="generate"
          >生成/刷新确定性规划</el-button
        >
        <el-button @click="load">刷新</el-button>
      </div>
      <p class="text-gray-500">补齐当前任务可生成的建议；已有人工调整与确认保留。</p>
      <el-row :gutter="12" class="mb-12px">
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic title="迁移建议" :value="migrationTotal" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"><el-statistic title="测试建议" :value="testTotal" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic title="路线图阶段" :value="snapshot?.stages.length || 0" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"><el-statistic title="路线图事项" :value="itemTotal" /></el-card
        ></el-col>
      </el-row>
      <el-tabs>
        <el-tab-pane label="路线图">
          <el-collapse>
            <el-collapse-item
              v-for="stage in snapshot?.stages || []"
              :key="stage.id"
              :name="stage.id"
            >
              <template #title
                ><b>阶段 {{ stage.stageNo }}：{{ stage.stageName }}</b
                ><el-tag class="ml-8px" size="small">{{ stage.priority }}</el-tag></template
              >
              <p>{{ stage.stageGoal }}</p
              ><p class="text-gray-500">验收：{{ stage.acceptanceCriteria }}</p>
              <div v-if="canManageRoadmap" class="mb-8px"
                ><el-button size="small" @click="openEdit('stage', stage)">编辑</el-button
                ><el-button size="small" @click="setStage(stage, 'IN_PROGRESS')">开始</el-button
                ><el-button size="small" type="success" @click="setStage(stage, 'COMPLETED')"
                  >完成</el-button
                ><el-button size="small" @click="setStage(stage, 'DEFERRED')">延期</el-button></div
              >
              <el-table :data="itemsFor(stage.id)" size="small" stripe>
                <el-table-column label="类别" prop="itemCategory" width="100" /><el-table-column
                  label="类型"
                  prop="itemType"
                  width="110"
                />
                <el-table-column label="事项" prop="itemName" min-width="220" /><el-table-column
                  label="原因"
                  prop="reason"
                  min-width="300"
                  show-overflow-tooltip
                />
                <el-table-column v-if="canManageRoadmap" label="操作" width="70"
                  ><template #default="scope"
                    ><el-button link type="primary" @click="openEdit('item', scope.row)"
                      >编辑</el-button
                    ></template
                  ></el-table-column
                >
              </el-table>
            </el-collapse-item>
          </el-collapse>
          <Pagination
            v-model:page="itemQuery.pageNo"
            v-model:limit="itemQuery.pageSize"
            :total="itemTotal"
            @pagination="loadItems"
          />
        </el-tab-pane>
        <el-tab-pane label="迁移建议">
          <el-table :data="snapshot?.migrations || []" stripe>
            <el-table-column label="来源" prop="sourceName" min-width="160" /><el-table-column
              label="目标层"
              prop="targetLayer"
              width="110"
            />
            <el-table-column
              label="目标类"
              prop="targetClassName"
              min-width="180"
            /><el-table-column
              label="建议"
              prop="suggestionContent"
              min-width="360"
              show-overflow-tooltip
            />
            <el-table-column label="置信度" prop="confidence" width="100" />
            <el-table-column label="状态" prop="confirmStatus" width="100" /><el-table-column
              v-if="canManageMigration"
              label="操作"
              width="180"
              ><template #default="scope"
                ><el-button link type="primary" @click="openEdit('migration', scope.row)"
                  >编辑</el-button
                ><el-button link type="primary" @click="confirmMigration(scope.row, 'CONFIRMED')"
                  >确认</el-button
                ><el-button link @click="confirmMigration(scope.row, 'IGNORED')"
                  >忽略</el-button
                ></template
              ></el-table-column
            >
          </el-table>
          <Pagination
            v-model:page="migrationQuery.pageNo"
            v-model:limit="migrationQuery.pageSize"
            :total="migrationTotal"
            @pagination="loadMigrations"
          />
        </el-tab-pane>
        <el-tab-pane label="测试建议">
          <el-table :data="snapshot?.tests || []" stripe>
            <el-table-column label="编号" prop="caseNo" min-width="190" /><el-table-column
              label="类型"
              prop="caseType"
              width="150"
            />
            <el-table-column label="用例" prop="caseName" min-width="220" /><el-table-column
              label="目标"
              prop="testObjective"
              min-width="320"
              show-overflow-tooltip
            />
            <el-table-column label="优先级" prop="priority" width="90" />
            <el-table-column label="状态" prop="confirmStatus" width="100" /><el-table-column
              v-if="canManageTest"
              label="操作"
              width="180"
              ><template #default="scope"
                ><el-button link type="primary" @click="openEdit('test', scope.row)">编辑</el-button
                ><el-button link type="primary" @click="confirmTest(scope.row, 'CONFIRMED')"
                  >确认</el-button
                ><el-button link @click="confirmTest(scope.row, 'IGNORED')"
                  >忽略</el-button
                ></template
              ></el-table-column
            >
          </el-table>
          <Pagination
            v-model:page="testQuery.pageNo"
            v-model:limit="testQuery.pageSize"
            :total="testTotal"
            @pagination="loadTests"
          />
        </el-tab-pane>
        <el-tab-pane label="对象标签">
          <div class="mb-12px"
            ><el-button v-if="canManageTag" type="primary" @click="openTag()"
              >新增标签</el-button
            ></div
          >
          <el-table :data="tags" stripe
            ><el-table-column label="对象类型" prop="objectType" width="110" /><el-table-column
              label="对象"
              prop="objectName"
              min-width="180"
            />
            <el-table-column label="标签" prop="tagType" width="150" /><el-table-column
              label="值"
              prop="tagValue"
              min-width="160"
            /><el-table-column label="备注" prop="remark" min-width="220" />
            <el-table-column v-if="canManageTag" label="操作" width="120"
              ><template #default="scope"
                ><el-button link type="primary" @click="openTag(scope.row)">编辑</el-button
                ><el-button link type="danger" @click="removeTag(scope.row)"
                  >删除</el-button
                ></template
              ></el-table-column
            >
          </el-table>
          <Pagination
            v-model:page="tagQuery.pageNo"
            v-model:limit="tagQuery.pageSize"
            :total="tagTotal"
            @pagination="loadTags"
          />
        </el-tab-pane>
      </el-tabs>
    </template>
  </div>
  <el-dialog
    v-model="tagVisible"
    :before-close="tagSession.close"
    :title="tagId ? '编辑任务对象标签' : '新增任务对象标签'"
    width="min(520px, 94vw)"
  >
    <el-form label-width="90px" :disabled="tagSession.saving.value"
      ><el-form-item label="对象类型"
        ><el-select v-model="tag.objectType" :disabled="!!tagId"
          ><el-option label="程序" value="PROGRAM" /><el-option
            label="数据库文件"
            value="DB_FILE" /><el-option label="COPY" value="COPY" /><el-option
            label="模块"
            value="MODULE" /></el-select
      ></el-form-item>
      <el-form-item
        v-if="!tagId && (tag.objectType === 'PROGRAM' || tag.objectType === 'DB_FILE')"
        label="对象"
        ><ObjectReferenceSelect
          v-model="tag.objectId"
          :project-id="projectId"
          :task-id="taskId"
          :kind="tag.objectType"
          @selected="(item) => (tag.objectName = item?.name || '')"
      /></el-form-item>
      <el-form-item label="对象名称"
        ><el-input
          v-model="tag.objectName"
          :readonly="!!tagId || tag.objectType === 'PROGRAM' || tag.objectType === 'DB_FILE'"
          maxlength="128" /></el-form-item
      ><el-form-item label="标签"><el-input v-model="tag.tagType" maxlength="32" /></el-form-item>
      <el-form-item label="值"><el-input v-model="tag.tagValue" maxlength="255" /></el-form-item
      ><el-form-item label="备注"
        ><el-input v-model="tag.remark" type="textarea" maxlength="1000" /></el-form-item
    ></el-form>
    <template #footer
      ><el-button @click="tagSession.close()">取消</el-button
      ><el-button type="primary" :loading="tagSession.saving.value" @click="saveTag"
        >保存</el-button
      ></template
    >
  </el-dialog>
  <el-dialog
    v-model="editVisible"
    :before-close="editSession.close"
    :title="editTitle"
    width="min(720px, 94vw)"
  >
    <el-form label-width="110px" :disabled="editSession.saving.value">
      <template v-if="editKind === 'migration'">
        <el-form-item label="目标包"
          ><el-input v-model="edit.targetPackage" maxlength="255"
        /></el-form-item>
        <el-form-item label="目标类"
          ><el-input v-model="edit.targetClassName" maxlength="128"
        /></el-form-item>
        <el-form-item label="目标方法"
          ><el-input v-model="edit.targetMethodName" maxlength="128"
        /></el-form-item>
        <el-form-item label="迁移建议"
          ><el-input
            v-model="edit.suggestionContent"
            type="textarea"
            :rows="4"
            maxlength="12000"
            show-word-limit
        /></el-form-item>
        <el-form-item label="代码草案"
          ><el-input
            v-model="edit.codeSnippet"
            type="textarea"
            :rows="5"
            maxlength="12000"
            show-word-limit
        /></el-form-item>
        <el-form-item label="风险说明"
          ><el-input v-model="edit.riskNote" type="textarea" maxlength="2000"
        /></el-form-item>
      </template>
      <template v-else-if="editKind === 'test'">
        <el-form-item label="用例名称"
          ><el-input v-model="edit.caseName" maxlength="255"
        /></el-form-item>
        <el-form-item label="优先级"
          ><el-select v-model="edit.priority"
            ><el-option label="高" value="HIGH" /><el-option label="中" value="MEDIUM" /><el-option
              label="低"
              value="LOW" /></el-select
        ></el-form-item>
        <el-form-item label="测试目标"
          ><el-input v-model="edit.testObjective" type="textarea" maxlength="2000"
        /></el-form-item>
        <el-form-item label="前置条件"
          ><el-input v-model="edit.precondition" type="textarea" maxlength="2000"
        /></el-form-item>
        <el-form-item label="输入数据"
          ><el-input v-model="edit.inputData" type="textarea" :rows="3" maxlength="12000"
        /></el-form-item>
        <el-form-item label="测试步骤"
          ><el-input v-model="edit.testSteps" type="textarea" :rows="4" maxlength="12000"
        /></el-form-item>
        <el-form-item label="预期结果"
          ><el-input v-model="edit.expectedResult" type="textarea" :rows="4" maxlength="12000"
        /></el-form-item>
        <el-form-item label="来源依据"
          ><el-input v-model="edit.sourceBasis" type="textarea" maxlength="2000"
        /></el-form-item>
      </template>
      <template v-else-if="editKind === 'stage'">
        <el-form-item label="阶段名称"
          ><el-input v-model="edit.stageName" maxlength="128"
        /></el-form-item>
        <el-form-item label="阶段目标"
          ><el-input v-model="edit.stageGoal" type="textarea" maxlength="2000"
        /></el-form-item>
        <el-form-item label="优先级"
          ><el-select v-model="edit.priority"
            ><el-option label="高" value="HIGH" /><el-option label="中" value="MEDIUM" /><el-option
              label="低"
              value="LOW" /></el-select
        ></el-form-item>
        <el-form-item label="预期产物"
          ><el-input v-model="edit.expectedOutput" type="textarea" maxlength="2000"
        /></el-form-item>
        <el-form-item label="验收标准"
          ><el-input v-model="edit.acceptanceCriteria" type="textarea" maxlength="2000"
        /></el-form-item>
      </template>
      <template v-else>
        <el-form-item label="所属阶段"
          ><el-select v-model="edit.stageId"
            ><el-option
              v-for="stage in snapshot?.stages || []"
              :key="stage.id"
              :label="`${stage.stageNo}. ${stage.stageName}`"
              :value="stage.id" /></el-select
        ></el-form-item>
        <el-form-item label="分类"
          ><el-select v-model="edit.itemCategory"
            ><el-option label="普通" value="NORMAL" /><el-option
              label="试点"
              value="PILOT" /><el-option label="暂缓" value="DEFERRED" /></el-select
        ></el-form-item>
        <el-form-item label="事项名称"
          ><el-input v-model="edit.itemName" maxlength="255"
        /></el-form-item>
        <el-form-item label="事项说明"
          ><el-input v-model="edit.itemDescription" type="textarea" maxlength="2000"
        /></el-form-item>
        <el-form-item label="优先级"
          ><el-select v-model="edit.priority"
            ><el-option label="高" value="HIGH" /><el-option label="中" value="MEDIUM" /><el-option
              label="低"
              value="LOW" /></el-select
        ></el-form-item>
        <el-form-item label="安排原因"
          ><el-input v-model="edit.reason" type="textarea" maxlength="2000"
        /></el-form-item>
      </template>
      <el-form-item label="人工备注"
        ><el-input v-model="edit.manualRemark" type="textarea" maxlength="1000"
      /></el-form-item>
    </el-form>
    <template #footer
      ><el-button @click="editSession.close()">取消</el-button
      ><el-button type="primary" :loading="editSession.saving.value" @click="saveEdit"
        >保存调整</el-button
      ></template
    >
  </el-dialog>
</template>
<script setup lang="ts">
import { useWorkspaceEdit } from './workspaceEdits'
import ObjectReferenceSelect from './ObjectReferenceSelect.vue'
import { checkPermi } from '@/utils/permission'
import * as PlanningApi from '@/api/rpglema/planning'
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{
  projectId: RpglemaId
  projectCanEdit: boolean
  taskId?: RpglemaId
  basePackage?: string
  active: boolean
}>()
const message = useMessage(),
  loading = ref(false),
  snapshot = ref<PlanningApi.PlanningSnapshot>(),
  tags = ref<PlanningApi.ObjectTag[]>([])
const migrationQuery = reactive<PlanningApi.PlanningPageQuery>({
  taskId: '',
  pageNo: 1,
  pageSize: 20
})
const testQuery = reactive<PlanningApi.PlanningPageQuery>({ taskId: '', pageNo: 1, pageSize: 20 })
const itemQuery = reactive<PlanningApi.PlanningPageQuery>({ taskId: '', pageNo: 1, pageSize: 50 })
const tagQuery = reactive<PlanningApi.PlanningPageQuery>({ taskId: '', pageNo: 1, pageSize: 20 })
const migrationTotal = ref(0),
  testTotal = ref(0),
  itemTotal = ref(0),
  tagTotal = ref(0)
const canGenerate = computed(
  () =>
    checkPermi(['rpglema:migration:manage']) &&
    checkPermi(['rpglema:test:manage']) &&
    checkPermi(['rpglema:roadmap:manage'])
)
const canManageMigration = computed(() => checkPermi(['rpglema:migration:manage']))
const canManageTest = computed(() => checkPermi(['rpglema:test:manage']))
const canManageRoadmap = computed(() => checkPermi(['rpglema:roadmap:manage']))
const canManageTag = computed(() => props.projectCanEdit && checkPermi(['rpglema:tag:manage']))
const itemsFor = (stageId: RpglemaId) =>
  snapshot.value?.items.filter((item) => item.stageId === stageId) || []
const loadMigrations = async () => {
  const data = await PlanningApi.getMigrationPage(props.projectId, migrationQuery)
  migrationTotal.value = data.total
  if (snapshot.value) snapshot.value.migrations = data.list
}
const loadTests = async () => {
  const data = await PlanningApi.getTestPage(props.projectId, testQuery)
  testTotal.value = data.total
  if (snapshot.value) snapshot.value.tests = data.list
}
const loadItems = async () => {
  const data = await PlanningApi.getItemPage(props.projectId, itemQuery)
  itemTotal.value = data.total
  if (snapshot.value) snapshot.value.items = data.list
}
const loadTags = async () => {
  const data = await PlanningApi.getTags(props.projectId, tagQuery)
  tags.value = data.list
  tagTotal.value = data.total
}
const load = async () => {
  if (!props.active || !props.taskId) return
  loading.value = true
  try {
    migrationQuery.taskId = props.taskId
    testQuery.taskId = props.taskId
    itemQuery.taskId = props.taskId
    tagQuery.taskId = props.taskId
    const [baseSnapshot, tagRows, migrations, tests, items] = await Promise.all([
      PlanningApi.getSnapshot(props.projectId, props.taskId),
      PlanningApi.getTags(props.projectId, tagQuery),
      PlanningApi.getMigrationPage(props.projectId, migrationQuery),
      PlanningApi.getTestPage(props.projectId, testQuery),
      PlanningApi.getItemPage(props.projectId, itemQuery)
    ])
    snapshot.value = {
      ...baseSnapshot,
      migrations: migrations.list,
      tests: tests.list,
      items: items.list
    }
    tags.value = tagRows.list
    tagTotal.value = tagRows.total
    migrationTotal.value = migrations.total
    testTotal.value = tests.total
    itemTotal.value = items.total
  } finally {
    loading.value = false
  }
}
const generate = async () => {
  if (!props.taskId) return
  const result = await PlanningApi.generate(props.projectId, props.taskId, props.basePackage)
  message.success(
    `新增迁移建议 ${result.migrationCount}、测试建议 ${result.testCount}、路线图事项 ${result.roadmapItemCount}`
  )
  await load()
}
const tagVisible = ref(false),
  tagId = ref<RpglemaId>(),
  tag = reactive({
    objectType: 'PROGRAM',
    objectId: '',
    objectName: '',
    tagType: '',
    tagValue: '',
    remark: ''
  })
const openTag = (row?: PlanningApi.ObjectTag) => {
  tagId.value = row?.id
  Object.assign(tag, {
    objectType: row?.objectType ?? 'PROGRAM',
    objectId: row?.objectId ?? '',
    objectName: row?.objectName ?? '',
    tagType: row?.tagType ?? '',
    tagValue: row?.tagValue ?? '',
    remark: row?.remark ?? ''
  })
  tagVisible.value = true
  tagSession.capture()
}
const tagSession = useWorkspaceEdit(
  '对象标签',
  tagVisible,
  () => tag,
  () => saveTag()
)
const saveTag = async (): Promise<void> => {
  if (tagSession.saving.value) return
  if (!props.taskId || !tag.objectName || !tag.tagType)
    return message.warning('请填写对象名称和标签')
  tagSession.saving.value = true
  try {
    const payload: PlanningApi.ObjectTagSave = {
      taskId: props.taskId,
      objectType: tag.objectType,
      objectId: tag.objectId || undefined,
      objectName: tag.objectName,
      tagType: tag.tagType,
      tagValue: tag.tagValue || undefined,
      remark: tag.remark || undefined
    }
    if (tagId.value) await PlanningApi.updateTag(props.projectId, tagId.value, payload)
    else await PlanningApi.createTag(props.projectId, payload)
    tagSession.capture()
    tagVisible.value = false
    message.success('标签已保存')
    await load()
  } finally {
    tagSession.saving.value = false
  }
}
const removeTag = async (row: PlanningApi.ObjectTag) => {
  await message.confirm(`确认删除 ${row.objectName} 的 ${row.tagType} 标签吗？`)
  await PlanningApi.deleteTag(props.projectId, row.id)
  await load()
}
const confirmMigration = async (
  row: PlanningApi.MigrationItem,
  status: 'CONFIRMED' | 'IGNORED'
) => {
  await PlanningApi.confirmMigration(props.projectId, row.id, status)
  message.success('迁移建议结论已保存')
  await load()
}
const confirmTest = async (row: PlanningApi.TestItem, status: 'CONFIRMED' | 'IGNORED') => {
  await PlanningApi.confirmTest(props.projectId, row.id, status)
  message.success('测试建议结论已保存')
  await load()
}
const setStage = async (
  row: PlanningApi.RoadmapStage,
  status: 'IN_PROGRESS' | 'COMPLETED' | 'DEFERRED'
) => {
  await PlanningApi.updateStage(props.projectId, row.id, {
    stageStatus: status,
    confirmStatus: 'CONFIRMED'
  })
  message.success('路线图阶段已更新')
  await load()
}
type EditKind = 'migration' | 'test' | 'stage' | 'item'
const editVisible = ref(false),
  editKind = ref<EditKind>('migration'),
  editId = ref<RpglemaId>(),
  edit = reactive<Record<string, string | number | undefined>>({})
const editTitle = computed(
  () =>
    ({
      migration: '编辑迁移建议',
      test: '编辑测试建议',
      stage: '编辑路线图阶段',
      item: '编辑路线图事项'
    })[editKind.value]
)
const openEdit = (
  kind: EditKind,
  row:
    | PlanningApi.MigrationItem
    | PlanningApi.TestItem
    | PlanningApi.RoadmapStage
    | PlanningApi.RoadmapItem
) => {
  editKind.value = kind
  editId.value = row.id
  Object.keys(edit).forEach((key) => delete edit[key])
  Object.assign(edit, row)
  editVisible.value = true
  editSession.capture()
}
const editSession = useWorkspaceEdit(
  '人工调整',
  editVisible,
  () => edit,
  () => saveEdit()
)
const saveEdit = async (): Promise<void> => {
  if (editSession.saving.value) return
  const id = editId.value,
    payload = { ...edit }
  if (!id) return
  editSession.saving.value = true
  try {
    if (editKind.value === 'migration')
      await PlanningApi.updateMigration(props.projectId, id, payload)
    else if (editKind.value === 'test') await PlanningApi.updateTest(props.projectId, id, payload)
    else if (editKind.value === 'stage') await PlanningApi.updateStage(props.projectId, id, payload)
    else await PlanningApi.updateItem(props.projectId, id, payload)
    editSession.capture()
    editVisible.value = false
    message.success('人工调整已保存')
    await load()
  } finally {
    editSession.saving.value = false
  }
}
watch(() => [props.active, props.taskId], load, { immediate: true })
</script>
