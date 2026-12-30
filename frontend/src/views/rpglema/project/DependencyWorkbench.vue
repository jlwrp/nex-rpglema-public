<template>
  <section
    ref="workspace"
    class="dependency-workspace"
    :style="{ height: `${workspaceHeight}px` }"
    aria-label="依赖与影响分析工作台"
  >
    <el-alert
      v-if="!allowed"
      title="需要模型查询权限才能选择对象并分析依赖与影响。"
      type="info"
      :closable="false"
    />
    <template v-else>
      <header class="analysis-toolbar">
        <el-form class="object-form" @submit.prevent="load">
          <el-select v-model="kind" aria-label="对象类型" class="kind-select" @change="changeKind">
            <el-option label="程序" value="PROGRAM" /><el-option
              label="COPY 成员"
              value="COPY"
            /><el-option label="数据库文件" value="DB_FILE" />
          </el-select>
          <el-select
            v-model="root"
            aria-label="分析对象"
            filterable
            remote
            clearable
            :remote-method="search"
            :loading="optionsLoading"
            placeholder="输入名称或源码路径，选择分析对象"
            class="root-select"
            @visible-change="visible"
            @change="invalidate"
          >
            <el-option
              v-for="item in options"
              :key="item.key"
              :value="item.key"
              :label="`${item.name} · ${item.sourcePath || '路径未记录'}`"
            />
            <template #footer>
              <span>{{ optionError || `已载入 ${options.length} / ${total} 个对象` }}</span>
              <el-button v-if="options.length < total" link :disabled="optionsLoading" @click="more"
                >加载更多</el-button
              >
              <el-button v-if="optionError" link @click="search(keyword)">重试</el-button>
            </template>
          </el-select>
          <el-button type="primary" :disabled="!root" :loading="loading" @click="load"
            >开始分析</el-button
          >
          <el-tooltip
            v-if="result && canExport"
            content="导出本次已返回的全部结果，不受页面筛选和折叠影响"
          >
            <el-button :loading="exporting" :disabled="loading" @click="exportAnalysis"
              >导出当前分析</el-button
            >
          </el-tooltip>
        </el-form>
        <div class="direction-toolbar">
          <el-radio-group
            v-model="direction"
            aria-label="分析方向"
            size="small"
            @change="invalidate"
          >
            <el-radio-button value="FORWARD">它依赖谁</el-radio-button
            ><el-radio-button value="REVERSE">谁可能受它影响</el-radio-button>
          </el-radio-group>
          <el-popover placement="bottom" trigger="click" :width="300">
            <template #reference
              ><el-button size="small">分析范围 · {{ depth }} 层</el-button></template
            >
            <el-form label-position="top">
              <el-form-item label="追踪层数"
                ><el-input-number v-model="depth" :min="1" :max="10" @change="invalidate"
              /></el-form-item>
              <el-form-item label="对象上限"
                ><el-input-number v-model="nodeLimit" :min="1" :max="1000" @change="invalidate"
              /></el-form-item>
            </el-form>
            <p>调整后点击“开始分析”。达到范围上限时会明确提示。</p>
          </el-popover>
          <el-popover placement="bottom" trigger="click" :width="340">
            <template #reference
              ><el-button size="small" :type="warnings.length ? 'warning' : 'info'" plain>{{
                limited
                  ? '结果已截断'
                  : warnings.length
                    ? `覆盖提示 ${warnings.length}`
                    : '覆盖说明'
              }}</el-button></template
            >
            <p
              >仅覆盖当前任务已识别的静态关系。动态、歧义和缺失目标不能继续追踪；文件结构影响是对象级潜在范围。</p
            >
            <p v-for="warning in warnings" :key="warning">{{ warning }}</p>
          </el-popover>
        </div>
        <div v-if="result" class="scope-summary" aria-live="polite">
          <strong
            >{{ resultDirection === 'FORWARD' ? '依赖' : '潜在影响' }}
            {{ confirmed.length }} 个对象</strong
          >
          <span>直接 {{ directCount }} · 间接 {{ confirmed.length - directCount }}</span>
          <el-button
            link
            :type="showUnconfirmed ? 'primary' : undefined"
            size="small"
            @click="showUnconfirmed = !showUnconfirmed"
            >未确认 {{ unknownCount }} 处 / 外部 {{ externalCount }} 项
            {{ showUnconfirmed ? '（已显示）' : '' }}</el-button
          >
          <span v-if="limited" class="limit-note">范围未展开完</span>
        </div>
      </header>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
      <div v-if="!result" v-loading="loading" class="workspace-empty">
        <el-empty
          :description="loading ? '正在追踪关系…' : '选择对象和方向，开始查看依赖或潜在影响'"
        />
      </div>
      <template v-else>
        <div class="mobile-pane-tabs"
          ><el-button
            size="small"
            :type="compactPane === 'navigation' ? 'primary' : undefined"
            @click="compactPane = 'navigation'"
            >对象导航</el-button
          ><el-button
            size="small"
            :type="compactPane === 'detail' ? 'primary' : undefined"
            @click="compactPane = 'detail'"
            >对象详情</el-button
          ></div
        >
        <div class="analysis-panes" :class="`show-${compactPane}`">
          <aside class="navigation-pane" aria-label="依赖对象导航">
            <div class="navigation-tools">
              <el-radio-group v-model="navigationMode" aria-label="导航方式" size="small"
                ><el-radio-button value="tree">层级</el-radio-button
                ><el-radio-button value="list">列表</el-radio-button></el-radio-group
              >
              <el-input
                v-model="navigationSearch"
                aria-label="筛选当前分析对象"
                placeholder="筛选名称或路径"
                size="small"
                clearable
              />
            </div>
            <div ref="navigationScroll" class="navigation-scroll">
              <el-tree
                v-show="navigationMode === 'tree'"
                ref="treeRef"
                :data="tree"
                node-key="key"
                :default-expanded-keys="expandedKeys"
                :current-node-key="selectedKey"
                :expand-on-click-node="false"
                :filter-node-method="filterNode"
                highlight-current
                @node-click="selectTree"
                @node-expand="expandNode"
                @node-collapse="collapseNode"
              >
                <template #default="{ data }"
                  ><span class="tree-label" :title="data.title">{{ data.label }}</span></template
                >
              </el-tree>
              <div v-show="navigationMode === 'list'" class="object-list">
                <button
                  v-for="reach in filteredReaches"
                  :key="reach.nodeKey"
                  type="button"
                  :class="{ selected: selectedKey === reach.nodeKey }"
                  @click="selectObject(reach.nodeKey)"
                >
                  <strong>{{ node(reach.nodeKey)?.name }}</strong
                  ><span
                    >{{ reach.distance === 1 ? '直接' : `间接 ${reach.distance} 层` }} ·
                    {{ objectType(node(reach.nodeKey)?.type) }}</span
                  ><small>{{
                    node(reach.nodeKey)?.sourcePath || statusLabel(node(reach.nodeKey)?.status)
                  }}</small>
                </button>
                <el-empty
                  v-if="!filteredReaches.length"
                  description="当前筛选无匹配对象"
                  :image-size="60"
                />
              </div>
            </div>
            <div class="navigation-footer">层级按最短路径归组；选中对象查看其全部已返回关系。</div>
          </aside>
          <main class="detail-pane" aria-label="选中对象详情">
            <header class="detail-heading">
              <div
                ><strong>{{ sourceOpen ? '引用位置源码' : selectedObject?.name }}</strong
                ><el-tag v-if="!sourceOpen" size="small" type="info">{{
                  objectType(selectedObject?.type)
                }}</el-tag></div
              >
              <el-button v-if="sourceOpen" size="small" @click="closeSource"
                >← 返回对象详情</el-button
              >
              <el-popover v-else-if="canRestart" placement="bottom-end" trigger="click" :width="180"
                ><template #reference><el-button size="small">以此对象继续分析</el-button></template
                ><el-button link @click="restartAt('FORWARD')">查看它依赖谁</el-button
                ><el-button link @click="restartAt('REVERSE')"
                  >查看谁受它影响</el-button
                ></el-popover
              >
              <p :title="sourceOpen ? content?.relativePath : selectedObject?.sourcePath">{{
                sourceOpen
                  ? content?.relativePath || '正在读取引用位置'
                  : selectedObject?.sourcePath || statusLabel(selectedObject?.status)
              }}</p>
            </header>
            <div v-show="!sourceOpen" class="object-detail">
              <div class="detail-tabs"
                ><el-radio-group v-model="detailTab" size="small" aria-label="对象详情内容"
                  ><el-radio-button value="path">关系路径</el-radio-button
                  ><el-radio-button value="evidence"
                    >引用证据 {{ selectedEdges.length }}</el-radio-button
                  ></el-radio-group
                ><span>{{
                  selectedReach?.distance
                    ? selectedReach.distance === 1
                      ? '直接关系'
                      : `间接 · ${selectedReach.distance} 层`
                    : '当前分析入口'
                }}</span></div
              >
              <div ref="detailScroll" class="detail-scroll">
                <template v-if="detailTab === 'path'">
                  <el-empty
                    v-if="!selectedReach?.distance"
                    description="从左侧选择对象，查看它与入口之间的路径；也可切换引用证据。"
                    :image-size="70"
                  />
                  <template v-else>
                    <p class="reading-note"
                      >{{
                        resultDirection === 'REVERSE'
                          ? '从当前对象向上游追踪。'
                          : '从入口向下游追踪。'
                      }}箭头始终表示引用方 → 被引用方；以下是一条最短证据路径。</p
                    >
                    <article
                      v-for="(key, index) in selectedReach.path"
                      :key="key"
                      class="evidence-card"
                    >
                      <span class="step-number">{{ index + 1 }}</span
                      ><div
                        ><strong
                          >{{ node(edge(key)?.source)?.name }} →
                          {{ node(edge(key)?.target)?.name }}</strong
                        ><p
                          >{{ typeLabel(edge(key)?.type) }} ·
                          {{ operationLabel(edge(key)?.operation) }} ·
                          {{ statusLabel(edge(key)?.status) }}</p
                        ><p class="source-location"
                          >{{ edge(key)?.sourcePath }}:{{ edge(key)?.sourceLine || '-' }}</p
                        ><el-button
                          v-if="canSource"
                          link
                          type="primary"
                          @click="openSource(edge(key))"
                          >查看代码</el-button
                        ></div
                      >
                    </article>
                  </template>
                </template>
                <template v-else>
                  <p class="reading-note"
                    >仅列出当前对象在本次分析范围内的关联证据。箭头表示引用方 → 被引用方。</p
                  >
                  <article v-for="item in selectedEdges" :key="item.key" class="evidence-card"
                    ><div
                      ><strong>{{ node(item.source)?.name }} → {{ node(item.target)?.name }}</strong
                      ><p
                        >{{ typeLabel(item.type) }} · {{ operationLabel(item.operation) }} ·
                        {{ statusLabel(item.status) }}</p
                      ><p class="source-location"
                        >{{ item.sourcePath }}:{{ item.sourceLine || '-' }}</p
                      ><el-button v-if="canSource" link type="primary" @click="openSource(item)"
                        >查看代码</el-button
                      ></div
                    ></article
                  >
                  <el-empty
                    v-if="!selectedEdges.length"
                    description="当前范围内未发现关联证据"
                    :image-size="60"
                  />
                </template>
              </div>
            </div>
            <div
              v-show="sourceOpen"
              ref="sourceScroll"
              v-loading="sourceLoading"
              class="source-reader"
            >
              <el-alert v-if="sourceError" :title="sourceError" type="error" :closable="false" />
              <p class="reading-note">已校验当前任务快照 · 第 {{ sourceLine }} 行</p>
              <pre
                v-for="line in content?.lines || []"
                :key="line.lineNo"
                :class="{ 'dependency-highlight': line.lineNo === sourceLine }"
                >{{ line.lineNo }}  {{ line.content }}</pre
              >
            </div>
          </main>
        </div>
      </template>
    </template>
  </section>
</template>
<script setup lang="ts">
import { checkPermi } from '@/utils/permission'
import type { RpglemaId } from '@/api/rpglema/project'
import type { SourceContentVO } from '@/api/rpglema/source'
import * as Api from '@/api/rpglema/dependency'
import { createDependencyWorkbook, type DependencyReportContext } from './dependencyReport'
const props = defineProps<{
  projectId: RpglemaId
  projectName?: string
  taskId?: RpglemaId
  taskName?: string
  active: boolean
  seed?: Api.DependencySeed
}>()
const allowed = computed(() => checkPermi(['rpglema:model:query']))
const canSource = computed(() => checkPermi(['rpglema:source:query']))
const canExport = computed(() => checkPermi(['rpglema:report:export']))
const message = useMessage()
const exporting = ref(false)
const exportContext = ref<DependencyReportContext>()
const direction = ref('FORWARD'),
  kind = ref('PROGRAM'),
  root = ref(''),
  depth = ref(5),
  nodeLimit = ref(300)
const loading = ref(false),
  error = ref(''),
  result = ref<Api.DependencyResult>(),
  resultDirection = ref('FORWARD')
const options = ref<Api.DependencyNode[]>([]),
  optionsLoading = ref(false),
  optionError = ref(''),
  total = ref(0),
  keyword = ref(''),
  page = ref(1)
let generation = 0,
  optionGeneration = 0,
  sourceGeneration = 0
const nodeMap = computed(() => new Map(result.value?.nodes.map((n) => [n.key, n]) || []))
const edgeMap = computed(() => new Map(result.value?.edges.map((e) => [e.key, e]) || []))
const node = (key?: string) => (key ? nodeMap.value.get(key) : undefined)
const edge = (key: string) => edgeMap.value.get(key)
const reaches = computed(() => result.value?.reaches.filter((r) => r.distance > 0) || [])
interface TreeItem {
  key: string
  label: string
  title: string
  group?: boolean
  children: TreeItem[]
}
const workspace = ref<HTMLElement>()
const workspaceHeight = ref(520)
const navigationScroll = ref<HTMLElement>()
const detailScroll = ref<HTMLElement>(),
  sourceScroll = ref<HTMLElement>()
const navigationPositions: Record<string, number> = { tree: 0, list: 0 }
const navigationMode = ref('tree'),
  navigationSearch = ref(''),
  compactPane = ref('navigation'),
  detailTab = ref('path')
const treeRef = ref<{
  filter: (value: string) => void
  setCurrentKey: (value: string) => void
  getNode: (key: string) => { expanded: boolean; expand: () => void; collapse: () => void }
}>()
const selectedKey = ref(''),
  expandedKeys = ref<string[]>([])
const selectedObject = computed(() => node(selectedKey.value))
const selectedReach = computed(() =>
  result.value?.reaches.find((r) => r.nodeKey === selectedKey.value)
)
const selectedEdges = computed(
  () =>
    result.value?.edges.filter(
      (e) => e.source === selectedKey.value || e.target === selectedKey.value
    ) || []
)
const canRestart = computed(
  () => !!selectedObject.value && !['UNKNOWN', 'EXTERNAL'].includes(selectedObject.value.type)
)
const filteredReaches = computed(() =>
  visibleReaches.value.filter((r) => {
    const n = node(r.nodeKey)
    return `${n?.name} ${n?.sourcePath}`
      .toLowerCase()
      .includes(navigationSearch.value.toLowerCase())
  })
)
const objectType = (type?: string) => (type === 'COPY' ? 'COPY 成员' : typeLabel(type))
const groupType = (type?: string) =>
  ['DATA_ACCESS', 'FILE_DECLARATION'].includes(type || '') ? 'FILES' : type || 'OTHER'
const groupLabel = (type: string) =>
  resultDirection.value === 'REVERSE'
    ? {
        COPY: 'COPY 引用方',
        CALL: '调用方',
        FILES: '访问 / 声明使用方',
        DB_FILE_RELATION: '关联 LF'
      }[type] || '其他关系'
    : { COPY: 'COPY 引用', CALL: '调用程序', FILES: '引用文件', DB_FILE_RELATION: '基础物理文件' }[
        type
      ] || '其他关系'
const tree = computed(() => {
  if (!result.value) return []
  const items = new Map<string, TreeItem>()
  const included = result.value.reaches.filter(
    (r) => r.distance === 0 || visibleReaches.value.includes(r)
  )
  for (const reach of included) {
    const object = node(reach.nodeKey)
    items.set(reach.nodeKey, {
      key: reach.nodeKey,
      label: `${object?.name || '-'} · ${objectType(object?.type)}`,
      title: object?.sourcePath || statusLabel(object?.status),
      children: []
    })
  }
  const roots: TreeItem[] = [],
    groups = new Map<string, TreeItem>()
  for (const reach of included) {
    const item = items.get(reach.nodeKey)!,
      relation = edge(reach.path[reach.path.length - 1])
    const parent = relation
      ? items.get(result.value.direction === 'REVERSE' ? relation.target : relation.source)
      : undefined
    if (!parent) {
      roots.push(item)
      continue
    }
    if (reach.distance === 1) {
      const type = groupType(relation?.type),
        key = `GROUP:${parent.key}:${type}`
      let group = groups.get(key)
      if (!group) {
        group = { key, label: groupLabel(type), title: groupLabel(type), group: true, children: [] }
        groups.set(key, group)
        parent.children.push(group)
      }
      group.children.push(item)
    } else parent.children.push(item)
  }
  for (const group of groups.values()) group.label += ` (${group.children.length})`
  return roots
})
const filterNode = (value: string, item: TreeItem) =>
  !value || `${item.label} ${item.title}`.toLowerCase().includes(value.toLowerCase())
const expandNode = (item: TreeItem) => {
  if (!expandedKeys.value.includes(item.key)) expandedKeys.value.push(item.key)
}
const collapseNode = (item: TreeItem) => {
  expandedKeys.value = expandedKeys.value.filter((k) => k !== item.key)
}
const selectObject = (key: string) => {
  selectedKey.value = key
  treeRef.value?.setCurrentKey(key)
  sourceGeneration++
  sourceOpen.value = false
  sourceLoading.value = false
  compactPane.value = 'detail'
  void nextTick(() => {
    if (detailScroll.value) detailScroll.value.scrollTop = 0
  })
}
const selectTree = (item: TreeItem) => {
  if (!item.group) selectObject(item.key)
  else {
    const group = treeRef.value?.getNode(item.key)
    if (group?.expanded) {
      group.collapse()
      collapseNode(item)
    } else {
      group?.expand()
      expandNode(item)
    }
  }
}
const closeSource = () => {
  sourceGeneration++
  sourceOpen.value = false
  sourceLoading.value = false
}
const restartAt = (nextDirection: string) => {
  const object = selectedObject.value
  if (!object || !canRestart.value) return
  kind.value = ['PROGRAM', 'DB_FILE'].includes(object.type) ? object.type : 'COPY'
  root.value = object.key
  direction.value = nextDirection
  optionGeneration++
  optionsLoading.value = false
  options.value = [object]
  total.value = 1
  keyword.value = ''
  page.value = 1
  void load()
}
const limited = computed(
  () =>
    !!result.value &&
    (result.value.depthLimited || result.value.nodeLimited || result.value.edgeLimited)
)
let resizeObserver: ResizeObserver | undefined
const measureWorkspace = () => {
  const element = workspace.value
  if (!element || !props.active) return
  const top = element.getBoundingClientRect().top,
    owner = element.closest('[data-workspace-scroll], .el-drawer__body')
  const bottom = Math.min(
    window.innerHeight,
    owner?.getBoundingClientRect().bottom || window.innerHeight
  )
  const padding = owner ? Number.parseFloat(window.getComputedStyle(owner).paddingBottom) || 0 : 0
  workspaceHeight.value = Math.max(240, Math.floor(bottom - top - Math.max(16, padding + 6)))
}
const activateWorkspace = async () => {
  await nextTick()
  const owner = workspace.value?.closest('[data-workspace-scroll], .el-drawer__body')
  if (owner) owner.scrollTop = 0
  measureWorkspace()
}
onMounted(() => {
  resizeObserver = new ResizeObserver(measureWorkspace)
  if (workspace.value) resizeObserver.observe(workspace.value)
  window.addEventListener('resize', measureWorkspace)
  if (props.active) void activateWorkspace()
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  window.removeEventListener('resize', measureWorkspace)
  generation++
  optionGeneration++
  sourceGeneration++
})
watch(navigationSearch, (value) => treeRef.value?.filter(value))
watch(navigationMode, async (value, previous) => {
  navigationPositions[previous] = navigationScroll.value?.scrollTop || 0
  await nextTick()
  if (navigationScroll.value) navigationScroll.value.scrollTop = navigationPositions[value] || 0
})
watch(detailTab, async () => {
  await nextTick()
  if (detailScroll.value) detailScroll.value.scrollTop = 0
})
const confirmed = computed(() =>
  reaches.value.filter((r) => !['UNKNOWN', 'EXTERNAL'].includes(node(r.nodeKey)?.type || ''))
)
const unknownCount = computed(
  () => reaches.value.filter((r) => node(r.nodeKey)?.type === 'UNKNOWN').length
)
const externalCount = computed(
  () => reaches.value.filter((r) => node(r.nodeKey)?.type === 'EXTERNAL').length
)
const showUnconfirmed = ref(false)
const visibleReaches = computed(() => (showUnconfirmed.value ? reaches.value : confirmed.value))
const directCount = computed(() => confirmed.value.filter((r) => r.distance === 1).length)
const warnings = computed(() =>
  result.value
    ? [
        ...result.value.warnings,
        ...(result.value.depthLimited
          ? ['已达到追踪层数，仍有关系未展开；请增加层数后重新分析。']
          : []),
        ...(result.value.nodeLimited
          ? ['已达到对象上限，结果不完整；请增加上限或缩小分析入口。']
          : []),
        ...(result.value.edgeLimited ? ['关系证据超过上限，部分路径未展开。'] : []),
        ...(result.value.cycleDetected
          ? ['发现循环依赖；已停止重复展开，循环关系保留在证据列表中。']
          : [])
      ]
    : []
)
const typeLabel = (value?: string) =>
  ({
    PROGRAM: '程序',
    COPY: 'COPY 引用',
    SOURCE: '源码片段',
    DB_FILE: '数据库文件',
    UNKNOWN: '未确认目标',
    EXTERNAL: '外部依赖',
    CALL: '程序调用',
    DATA_ACCESS: '文件访问',
    FILE_DECLARATION: '文件声明',
    DB_FILE_RELATION: 'LF 基于 PF'
  })[value || ''] ||
  value ||
  '-'
const operationLabel = (value?: string) =>
  ({ F_SPEC: 'F 规格声明', DCL_F: '自由格式声明', LF_BASED_ON_PF: '基于物理文件' })[value || ''] ||
  value ||
  '-'
const statusLabel = (value?: string) =>
  ({
    RESOLVED: '已关联',
    UNRESOLVED: '未关联目标',
    AMBIGUOUS: '目标有歧义',
    DYNAMIC: '运行时目标未知',
    EXTERNAL: '已识别外部依赖',
    EVIDENCE_MISSING: '缺少目标证据',
    SUCCESS: '已解析',
    PARTIAL: '部分解析',
    FAILED: '解析失败',
    UNSUPPORTED: '未支持'
  })[value || ''] ||
  value ||
  '-'
const invalidate = () => {
  generation++
  loading.value = false
  result.value = undefined
  exportContext.value = undefined
  error.value = ''
  selectedKey.value = ''
  sourceGeneration++
  sourceOpen.value = false
}
const loadOptions = async (append = false) => {
  const current = ++optionGeneration
  if (!props.taskId || !props.active || !allowed.value) return
  optionsLoading.value = true
  optionError.value = ''
  try {
    const data = await Api.getObjects(props.projectId, {
      taskId: props.taskId,
      type: kind.value,
      keyword: keyword.value,
      pageNo: page.value
    })
    if (current !== optionGeneration) return
    options.value = append ? [...options.value, ...data.list] : data.list
    total.value = data.total
  } catch {
    if (current === optionGeneration) optionError.value = '对象读取失败，请重试'
  } finally {
    if (current === optionGeneration) optionsLoading.value = false
  }
}
const search = (value: string) => {
  keyword.value = value
  page.value = 1
  void loadOptions()
}
const visible = (value: boolean) => {
  if (value && !options.value.length) void loadOptions()
}
const more = async () => {
  page.value++
  await loadOptions(true)
  if (optionError.value) page.value--
}
const changeKind = () => {
  root.value = ''
  options.value = []
  total.value = 0
  keyword.value = ''
  page.value = 1
  invalidate()
  void loadOptions()
}
const load = async () => {
  invalidate()
  if (!props.active || !props.taskId || !root.value || !allowed.value) return
  const current = ++generation
  const context: DependencyReportContext = {
    projectId: String(props.projectId),
    projectName: props.projectName || String(props.projectId),
    taskId: String(props.taskId),
    taskName: props.taskName || String(props.taskId),
    rootKey: root.value,
    direction: direction.value,
    depth: depth.value,
    nodeLimit: nodeLimit.value,
    completedAt: ''
  }
  loading.value = true
  try {
    const data = await Api.getDependencies(props.projectId, {
      taskId: props.taskId,
      rootKey: root.value,
      direction: direction.value,
      depth: depth.value,
      nodeLimit: nodeLimit.value
    })
    if (current !== generation) return
    result.value = data
    exportContext.value = { ...context, completedAt: new Date().toISOString() }
    resultDirection.value = data.direction
    selectedKey.value = data.reaches[0]?.nodeKey || ''
    expandedKeys.value = selectedKey.value ? [selectedKey.value] : []
    navigationPositions.tree = 0
    navigationPositions.list = 0
    navigationSearch.value = ''
    detailTab.value = 'path'
    compactPane.value = 'navigation'
    await nextTick()
    if (navigationScroll.value) navigationScroll.value.scrollTop = 0
    treeRef.value?.setCurrentKey(selectedKey.value)
  } catch {
    if (current === generation)
      error.value = '分析失败，请确认任务已完成且对象属于当前任务，然后重试。'
  } finally {
    if (current === generation) loading.value = false
  }
}
const exportAnalysis = async () => {
  if (
    !canExport.value ||
    !allowed.value ||
    loading.value ||
    exporting.value ||
    !result.value ||
    !exportContext.value
  )
    return
  const snapshot: Api.DependencyResult = JSON.parse(JSON.stringify(result.value))
  const context = { ...exportContext.value }
  exporting.value = true
  try {
    await nextTick()
    const report = createDependencyWorkbook(snapshot, context)
    const blob = new Blob([report.bytes as BlobPart], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'
    })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = report.fileName
    document.body.appendChild(anchor)
    anchor.click()
    anchor.remove()
    window.setTimeout(() => URL.revokeObjectURL(url), 1000)
    message.success('当前分析已导出')
  } catch (error) {
    message.error(error instanceof Error ? error.message : '导出失败，请重试。')
  } finally {
    exporting.value = false
  }
}
const sourceOpen = ref(false),
  sourceLoading = ref(false),
  sourceError = ref(''),
  content = ref<SourceContentVO>(),
  sourceLine = ref(1)
const openSource = async (row?: Api.DependencyEdge) => {
  if (!row?.sourceFileId || !props.taskId || !canSource.value) return
  const current = ++sourceGeneration
  sourceOpen.value = true
  sourceLoading.value = true
  content.value = undefined
  sourceError.value = ''
  sourceLine.value = row.sourceLine || 1
  await nextTick()
  if (sourceScroll.value) {
    sourceScroll.value.scrollTop = 0
    sourceScroll.value.scrollLeft = 0
  }
  try {
    const data = await Api.getDependencySource(props.projectId, {
      taskId: props.taskId,
      sourceFileId: row.sourceFileId,
      line: sourceLine.value
    })
    if (current === sourceGeneration) content.value = data
  } catch {
    if (current === sourceGeneration)
      sourceError.value = '源码不可读取或与任务快照不一致，请核对原始上传内容。'
  } finally {
    if (current === sourceGeneration) sourceLoading.value = false
  }
}
watch(
  () => [props.projectId, props.taskId],
  () => {
    invalidate()
    optionGeneration++
    optionsLoading.value = false
    root.value = ''
    options.value = []
    total.value = 0
    page.value = 1
    keyword.value = ''
  }
)
watch(
  () => props.seed,
  (seed) => {
    if (!seed) return
    invalidate()
    optionGeneration++
    optionsLoading.value = false
    optionError.value = ''
    total.value = 1
    page.value = 1
    keyword.value = ''
    kind.value = 'PROGRAM'
    direction.value = seed.direction
    root.value = seed.key
    options.value = [
      { key: seed.key, type: 'PROGRAM', name: seed.name, sourcePath: seed.sourcePath || '' }
    ]
    void load()
  }
)
watch(
  () => props.active,
  (active) => {
    if (active) void activateWorkspace()
    else {
      generation++
      loading.value = false
      closeSource()
      optionGeneration++
      optionsLoading.value = false
    }
  }
)
watch(showUnconfirmed, async () => {
  if (!showUnconfirmed.value && ['UNKNOWN', 'EXTERNAL'].includes(selectedObject.value?.type || ''))
    selectObject(result.value?.reaches[0]?.nodeKey || '')
  await nextTick()
  treeRef.value?.filter(navigationSearch.value)
})
</script>
<style scoped>
.dependency-workspace {
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
  container-type: inline-size;
}
.analysis-toolbar {
  flex: none;
  padding: 4px 0 10px;
  border-bottom: 1px solid var(--el-border-color);
}
.object-form {
  display: flex;
  gap: 8px;
}
.kind-select {
  width: 130px;
  flex: none;
}
.root-select {
  flex: 1;
  min-width: 0;
}
.direction-toolbar,
.scope-summary {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px 12px;
  margin-top: 8px;
}
.scope-summary {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.scope-summary strong {
  color: var(--el-text-color-primary);
}
.limit-note {
  color: var(--el-color-danger);
}
.workspace-empty {
  flex: 1;
  min-height: 0;
  overflow: auto;
}
.analysis-panes {
  display: grid;
  grid-template-columns: minmax(210px, 32%) minmax(0, 1fr);
  flex: 1;
  min-height: 0;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-top: 0;
}
.navigation-pane,
.detail-pane,
.object-detail {
  display: flex;
  flex-direction: column;
  min-height: 0;
  min-width: 0;
}
.navigation-pane {
  border-right: 1px solid var(--el-border-color);
}
.navigation-tools {
  display: grid;
  gap: 8px;
  padding: 10px;
  flex: none;
}
.navigation-scroll {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 0 6px 8px;
  overscroll-behavior: contain;
}
.tree-label {
  overflow: hidden;
  text-overflow: ellipsis;
  font-size: 12px;
}
.navigation-footer {
  padding: 8px 10px;
  border-top: 1px solid var(--el-border-color-lighter);
  font-size: 11px;
  color: var(--el-text-color-secondary);
  flex: none;
}
.object-list button {
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: 100%;
  padding: 10px;
  text-align: left;
  background: transparent;
  border: 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  cursor: pointer;
  color: var(--el-text-color-primary);
}
.object-list button.selected {
  background: var(--el-color-primary-light-9);
}
.object-list span,
.object-list small {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  overflow-wrap: anywhere;
}
.detail-heading {
  padding: 10px 12px;
  border-bottom: 1px solid var(--el-border-color-lighter);
  flex: none;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.detail-heading > div {
  flex: 1;
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}
.detail-heading strong {
  overflow-wrap: anywhere;
}
.detail-heading p {
  margin: 0;
  flex-basis: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.object-detail {
  flex: 1;
  overflow: hidden;
}
.detail-tabs {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  flex: none;
}
.detail-tabs > span {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.detail-scroll,
.source-reader {
  flex: 1;
  min-height: 0;
  overflow: auto;
  padding: 0 12px 12px;
  overscroll-behavior: contain;
}
.reading-note {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  line-height: 1.6;
  margin: 8px 0 12px;
}
.evidence-card {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}
.evidence-card > div {
  min-width: 0;
}
.evidence-card strong,
.source-location {
  overflow-wrap: anywhere;
}
.evidence-card p {
  margin: 6px 0;
}
.source-location {
  font-size: 12px;
  color: var(--el-text-color-secondary);
}
.step-number {
  background: var(--el-color-primary-light-9);
  color: var(--el-color-primary);
  padding: 2px 6px;
  border-radius: 4px;
}
.source-reader pre {
  margin: 0;
  min-width: max-content;
  font:
    12px/1.8 Consolas,
    monospace;
}
.dependency-highlight {
  background: var(--el-color-warning-light-8);
}
.mobile-pane-tabs {
  display: none;
}
@container (max-width: 520px) {
  .kind-select {
    width: 108px;
  }
  .object-form {
    flex-wrap: wrap;
  }
  .object-form > .el-button {
    margin-left: auto;
  }
  .mobile-pane-tabs {
    display: flex;
    gap: 8px;
    padding: 6px 0;
  }
  .analysis-panes {
    display: flex;
  }
  .navigation-pane,
  .detail-pane {
    flex: 1;
  }
  .show-detail .navigation-pane,
  .show-navigation .detail-pane {
    display: none;
  }
  .navigation-pane {
    border-right: 0;
  }
}
</style>
