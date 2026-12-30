<template>
  <div v-loading="loading">
    <el-alert
      type="info"
      :closable="false"
      title="这里展示文件声明的结构。显示和打印文件不是数据库表；绑定导出不代表过程实现或运行时绑定已经验证。"
      class="mb-12px"
    />
    <el-empty v-if="!taskId" description="请先选择分析任务" />
    <template v-else>
      <el-button class="mb-12px" @click="load">刷新结构</el-button>
      <el-alert
        v-if="result?.truncated"
        type="warning"
        :closable="false"
        title="当前最多展示 100 个文件，结果已截断。"
      />
      <el-alert
        v-if="result && result.state !== 'AVAILABLE'"
        type="warning"
        :closable="false"
        title="任务尚未完成，结构暂不可用。"
      />
      <el-table
        :data="result?.files || []"
        highlight-current-row
        row-key="sourceFileId"
        @row-click="select"
      >
        <el-table-column label="文件 / 路径" min-width="280">
          <template #default="{ row }"
            ><div>{{ row.name }}</div
            ><small>{{ row.path || '旧任务未记录结构，请创建新分析任务' }}</small></template
          >
        </el-table-column>
        <el-table-column label="类型" width="140"
          ><template #default="{ row }">{{ typeLabel(row.type) }}</template></el-table-column
        >
        <el-table-column label="解析版本" prop="parserVersion" width="120" />
        <el-table-column label="状态" min-width="150"
          ><template #default="{ row }">{{ stateLabel(row.state) }}</template></el-table-column
        >
      </el-table>
      <el-empty
        v-if="result?.state === 'AVAILABLE' && !result.files.length"
        description="该任务没有可展示的显示、打印或绑定结构；旧任务请重新分析。"
      />
      <el-card v-if="selected" class="mt-12px" shadow="never">
        <template #header>{{ selected.path || selected.name }}</template>
        <el-alert
          v-if="selected.state === 'REANALYSIS_REQUIRED'"
          type="warning"
          :closable="false"
          title="历史任务没有本次结构证据，请创建新任务；历史结果不会被补写。"
        />
        <el-alert
          v-if="selected.truncated"
          type="warning"
          :closable="false"
          title="该文件每类证据最多展示 250 条，结果已截断。"
        />
        <template v-if="selected.facts">
          <template v-if="selected.type !== 'BND'">
            <h4>记录格式</h4>
            <el-table :data="selected.facts.records" max-height="260">
              <el-table-column prop="name" label="名称" min-width="150" /><el-table-column
                prop="description"
                label="说明"
                min-width="220"
              /><el-table-column prop="line" label="源码行" width="90" />
            </el-table>
            <h4>字段声明</h4>
            <el-table :data="selected.facts.fields" max-height="460">
              <el-table-column prop="recordFormat" label="记录格式" min-width="130" />
              <el-table-column prop="name" label="字段" min-width="130" />
              <el-table-column prop="description" label="说明" min-width="180" />
              <el-table-column label="长度 / 小数位" width="135"
                ><template #default="{ row }"
                  >{{ row.length ?? '未声明' }} / {{ row.scale ?? '-' }}</template
                ></el-table-column
              >
              <el-table-column prop="dataType" label="类型码" width="80" />
              <el-table-column label="使用方式" width="120"
                ><template #default="{ row }">{{
                  usageLabel(row.usage)
                }}</template></el-table-column
              >
              <el-table-column prop="reference" label="引用声明（未自动解析）" min-width="190" />
              <el-table-column label="条件控制" width="155"
                ><template #default="{ row }">{{
                  row.conditional ? '有指示器，行为待核对' : '-'
                }}</template></el-table-column
              >
              <el-table-column prop="line" label="源码行" width="90" />
            </el-table>
          </template>
          <template v-else>
            <h4>绑定接口声明</h4>
            <el-table :data="selected.facts.bindings" max-height="460">
              <el-table-column prop="kind" label="声明类型" min-width="140" /><el-table-column
                prop="value"
                label="签名 / 导出符号（保留大小写）"
                min-width="260"
              /><el-table-column prop="level" label="版本层级" width="130" /><el-table-column
                prop="line"
                label="源码行"
                width="90"
              />
            </el-table>
          </template>
        </template>
        <el-table
          v-if="selected.diagnostics.length"
          :data="selected.diagnostics"
          class="mt-12px"
          max-height="220"
        >
          <el-table-column prop="code" label="待核对的解析诊断" min-width="240" /><el-table-column
            prop="line"
            label="源码行"
            width="90"
          />
        </el-table>
      </el-card>
    </template>
  </div>
</template>
<script setup lang="ts">
import { getFileStructures } from '@/api/rpglema/file-structures'
import type { FileStructureEntry, FileStructureResult } from '@/api/rpglema/file-structures'
import type { RpglemaId } from '@/api/rpglema/project'

const props = defineProps<{ projectId: RpglemaId; taskId?: RpglemaId; active: boolean }>()
const loading = ref(false)
const result = ref<FileStructureResult>()
const selectedId = ref('')
let generation = 0
const selected = computed(() =>
  result.value?.files.find((row) => row.sourceFileId === selectedId.value)
)
const typeLabel = (type: string) =>
  ({ DDS_DSPF: '显示文件', DDS_PRTF: '打印文件', BND: '绑定源码' })[type] || type
const stateLabel = (state: string) =>
  ({
    AVAILABLE: '结构已提取',
    PARTIAL: '部分结构，需核对',
    REANALYSIS_REQUIRED: '需要新任务重新分析'
  })[state] || state
const usageLabel = (usage?: string) =>
  usage ? { I: '输入', O: '输出', B: '输入 / 输出', H: '隐藏' }[usage] || usage : '未声明'
const select = (row: FileStructureEntry) => {
  selectedId.value = row.sourceFileId
}
const load = async () => {
  const current = ++generation
  result.value = undefined
  selectedId.value = ''
  loading.value = false
  if (!props.active || !props.taskId) return
  loading.value = true
  try {
    const data = await getFileStructures(props.projectId, props.taskId)
    if (current !== generation) return
    result.value = data
    selectedId.value = data.files[0]?.sourceFileId || ''
  } finally {
    if (current === generation) loading.value = false
  }
}
watch(() => [props.projectId, props.taskId, props.active], load, { immediate: true })
onBeforeUnmount(() => {
  generation++
})
</script>
