<template>
  <div class="database-structure">
    <div class="structure-heading"
      ><div
        ><h3>物理文件与访问路径</h3
        ><p>PF 查看数据结构，LF 查看访问键与筛选；一个 LF 可以关联多个 PF。</p></div
      ><el-tag type="info">当前任务快照</el-tag></div
    >
    <el-tabs v-model="view" @tab-change="changeView">
      <el-tab-pane name="PF"
        ><template #label
          >PF 与访问路径 <span class="tab-count">{{ summary?.pfCount ?? '—' }}</span></template
        ></el-tab-pane
      >
      <el-tab-pane name="LF"
        ><template #label
          >全部 LF <span class="tab-count">{{ summary?.lfCount ?? '—' }}</span></template
        ></el-tab-pane
      >
      <el-tab-pane name="ATTENTION"
        ><template #label
          >待核对 LF
          <span class="tab-count" :class="{ attention: summary?.attentionCount }">{{
            summary?.attentionCount ?? '—'
          }}</span></template
        ></el-tab-pane
      >
    </el-tabs>
    <el-alert
      v-if="summary && !summary.relationsAvailable"
      type="warning"
      :closable="false"
      title="该任务的关联证据尚未发布；文件模型仍可查看，LF 关联统一列为待核对。"
      class="mb-12px"
    />
    <el-alert v-if="error" type="error" :closable="false" :title="error" class="mb-12px" />
    <el-form inline @submit.prevent="search">
      <el-form-item :label="view === 'PF' ? 'PF 名称' : 'LF 名称'"
        ><el-input
          v-model="keyword"
          clearable
          :placeholder="view === 'PF' ? '搜索物理文件名称' : '搜索逻辑文件名称'"
          @keyup.enter="search"
      /></el-form-item>
      <el-form-item
        ><el-button type="primary" @click="search">查询</el-button
        ><el-button @click="reset">重置</el-button></el-form-item
      >
    </el-form>
    <p class="view-hint" v-if="view === 'PF'"
      >展开 PF 查看已关联的 LF；数字按 LF 去重。多基础文件 LF 会出现在每个相关 PF 下。</p
    >
    <p class="view-hint" v-else-if="view === 'ATTENTION'"
      >包含未关联、有歧义、部分基础文件未关联及缺少关联证据的 LF；不会按名称猜测目标。</p
    >
    <p class="view-hint" v-else
      >完整的 LF 清单；UNIQUE 是访问路径的唯一性声明，不等同于业务主键。</p
    >
    <div v-loading="loading">
      <el-table
        v-if="view === 'PF'"
        ref="pfTable"
        :data="rows"
        stripe
        row-key="id"
        :expand-row-keys="expandedKeys"
        :row-class-name="pfRowClass"
        @expand-change="expand"
        empty-text="当前范围没有 PF"
      >
        <el-table-column type="expand" width="42">
          <template #default="{ row }">
            <section class="lf-panel" :aria-label="`${row.objectName} 的 LF 访问路径`">
              <div class="lf-panel-heading"
                ><b>{{ row.objectName }} 的访问路径</b
                ><span>{{ row.associatedLfCount }} 个 LF · 只显示同任务已关联事实</span></div
              >
              <el-alert
                v-if="children[String(row.id)]?.error"
                type="error"
                :closable="false"
                :title="children[String(row.id)].error"
              />
              <LfAccessPathTable
                v-loading="children[String(row.id)]?.loading"
                :rows="children[String(row.id)]?.rows || []"
                :label="`${row.objectName} 的 LF`"
                @open="emit('open', $event)"
              />
              <div v-if="children[String(row.id)]" class="child-footer">
                <el-button
                  v-if="children[String(row.id)].error"
                  size="small"
                  @click="loadChildren(row.id)"
                  >重试</el-button
                >
                <Pagination
                  v-model:page="children[String(row.id)].pageNo"
                  v-model:limit="children[String(row.id)].pageSize"
                  :total="children[String(row.id)].total"
                  @pagination="loadChildren(row.id)"
                />
              </div>
            </section>
          </template>
        </el-table-column>
        <el-table-column label="PF · 物理文件" min-width="240"
          ><template #default="{ row }"
            ><el-button link type="primary" class="pf-name" @click="emit('open', row)">{{
              row.objectName
            }}</el-button
            ><div class="source-path" :title="row.referenceNames?.sourceFileId">{{
              row.referenceNames?.sourceFileId || '源码路径未提供'
            }}</div></template
          ></el-table-column
        >
        <el-table-column label="文件描述" min-width="220"
          ><template #default="{ row }">{{
            row.fileDescription ||
            (row.descriptionStatus === 'PARSED' ? '未声明记录 TEXT' : '历史未解析')
          }}</template></el-table-column
        >
        <el-table-column label="字段" width="90"
          ><template #default="{ row }">{{ row.fieldCount ?? '—' }}</template></el-table-column
        >
        <el-table-column label="键字段" width="100"
          ><template #default="{ row }">{{ row.keyFieldCount ?? '—' }}</template></el-table-column
        >
        <el-table-column label="LF 访问路径" min-width="160"
          ><template #default="{ row }"
            ><el-button
              v-if="row.associatedLfCount"
              link
              type="primary"
              @click="pfTable?.toggleRowExpansion(row)"
              >{{ row.associatedLfCount }} 个 LF ·
              {{ expandedKeys.includes(String(row.id)) ? '收起' : '展开' }}</el-button
            ><span v-else class="muted">{{
              row.associatedLfCount === 0 ? '无已关联 LF' : '关联证据未发布'
            }}</span></template
          ></el-table-column
        >
        <el-table-column label="解析状态" width="120"
          ><template #default="{ row }"
            ><el-tag :type="row.sourceParseStatus === 'SUCCESS' ? 'success' : 'warning'">{{
              row.sourceParseStatus === 'SUCCESS'
                ? '已解析'
                : row.sourceParseStatus === 'PARTIAL'
                  ? '部分解析'
                  : row.sourceParseStatus || '未提供'
            }}</el-tag></template
          ></el-table-column
        >
        <el-table-column label="诊断" min-width="130"
          ><template #default="{ row }">{{ row.diagnosticCode || '—' }}</template></el-table-column
        >
        <el-table-column label="操作" width="100" fixed="right"
          ><template #default="{ row }"
            ><el-button link type="primary" @click="emit('open', row)"
              >字段详情</el-button
            ></template
          ></el-table-column
        >
      </el-table>
      <LfAccessPathTable v-else :rows="rows" label="LF 访问路径列表" @open="emit('open', $event)" />
    </div>
    <div class="list-footer"
      ><span>{{ view === 'PF' ? 'PF' : 'LF' }} 独立分页，展开的访问路径不计入主列表条数。</span
      ><Pagination v-model:page="pageNo" v-model:limit="pageSize" :total="total" @pagination="load"
    /></div>
  </div>
</template>
<script setup lang="ts">
import type { TableInstance } from 'element-plus'
import type { RpglemaId } from '@/api/rpglema/project'
import * as Api from '@/api/rpglema/model'
import LfAccessPathTable from './LfAccessPathTable.vue'
const props = defineProps<{ projectId: RpglemaId; taskId?: RpglemaId; active: boolean }>()
const emit = defineEmits<{ open: [model: { id: RpglemaId }] }>()
const view = ref<'PF' | 'LF' | 'ATTENTION'>('PF'),
  keyword = ref(''),
  pageNo = ref(1),
  pageSize = ref(20)
const rows = ref<Api.DbStructureRow[]>([]),
  total = ref(0),
  summary = ref<Api.DbStructurePage>(),
  loading = ref(false),
  error = ref('')
const pfTable = ref<TableInstance>(),
  expandedKeys = ref<string[]>([])
interface ChildPage {
  rows: Api.DbStructureRow[]
  total: number
  pageNo: number
  pageSize: number
  loading: boolean
  error: string
  generation: number
}
const children = reactive<Record<string, ChildPage>>({})
let generation = 0
const clearChildren = () => {
  expandedKeys.value = []
  Object.keys(children).forEach((key) => delete children[key])
}
const load = async () => {
  const current = ++generation
  clearChildren()
  error.value = ''
  if (!props.active || !props.taskId) {
    loading.value = false
    return
  }
  loading.value = true
  try {
    const data = await Api.getDbStructurePage(props.projectId, {
      taskId: props.taskId,
      view: view.value,
      keyword: keyword.value,
      pageNo: pageNo.value,
      pageSize: pageSize.value
    })
    if (current !== generation) return
    rows.value = data.list
    total.value = data.total
    summary.value = data
  } catch {
    if (current === generation) {
      rows.value = []
      total.value = 0
      error.value = '数据库结构读取失败，请重试查询。'
    }
  } finally {
    if (current === generation) loading.value = false
  }
}
const loadChildren = async (id: RpglemaId) => {
  if (!props.taskId) return
  const key = String(id)
  if (!children[key])
    children[key] = {
      rows: [],
      total: 0,
      pageNo: 1,
      pageSize: 10,
      loading: false,
      error: '',
      generation: 0
    }
  const state = children[key]
  const current = generation,
    childGeneration = ++state.generation
  state.loading = true
  state.error = ''
  try {
    const data = await Api.getDbStructurePage(props.projectId, {
      taskId: props.taskId,
      view: 'LF',
      parentPfId: id,
      pageNo: state.pageNo,
      pageSize: state.pageSize
    })
    if (current === generation && childGeneration === state.generation) {
      state.rows = data.list
      state.total = data.total
    }
  } catch {
    if (current === generation && childGeneration === state.generation)
      state.error = '访问路径读取失败，请重试。'
  } finally {
    if (current === generation && childGeneration === state.generation) state.loading = false
  }
}
const expand = (row: Api.DbStructureRow, expanded: Api.DbStructureRow[]) => {
  expandedKeys.value = expanded.map((i) => String(i.id))
  if (expandedKeys.value.includes(String(row.id)) && !children[String(row.id)])
    void loadChildren(row.id)
}
const pfRowClass = ({ row }: { row: Api.DbStructureRow }) =>
  row.associatedLfCount ? '' : 'no-accesspaths'
const search = () => {
  pageNo.value = 1
  void load()
}
const reset = () => {
  keyword.value = ''
  search()
}
const changeView = () => {
  rows.value = []
  total.value = 0
  keyword.value = ''
  search()
}
watch(
  () => [props.projectId, props.taskId],
  () => {
    rows.value = []
    total.value = 0
    summary.value = undefined
    view.value = 'PF'
    keyword.value = ''
    pageNo.value = 1
    void load()
  },
  { immediate: true }
)
watch(
  () => props.active,
  (active) => {
    if (active && !summary.value) void load()
  }
)
onBeforeUnmount(() => {
  generation++
})
</script>
<style scoped>
.structure-heading {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 16px;
}
.structure-heading h3 {
  font-size: 17px;
  margin: 8px 0;
}
.structure-heading p,
.view-hint {
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.tab-count {
  margin-left: 6px;
  padding: 1px 7px;
  border-radius: 10px;
  background: var(--el-fill-color);
  font-size: 12px;
}
.tab-count.attention {
  color: var(--el-color-warning-dark-2);
  background: var(--el-color-warning-light-9);
}
.pf-name {
  font-size: 15px;
  font-weight: 600;
}
.source-path {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.muted {
  color: var(--el-text-color-secondary);
}
.lf-panel {
  padding: 16px 20px 12px 36px;
  background: var(--el-fill-color-lighter);
  border-left: 3px solid var(--el-color-primary-light-5);
}
.lf-panel-heading {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  align-items: center;
  margin-bottom: 12px;
}
.lf-panel-heading span,
.list-footer > span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.list-footer,
.child-footer {
  display: flow-root;
  padding-top: 8px;
}
.list-footer > span {
  display: inline-block;
  margin-top: 18px;
}
:deep(.no-accesspaths .el-table__expand-icon) {
  visibility: hidden;
}
</style>
