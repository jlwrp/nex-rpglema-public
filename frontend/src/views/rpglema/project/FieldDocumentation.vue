<template>
  <el-dialog
    :model-value="!!field"
    :title="`${field?.fieldName || ''} · 字段详情`"
    width="min(720px, 94vw)"
    append-to-body
    :before-close="closeField"
  >
    <template v-if="field">
      <el-alert
        v-if="field.descriptionStatus !== 'PARSED'"
        type="info"
        :closable="false"
        title="此历史快照未解析完整说明；可创建新分析任务获取，人工说明仍可维护。"
        class="mb-12px"
      />
      <el-alert
        v-if="field.inheritanceStatus && field.inheritanceStatus !== 'RESOLVED'"
        type="info"
        :closable="false"
        :title="inheritanceHint"
        class="mb-12px"
      />
      <el-descriptions :column="1" border>
        <el-descriptions-item label="记录格式">{{
          field.recordFormat || '—'
        }}</el-descriptions-item>
        <el-descriptions-item label="结构"
          >类型 {{ field.dataType || '未提供' }} · 长度 {{ field.fieldLength ?? '未提供' }} · 小数位
          {{ field.fieldScale ?? '未提供' }} · {{ field.keyFlag ? '键字段' : '非键字段'
          }}<span v-if="field.keyDirection">
            · {{ field.keyDirection }} · 键序 {{ field.keyOrdinal }}</span
          ></el-descriptions-item
        >
        <el-descriptions-item label="字段声明行">{{
          field.sourceLine ?? '未提供'
        }}</el-descriptions-item>
        <el-descriptions-item label="列标题 · COLHDG"
          >{{ field.columnHeadings?.join(' / ') || '未提供'
          }}<small class="block text-gray-500">{{
            field.metadataSources?.columnHeading
          }}</small></el-descriptions-item
        >
        <el-descriptions-item label="字段描述 · TEXT"
          >{{ field.fieldText || '未提供'
          }}<small class="block text-gray-500">{{
            field.metadataSources?.fieldText
          }}</small></el-descriptions-item
        >
        <el-descriptions-item label="尾随注释"
          ><div class="preserved">{{ field.sourceComment || '无' }}</div></el-descriptions-item
        >
      </el-descriptions>
      <p v-if="field.inheritedObjectName" class="text-gray-500"
        >字段来源：{{ field.inheritedObjectName }} · {{ field.inheritedFieldName }}（{{
          field.inheritedRecordFormat
        }}，行 {{ field.inheritedSourceLine }}）；未单独声明的信息沿用 PF。</p
      >
      <h4
        >字段说明
        <el-tag size="small" :type="field.noteOverridden ? 'warning' : 'info'">{{
          field.noteOverridden
            ? '本字段人工维护'
            : field.metadataSources?.effectiveNote || '未提供默认说明'
        }}</el-tag></h4
      >
      <el-input
        v-model="draft"
        type="textarea"
        :rows="4"
        :maxlength="2048"
        show-word-limit
        :readonly="!canMaintain || saving"
        placeholder="可补充业务含义；保存空白表示人工清空。"
      />
      <p class="text-gray-500"
        >人工维护仅作用于当前任务的此字段，恢复默认时优先取本文件注释，再取关联 PF 说明。修订
        {{ expectedRevision
        }}<span v-if="field.noteUpdatedAt && expectedRevision === (field.noteRevision || 0)">
          · {{ formatDate(field.noteUpdatedAt) }}</span
        ></p
      >
      <p v-if="!canMaintain" class="text-gray-500"
        >维护说明需要相应按钮权限及项目负责人或管理员身份。</p
      >
      <el-alert
        v-if="saveHint"
        class="mb-12px"
        type="warning"
        :closable="false"
        :title="saveHint"
      />
      <el-button
        v-if="needsReconcile && !latestField"
        :disabled="saving"
        class="mb-12px"
        @click="refreshLatest"
        >重新读取最新说明</el-button
      >
      <el-card v-if="latestField" shadow="never" class="mb-12px">
        <p>服务端最新说明 · 修订 {{ latestField.noteRevision || 0 }}</p>
        <div class="preserved">{{ latestField.effectiveNote || '（空白）' }}</div>
        <p>上方保留你的输入，请核对后选择继续编辑。</p>
        <el-button :disabled="saving" @click="adoptRevision">已核对，基于此修订继续编辑</el-button>
      </el-card>
      <div v-if="canMaintain" class="mb-12px">
        <el-button type="primary" :loading="saving" :disabled="needsReconcile" @click="save(false)"
          >保存说明</el-button
        >
        <el-button :disabled="!field.noteOverridden || saving || needsReconcile" @click="save(true)"
          >恢复默认说明</el-button
        >
      </div>
      <details class="mt-16px"
        ><summary>查看解析依据</summary>
        <div v-for="(item, index) in field.descriptionEvidence || []" :key="index" class="mt-12px">
          <b>{{ item.kind }} · 行 {{ item.startLine }}–{{ item.endLine }}</b
          ><pre class="evidence">{{ item.raw }}</pre>
        </div>
        <div v-if="field.fieldOrigin" class="mt-12px"
          ><b>字段映射 · {{ field.fieldOrigin.kind }} · 行 {{ field.fieldOrigin.startLine }}</b
          ><pre class="evidence">{{ field.fieldOrigin.raw }}</pre>
        </div>
        <div
          v-for="(item, index) in field.inheritedEvidence || []"
          :key="`pf-${index}`"
          class="mt-12px"
          ><b
            >PF {{ field.inheritedObjectName }} · {{ item.kind }} · 行 {{ item.startLine }}–{{
              item.endLine
            }}</b
          ><pre class="evidence">{{ item.raw }}</pre>
        </div>
        <p v-if="!field.descriptionEvidence?.length && !field.inheritedEvidence?.length"
          >快照未提供说明依据。</p
        >
      </details>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import { useWorkspaceEdit } from './workspaceEdits'
import { formatDate } from '@/utils/formatTime'
import * as ModelApi from '@/api/rpglema/model'
import type { RpglemaId } from '@/api/rpglema/project'
const props = defineProps<{ projectId: RpglemaId; field?: ModelApi.DbFieldModelVO }>()
const emit = defineEmits<{ close: []; saved: [field: ModelApi.DbFieldModelVO] }>()
const draft = ref('')
const expectedRevision = ref(0)
const latestField = ref<ModelApi.DbFieldModelVO>()
const saveHint = ref('')
const needsReconcile = ref(false)
const adoptRevision = () => {
  if (!latestField.value) return
  needsReconcile.value = false
  expectedRevision.value = latestField.value.noteRevision || 0
  latestField.value = undefined
  saveHint.value = '已保留你的草稿，可继续编辑并保存；尚未提交。'
}
const fieldVisible = computed({
  get: () => !!props.field,
  set: (value) => {
    if (!value) emit('close')
  }
})
const fieldEdit = useWorkspaceEdit(
  '字段说明',
  fieldVisible,
  () => draft.value,
  () => save(false)
)
const saving = fieldEdit.saving
const closeField = async () => {
  await fieldEdit.close()
}
const message = useMessage()
const inheritanceHint = computed(
  () =>
    ({
      HISTORICAL_OR_UNAVAILABLE: '此历史快照没有字段引用依据，请创建新分析任务获取 PF 继承信息。',
      RELATION_PERMISSION_REQUIRED: '继承 PF 说明需要关系查询权限。',
      RELATIONS_UNAVAILABLE: '当前任务未发布关联证据，暂不继承 PF 说明。',
      BASE_UNRESOLVED: '基础 PF 未完整关联，暂不继承说明。',
      FIELD_NOT_FOUND: '基础 PF 中未找到对应字段，保留本文件说明。',
      AMBIGUOUS: '多个 PF 字段符合引用，来源待核对，保留本文件说明。',
      DERIVED: '此字段由表达式派生，不自动沿用单个 PF 字段说明，可手工维护。',
      UNSUPPORTED: '字段引用尚不能确定，保留本文件说明，可手工维护。'
    })[props.field?.inheritanceStatus || ''] || '字段继承来源待核对。'
)
const canMaintain = computed(() => props.field?.canMaintainNote === true)
watch(
  () => props.field,
  (field) => {
    draft.value = field?.effectiveNote || ''
    expectedRevision.value = field?.noteRevision || 0
    latestField.value = undefined
    saveHint.value = ''
    needsReconcile.value = false
    fieldEdit.capture()
  },
  { immediate: true }
)
const refreshLatest = async () => {
  const field = props.field
  if (!field) return
  try {
    const page = await ModelApi.getDbFields(props.projectId, field.dbFileId, {
      taskId: field.taskId,
      keyword: field.fieldName,
      pageNo: 1,
      pageSize: 100
    })
    if (props.field === field) {
      latestField.value = page.list.find((item) => String(item.id) === String(field.id))
      saveHint.value = latestField.value
        ? '已读取服务端最新说明。你的草稿保留在上方，保存前请核对差异。'
        : '未能定位最新字段，输入仍保留；请重新查询字段后核对，勿重复提交。'
    }
  } catch {
    if (props.field === field)
      saveHint.value = '最新说明读取失败，输入仍保留；请检查连接并重新查询后核对。'
  }
}
const save = async (reset: boolean): Promise<void> => {
  const field = props.field
  if (!field || saving.value || needsReconcile.value) return
  saving.value = true
  try {
    const updated = await ModelApi.saveFieldNote(props.projectId, field.dbFileId, field.id, {
      taskId: field.taskId,
      revision: expectedRevision.value,
      reset,
      note: draft.value
    })
    if (props.field === field) {
      draft.value = updated.effectiveNote || ''
      expectedRevision.value = updated.noteRevision || 0
      saveHint.value = ''
      fieldEdit.capture()
      emit('saved', updated)
      message.success(reset ? '已恢复默认说明' : '说明已保存')
    }
  } catch (error) {
    if (props.field === field) {
      saveHint.value = '保存未获确认，输入已保留；正在读取最新说明，请核对后再操作。'
      needsReconcile.value = true
      await refreshLatest()
    }
    throw error
  } finally {
    saving.value = false
  }
}
</script>
<style scoped>
.preserved {
  white-space: pre-wrap;
}
.evidence {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  background: var(--el-fill-color-light);
  padding: 10px;
}
</style>
