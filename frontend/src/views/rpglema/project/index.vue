<template>
  <el-result
    v-if="tenantContextChanged"
    icon="warning"
    title="租户已切换"
    sub-title="请选择要访问的租户，然后重新加载项目页。"
  >
    <template #extra><el-button @click="reloadProjectPage">重新加载项目页</el-button></template>
  </el-result>
  <div v-if="!tenantContextChanged" v-show="!workbenchRequested">
    <ContentWrap>
      <el-form ref="queryFormRef" :model="query" inline class="-mb-15px">
        <el-form-item label="关键词" prop="keyword">
          <el-input
            v-model="query.keyword"
            clearable
            placeholder="项目编码、名称或系统名称"
            @keyup.enter="search"
          />
        </el-form-item>
        <el-form-item label="项目状态" prop="projectStatus">
          <el-select v-model="query.projectStatus" clearable class="!w-160px">
            <el-option label="已创建" value="CREATED" />
            <el-option label="已上传" value="UPLOADED" />
            <el-option label="分析中" value="ANALYZING" />
            <el-option label="分析完成" value="ANALYZED" />
            <el-option label="部分完成" value="PARTIAL" />
            <el-option label="失败" value="FAILED" />
            <el-option label="归档" value="ARCHIVED" />
          </el-select>
        </el-form-item>
        <el-form-item label="源码来源" prop="sourceOrigin">
          <el-input v-model="query.sourceOrigin" clearable class="!w-180px" />
        </el-form-item>
        <el-form-item>
          <el-button type="primary" @click="search"
            ><Icon icon="ep:search" class="mr-5px" />查询</el-button
          >
          <el-button @click="resetQuery"><Icon icon="ep:refresh" class="mr-5px" />重置</el-button>
          <el-button
            type="primary"
            plain
            v-hasPermi="['rpglema:project:create']"
            @click="openProjectForm('create')"
          >
            <Icon icon="ep:plus" class="mr-5px" />创建项目
          </el-button>
        </el-form-item>
      </el-form>
    </ContentWrap>

    <ContentWrap>
      <el-row v-if="workbenchOverview" :gutter="12" class="mb-16px">
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic title="可访问项目" :value="workbenchOverview.projectCount" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic
              title="可验收/部分完成"
              :value="workbenchOverview.readyProjectCount" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic
              title="分析中"
              :value="workbenchOverview.analyzingProjectCount" /></el-card
        ></el-col>
        <el-col :span="6"
          ><el-card shadow="never"
            ><el-statistic title="失败" :value="workbenchOverview.failedProjectCount" /></el-card
        ></el-col>
      </el-row>
      <el-table v-loading="loading" :data="projects" stripe @row-dblclick="openWorkbench">
        <el-table-column label="项目编码" prop="projectCode" min-width="150" />
        <el-table-column
          label="项目名称"
          prop="projectName"
          min-width="180"
          show-overflow-tooltip
        />
        <el-table-column label="系统 / 子系统" min-width="200">
          <template #default="scope">
            {{ [scope.row.systemName, scope.row.subsystemName].filter(Boolean).join(' / ') || '-' }}
          </template>
        </el-table-column>
        <el-table-column label="源码来源" prop="sourceOrigin" width="130" />
        <el-table-column label="默认编码" prop="defaultEncoding" width="110" />
        <el-table-column label="状态" width="100">
          <template #default="scope">
            <el-tag :type="projectStatusMeta(scope.row.projectStatus).type">
              {{ projectStatusMeta(scope.row.projectStatus).label }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="最近分析" min-width="180">
          <template #default="scope">
            {{ scope.row.latestAnalysisTime ? formatDate(scope.row.latestAnalysisTime) : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="scope">
            <el-button link type="primary" @click="openWorkbench(scope.row)">进入工作台</el-button>
            <el-button v-if="canDeleteProject" link type="danger" @click="removeProject(scope.row)">
              删除
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <Pagination
        v-model:limit="query.pageSize"
        v-model:page="query.pageNo"
        :total="total"
        @pagination="loadProjects"
      />
    </ContentWrap>
  </div>
  <section
    v-if="!tenantContextChanged && workbenchRequested"
    class="project-workspace"
    aria-label="项目工作台"
  >
    <div class="workspace-heading">
      <el-button @click="closeWorkbench"
        ><Icon icon="ep:arrow-left" class="mr-5px" />返回项目列表</el-button
      >
      <template v-if="selectedProject">
        <div class="workspace-title"
          ><span>{{ selectedProject.projectCode }}</span
          ><h1>{{ selectedProject.projectName }}</h1></div
        >
        <el-tag v-if="!selectedProject.permission.canEdit" type="info">只读项目</el-tag>
      </template>
    </div>
    <el-skeleton v-if="detailLoading" :rows="6" animated />
    <el-result
      v-else-if="workspaceError"
      icon="warning"
      title="暂时无法打开工作台"
      :sub-title="workspaceError"
    >
      <template #extra><el-button @click="reloadWorkspace">重试</el-button></template>
    </el-result>
    <template v-else-if="selectedProject">
      <div v-if="canQueryAnalysis" class="workspace-context">
        <label for="workspace-task">查看结果任务</label>
        <el-select
          id="workspace-task"
          :model-value="selectedTask?.id"
          :loading="tasksLoading"
          placeholder="尚未选择任务"
          class="workspace-task-select"
          @change="selectWorkspaceTask"
        >
          <el-option
            v-for="task in taskOptions"
            :key="task.id"
            :value="task.id"
            :label="`${task.taskName || task.taskNo} · ${taskStatusLabel(task.taskStatus)}`"
          />
        </el-select>
        <el-tag type="info">{{ taskInputLabel(selectedTask) }}</el-tag>
        <el-button link type="primary" @click="navigateSection('analysis')">查看全部任务</el-button>
        <el-button v-if="selectedTask" link @click="refreshSelectedTask">刷新所选任务</el-button>
        <p v-if="taskError" class="workspace-error" role="alert">{{ taskError }}</p>
      </div>
      <div class="workspace-layout">
        <nav class="workspace-nav" aria-label="项目功能">
          <el-button
            class="workspace-nav-toggle"
            :aria-expanded="navigationOpen"
            @click="navigationOpen = !navigationOpen"
            >项目导航 · {{ activeSectionLabel }}</el-button
          >
          <div class="workspace-nav-groups" :class="{ 'is-open': navigationOpen }">
            <div v-for="group in navigationGroups" :key="group.label" class="workspace-nav-group">
              <p>{{ group.label }}</p>
              <button
                v-for="item in group.items"
                :key="item.name"
                type="button"
                :aria-current="workbenchTab === item.name ? 'page' : undefined"
                @click="navigateSection(item.name)"
                >{{ item.label }}</button
              >
            </div>
          </div>
        </nav>
        <main ref="workspaceScroll" class="workspace-scroll" data-workspace-scroll>
          <div v-loading="detailLoading">
            <el-alert
              v-if="selectedProject?.projectStatus === 'ARCHIVED'"
              type="warning"
              :closable="false"
              title="当前项目不是活动状态，所有实际操作仍以后台校验结果为准。"
              class="mb-12px"
            />
            <div :key="selectedProject.id">
              <section
                v-if="visitedSections.has('overview')"
                v-show="workbenchTab === 'overview'"
                aria-label="概览"
              >
                <el-row v-if="projectOverview" :gutter="12" class="mb-16px">
                  <el-col
                    v-for="item in overviewCounters"
                    :key="item.label"
                    :xs="12"
                    :sm="8"
                    :lg="4"
                    ><el-card shadow="never"
                      ><el-statistic :title="item.label" :value="item.value" /></el-card
                  ></el-col>
                </el-row>
                <el-card shadow="never">
                  <h2 class="workspace-overview-title">继续当前工作</h2>
                  <p>{{
                    selectedTask
                      ? `${selectedTask.taskName || selectedTask.taskNo} · ${taskStatusLabel(selectedTask.taskStatus)} · ${taskInputLabel(selectedTask)}`
                      : '从准备源码开始，发布后创建分析任务。'
                  }}</p>
                  <p v-if="selectedTask?.taskStatus === 'PARTIAL'"
                    >已支持结果可以查看；请结合分析日志核对未覆盖范围。</p
                  >
                  <div class="workspace-actions">
                    <el-button
                      v-if="canQuerySource"
                      type="primary"
                      @click="navigateSection('source')"
                      >维护源码与版本</el-button
                    >
                    <el-button v-if="canQueryAnalysis" @click="navigateSection('analysis')"
                      >查看分析任务</el-button
                    >
                    <el-button
                      v-if="canQueryModels && resultTaskReady"
                      @click="navigateSection('program-models')"
                      >理解程序</el-button
                    >
                  </div>
                </el-card>
              </section>
              <section
                v-if="canEditProject && visitedSections.has('settings')"
                v-show="workbenchTab === 'settings'"
                aria-label="项目设置"
              >
                <el-descriptions :column="2" border>
                  <el-descriptions-item label="项目编码">{{
                    selectedProject.projectCode
                  }}</el-descriptions-item>
                  <el-descriptions-item label="项目名称">{{
                    selectedProject.projectName
                  }}</el-descriptions-item>
                  <el-descriptions-item label="系统名称">{{
                    selectedProject.systemName || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="子系统名称">{{
                    selectedProject.subsystemName || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="源码来源">{{
                    selectedProject.sourceOrigin || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="默认编码">{{
                    selectedProject.defaultEncoding || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="迁移基础包" :span="2">{{
                    selectedProject.basePackage || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="项目描述" :span="2">{{
                    selectedProject.description || '-'
                  }}</el-descriptions-item>
                  <el-descriptions-item label="备注" :span="2">{{
                    selectedProject.remark || '-'
                  }}</el-descriptions-item>
                </el-descriptions>
                <div class="mt-16px">
                  <el-button
                    v-if="canEditProject"
                    type="primary"
                    v-hasPermi="['rpglema:project:update']"
                    @click="openProjectForm('update', selectedProject.id)"
                  >
                    编辑项目
                  </el-button>
                </div>
              </section>
              <section
                v-if="canManageMembers && visitedSections.has('members')"
                v-show="workbenchTab === 'members'"
                aria-label="成员"
              >
                <ProjectMembers :project-id="selectedProject.id" :editable="canManageMembers" />
              </section>
              <section
                v-if="canQuerySource && visitedSections.has('source')"
                v-show="workbenchTab === 'source'"
                aria-label="源码"
              >
                <SourceWorkbench
                  :project-id="selectedProject.id"
                  :can-upload="canUploadSource"
                  :can-edit="canEditSource"
                  :can-run="canRunAnalysis"
                  @task-created="handleTaskCreated"
                />
              </section>
              <section
                v-if="canQueryAnalysis && visitedSections.has('analysis')"
                v-show="workbenchTab === 'analysis'"
                aria-label="分析任务"
              >
                <AnalysisWorkbench
                  :project-id="selectedProject.id"
                  :latest-task-id="selectedProject.latestTaskId"
                  :selected-task-id="selectedTask?.id"
                  :can-run="canRunAnalysis"
                  :active="pageActive && workbenchTab === 'analysis'"
                  @task-change="handleTaskChange"
                />
              </section>
              <section
                v-if="canQueryAnalysis && canQuerySource && visitedSections.has('file-structures')"
                v-show="workbenchTab === 'file-structures'"
                aria-label="显示 / 打印 / 绑定结构"
              >
                <FileStructureWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :active="pageActive && workbenchTab === 'file-structures'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryModels && visitedSections.has('program-models')"
                v-show="workbenchTab === 'program-models'"
                aria-label="程序模型"
              >
                <ProgramModels
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :task-status="selectedTask?.taskStatus"
                  :task-name="selectedTask?.taskName"
                  :active="pageActive && workbenchTab === 'program-models'"
                  :can-view-source="canQuerySource"
                  @explore="openDependencies"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryModels && visitedSections.has('database-models')"
                v-show="workbenchTab === 'database-models'"
                aria-label="数据库模型"
              >
                <DatabaseModels
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :task-status="selectedTask?.taskStatus"
                  :active="pageActive && workbenchTab === 'database-models'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryRelations && visitedSections.has('relations')"
                v-show="workbenchTab === 'relations'"
                aria-label="依赖与影响"
              >
                <el-button v-if="dependencyReturn" class="mb-12px" @click="returnFromDependencies"
                  >返回 {{ dependencyReturn.name }} · 原对象位置</el-button
                >
                <RelationWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :project-name="selectedProject.projectName"
                  :task-id="selectedTaskId"
                  :task-name="selectedTask?.taskName"
                  :task-status="selectedTask?.taskStatus"
                  :active="pageActive && workbenchTab === 'relations'"
                  :seed="dependencySeed"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryRelations && visitedSections.has('lineage')"
                v-show="workbenchTab === 'lineage'"
                aria-label="血缘证据"
              >
                <LineageWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :task-status="selectedTask?.taskStatus"
                  :active="pageActive && workbenchTab === 'lineage'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryRules && visitedSections.has('business-rules')"
                v-show="workbenchTab === 'business-rules'"
                aria-label="业务规则"
              >
                <BusinessRuleWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :task-status="selectedTask?.taskStatus"
                  :project-can-confirm="selectedProject.permission.canConfirm"
                  :active="pageActive && workbenchTab === 'business-rules'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryRisks && visitedSections.has('risks')"
                v-show="workbenchTab === 'risks'"
                aria-label="风险评估"
              >
                <RiskWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :task-status="selectedTask?.taskStatus"
                  :active="pageActive && workbenchTab === 'risks'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryPlanning && visitedSections.has('planning')"
                v-show="workbenchTab === 'planning'"
                aria-label="迁移规划"
              >
                <PlanningWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :base-package="selectedProject.basePackage"
                  :project-can-edit="selectedProject.permission.canEdit"
                  :active="pageActive && workbenchTab === 'planning'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryGraph && visitedSections.has('graph')"
                v-show="workbenchTab === 'graph'"
                aria-label="高级图谱"
              >
                <GraphWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :active="pageActive && workbenchTab === 'graph'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryAi && visitedSections.has('ai')"
                v-show="workbenchTab === 'ai'"
                aria-label="AI 辅助"
              >
                <AiWorkbench
                  v-if="resultTaskReady"
                  :key="`${selectedProject.id}:${selectedTaskId}`"
                  :project-id="selectedProject.id"
                  :task-id="selectedTaskId"
                  :active="pageActive && workbenchTab === 'ai'"
                />
                <el-alert v-else type="info" :closable="false" :title="resultTaskHint" />
              </section>
              <section
                v-if="canQueryReports && visitedSections.has('reports')"
                v-show="workbenchTab === 'reports'"
                aria-label="报告"
              >
                <ReportWorkbench
                  :project-id="selectedProject.id"
                  :selected-task="selectedTask"
                  :can-generate="canGenerateReport"
                  :can-export="canExportReport"
                  :active="pageActive && workbenchTab === 'reports'"
                />
              </section>
            </div>
          </div>
        </main>
      </div>
    </template>
  </section>

  <ProjectForm v-if="!tenantContextChanged" ref="projectFormRef" @success="handleProjectSaved" />
</template>

<script setup lang="ts">
import type { FormInstance } from 'element-plus'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { CACHE_KEY } from '@/hooks/web/useCache'
import { checkPermi } from '@/utils/permission'
import { formatDate } from '@/utils/formatTime'
import * as ProjectApi from '@/api/rpglema/project'
import * as OverviewApi from '@/api/rpglema/overview'
import * as AnalysisApi from '@/api/rpglema/analysis'
import type { AnalysisTaskVO } from '@/api/rpglema/analysis'
import { useRoute, useRouter, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { provideWorkspaceEdits } from './workspaceEdits'
import type { LocationQueryRaw } from 'vue-router'
import { workspaceId, workspaceSection, taskInputLabel, taskStatusLabel } from './workspaceState'
import type { WorkspaceSection } from './workspaceState'
import ProjectForm from './ProjectForm.vue'
import ProjectMembers from './ProjectMembers.vue'
import SourceWorkbench from './SourceWorkbench.vue'
import AnalysisWorkbench from './AnalysisWorkbench.vue'
import FileStructureWorkbench from './FileStructureWorkbench.vue'
import ProgramModels from './ProgramModels.vue'
import DatabaseModels from './DatabaseModels.vue'
import RelationWorkbench from './RelationWorkbench.vue'
import ReportWorkbench from './ReportWorkbench.vue'
import LineageWorkbench from './LineageWorkbench.vue'
import BusinessRuleWorkbench from './BusinessRuleWorkbench.vue'
import RiskWorkbench from './RiskWorkbench.vue'
import PlanningWorkbench from './PlanningWorkbench.vue'
import GraphWorkbench from './GraphWorkbench.vue'
import AiWorkbench from './AiWorkbench.vue'

defineOptions({ name: 'RpglemaProject' })

const message = useMessage()
const confirmWorkspaceLeave = provideWorkspaceEdits()
const currentTenant = () => String(getVisitTenantId() || getTenantId() || '')
const initialTenant = currentTenant()
const tenantContextChanged = ref(false)
const reloadProjectPage = () => window.location.reload()
const handleTenantStorageChange = (event: StorageEvent) => {
  if (event.storageArea !== window.localStorage) return
  if (event.key !== null && event.key !== CACHE_KEY.TenantId && event.key !== CACHE_KEY.VisitTenantId)
    return
  if (currentTenant() === initialTenant) return
  tenantContextChanged.value = true
}
onBeforeRouteLeave(() => confirmWorkspaceLeave())
onBeforeRouteUpdate(() => confirmWorkspaceLeave())
const loading = ref(false)
const detailLoading = ref(false)
const projects = ref<ProjectApi.ProjectVO[]>([])
const total = ref(0)
const workbenchOverview = ref<OverviewApi.WorkbenchOverview>()
const projectOverview = ref<OverviewApi.ProjectOverview>()
const queryFormRef = ref<FormInstance>()
const query = reactive<ProjectApi.ProjectPageReqVO>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  projectStatus: '',
  sourceOrigin: ''
})

const loadProjects = async () => {
  loading.value = true
  try {
    const [data, overview] = await Promise.all([
      ProjectApi.getProjectPage(query),
      canQueryOverview.value ? OverviewApi.getWorkbenchOverview() : Promise.resolve(undefined)
    ])
    projects.value = data.list
    total.value = data.total
    workbenchOverview.value = overview
  } finally {
    loading.value = false
  }
}
const search = () => {
  query.pageNo = 1
  loadProjects()
}
const resetQuery = () => {
  queryFormRef.value?.resetFields()
  search()
}

const route = useRoute()
const router = useRouter()
const workspaceQuery = ref<LocationQueryRaw>({ ...route.query })
const pageActive = ref(true)
const workbenchRequested = computed(() => workspaceQuery.value.projectId !== undefined)
const workbenchTab = ref<WorkspaceSection>('overview')
const selectedProject = ref<ProjectApi.ProjectDetailVO>()
const selectedTask = ref<AnalysisTaskVO>()
const selectedTaskId = computed(() => selectedTask.value?.id)
const workspaceError = ref('')
const taskError = ref('')
const tasksLoading = ref(false)
const taskOptions = ref<AnalysisTaskVO[]>([])
const navigationOpen = ref(false)
const visitedSections = ref(new Set<string>(['overview']))
const workspaceScroll = ref<HTMLElement>()
const sectionScroll = new Map<string, number>()
let workspaceGeneration = 0
let overviewGeneration = 0
const resultTaskReady = computed(
  () => !!selectedTask.value && ['SUCCESS', 'PARTIAL'].includes(selectedTask.value.taskStatus)
)
const resultTaskHint = computed(() =>
  !selectedTask.value
    ? '请先选择一个分析任务。'
    : selectedTask.value.taskStatus === 'FAILED'
      ? '此任务失败，请到分析任务查看日志并核对输入。'
      : '此任务尚未完成，请到分析任务查看进度；不会显示其他任务的结果。'
)
const overviewCounters = computed(() => [
  { label: '完整度', value: projectOverview.value?.completenessScore ?? '—' },
  { label: '风险分', value: projectOverview.value?.riskScore || 0 },
  { label: '程序', value: projectOverview.value?.programCount || 0 },
  { label: '规则', value: projectOverview.value?.ruleCount || 0 },
  { label: '风险', value: projectOverview.value?.riskCount || 0 },
  { label: '迁移建议', value: projectOverview.value?.migrationCount || 0 }
])
const loadProjectOverview = async () => {
  const generation = ++overviewGeneration
  const projectId = selectedProject.value?.id
  const taskId = selectedTaskId.value
  projectOverview.value = undefined
  if (
    !projectId ||
    !taskId ||
    !resultTaskReady.value ||
    !canQueryAnalysis.value ||
    !canQueryOverview.value
  )
    return
  try {
    const data = await OverviewApi.getProjectOverview(projectId, taskId)
    if (
      generation === overviewGeneration &&
      selectedProject.value?.id === projectId &&
      selectedTaskId.value === taskId
    )
      projectOverview.value = data
  } catch {
    /* A failed overview must not replace task results or show stale counters. */
  }
}
const routeToWorkspace = async (changes: Record<string, string | undefined>, replace = false) => {
  if (!(await confirmWorkspaceLeave())) return false
  const next = { ...workspaceQuery.value, ...changes }
  if (Object.hasOwn(changes, 'projectId'))
    return router[replace ? 'replace' : 'push']({ path: route.path, query: next })
  // The platform keys routed pages by fullPath. Keep local section/task changes
  // inside this workspace, reflecting them in the URL without creating new tabs.
  const target = router.resolve({ path: route.path, query: next })
  window.history.replaceState(
    { ...window.history.state, current: target.fullPath },
    '',
    target.fullPath
  )
  workspaceQuery.value = next
  return true
}
const openWorkbench = (project: ProjectApi.ProjectVO) =>
  routeToWorkspace({ projectId: project.id, taskId: undefined, section: 'overview' })
const closeWorkbench = () =>
  routeToWorkspace({ projectId: undefined, taskId: undefined, section: undefined })
const navigateSection = (section: WorkspaceSection) => {
  if (!navigationGroups.value.some((group) => group.items.some((item) => item.name === section)))
    return
  return routeToWorkspace({ section, taskId: selectedTaskId.value })
}
const selectWorkspaceTask = (taskId: string) =>
  routeToWorkspace({ taskId, section: workbenchTab.value })
const handleTaskCreated = async (taskId: string, projectId: string) => {
  if (selectedProject.value?.id !== projectId) return
  await routeToWorkspace({ taskId, section: 'analysis' })
}
const handleTaskChange = (task?: AnalysisTaskVO) => {
  if (!task || task.projectId !== selectedProject.value?.id) return
  if (task.id !== selectedTaskId.value) {
    void selectWorkspaceTask(task.id)
    return
  }
  selectedTask.value = task
  taskOptions.value = [task, ...taskOptions.value.filter((item) => item.id !== task.id)].slice(
    0,
    21
  )
  void loadProjectOverview()
}
const refreshSelectedTask = async () => {
  if (!selectedProject.value || !selectedTaskId.value) return
  const projectId = selectedProject.value.id,
    taskId = selectedTaskId.value,
    generation = workspaceGeneration
  try {
    const task = await AnalysisApi.getAnalysisTask(projectId, taskId)
    if (generation !== workspaceGeneration || selectedTaskId.value !== taskId) return
    taskError.value = ''
    handleTaskChange(task)
  } catch {
    if (generation === workspaceGeneration)
      taskError.value = '刷新失败，保留最后一次任务状态；请重试。'
  }
}
const canEditProject = computed(
  () => Boolean(selectedProject.value?.permission.canEdit) && checkPermi(['rpglema:project:update'])
)
const canManageMembers = computed(
  () =>
    Boolean(selectedProject.value?.permission.canEdit) &&
    checkPermi(['rpglema:project-member:manage'])
)
const canQuerySource = computed(() => checkPermi(['rpglema:source:query']))
const canQueryAnalysis = computed(() => checkPermi(['rpglema:analysis:query']))
const canQueryModels = computed(() => canQueryAnalysis.value && checkPermi(['rpglema:model:query']))
const canQueryRelations = computed(
  () => canQueryAnalysis.value && checkPermi(['rpglema:relation:query'])
)
const canQueryRules = computed(() => canQueryAnalysis.value && checkPermi(['rpglema:rule:query']))
const canQueryRisks = computed(() => canQueryAnalysis.value && checkPermi(['rpglema:risk:query']))
const canQueryPlanning = computed(
  () =>
    canQueryAnalysis.value &&
    checkPermi(['rpglema:migration:query']) &&
    checkPermi(['rpglema:test:query']) &&
    checkPermi(['rpglema:roadmap:query']) &&
    checkPermi(['rpglema:tag:query'])
)
const dependencyReturn = ref<{ section: WorkspaceSection; name: string; trigger?: HTMLElement }>()
const returnFromDependencies = async () => {
  const origin = dependencyReturn.value
  if (!origin) return
  if ((await navigateSection(origin.section)) === false) return
  await nextTick()
  origin.trigger?.focus()
}
const dependencySeed = ref<import('@/api/rpglema/dependency').DependencySeed>()
watch(
  () => [selectedProject.value?.id, selectedTaskId.value],
  () => {
    dependencySeed.value = undefined
    dependencyReturn.value = undefined
  }
)
const openDependencies = async (seed: import('@/api/rpglema/dependency').DependencySeed) => {
  const origin = {
    section: workbenchTab.value,
    name: seed.name,
    trigger: document.activeElement instanceof HTMLElement ? document.activeElement : undefined
  }
  if ((await navigateSection('relations')) === false) return
  dependencyReturn.value = origin
  dependencySeed.value = seed
}
const canQueryGraph = computed(() => canQueryAnalysis.value && checkPermi(['rpglema:graph:query']))
const canQueryAi = computed(() => canQueryAnalysis.value && checkPermi(['rpglema:ai:query']))
const canQueryOverview = computed(() => checkPermi(['rpglema:overview:query']))
const canQueryReports = computed(() => checkPermi(['rpglema:report:query']))
const canGenerateReport = computed(
  () =>
    canQueryAnalysis.value &&
    Boolean(selectedProject.value?.permission.canAnalyze) &&
    checkPermi(['rpglema:report:generate'])
)
const canExportReport = computed(
  () =>
    Boolean(selectedProject.value?.permission.canExportReport) &&
    checkPermi(['rpglema:report:export'])
)
const canRunAnalysis = computed(
  () =>
    Boolean(selectedProject.value?.permission.canAnalyze) && checkPermi(['rpglema:analysis:run'])
)
const canUploadSource = computed(
  () =>
    Boolean(selectedProject.value?.permission.canUpload) && checkPermi(['rpglema:source:upload'])
)
const canEditSource = computed(
  () => Boolean(selectedProject.value?.permission.canEdit) && checkPermi(['rpglema:source:update'])
)
const canDeleteProject = computed(
  () => checkPermi(['rpglema:project:delete']) && checkPermi(['rpglema:project:admin'])
)

const navigationGroups = computed(() => {
  const item = (name: WorkspaceSection, label: string, visible = true) => ({ name, label, visible })
  return [
    {
      label: '准备与分析',
      items: [
        item('overview', '项目概览'),
        item('source', '源码与版本', canQuerySource.value),
        item('analysis', '分析任务', canQueryAnalysis.value)
      ]
    },
    {
      label: '理解与追踪',
      items: [
        item('program-models', '程序', canQueryModels.value),
        item('database-models', '数据库', canQueryModels.value),
        item(
          'file-structures',
          '显示 / 打印 / 绑定结构',
          canQueryAnalysis.value && canQuerySource.value
        ),
        item('relations', '依赖与影响', canQueryRelations.value),
        item('lineage', '血缘证据', canQueryRelations.value),
        item('graph', '图查询', canQueryGraph.value)
      ]
    },
    {
      label: '评审与成果',
      items: [
        item('business-rules', '业务规则', canQueryRules.value),
        item('risks', '风险', canQueryRisks.value),
        item('planning', '迁移规划', canQueryPlanning.value),
        item('reports', '报告', canQueryReports.value),
        item('ai', 'AI 辅助', canQueryAi.value)
      ]
    },
    {
      label: '项目管理',
      items: [
        item('settings', '项目设置', canEditProject.value),
        item('members', '成员', canManageMembers.value)
      ]
    }
  ]
    .map((group) => ({ ...group, items: group.items.filter((item) => item.visible) }))
    .filter((group) => group.items.length)
})
const activeSectionLabel = computed(
  () =>
    navigationGroups.value
      .flatMap((group) => group.items)
      .find((item) => item.name === workbenchTab.value)?.label || '项目概览'
)
const applySection = async () => {
  const requested = workspaceSection(workspaceQuery.value.section)
  const allowed = navigationGroups.value
    .flatMap((group) => group.items)
    .some((item) => item.name === requested)
  if (workspaceScroll.value) sectionScroll.set(workbenchTab.value, workspaceScroll.value.scrollTop)
  workbenchTab.value = allowed ? requested : 'overview'
  visitedSections.value.add(workbenchTab.value)
  navigationOpen.value = false
  await nextTick()
  workspaceScroll.value?.scrollTo({ top: sectionScroll.get(workbenchTab.value) || 0 })
}
const loadWorkspace = async () => {
  const generation = ++workspaceGeneration
  if (!workbenchRequested.value) {
    selectedProject.value = undefined
    selectedTask.value = undefined
    taskOptions.value = []
    projectOverview.value = undefined
    detailLoading.value = false
    tasksLoading.value = false
    workspaceError.value = ''
    taskError.value = ''
    return
  }
  const projectId = workspaceId(workspaceQuery.value.projectId)
  const requestedTaskId = workspaceId(workspaceQuery.value.taskId)
  workspaceError.value = ''
  taskError.value = ''
  if (!projectId || (workspaceQuery.value.taskId !== undefined && !requestedTaskId)) {
    selectedProject.value = undefined
    selectedTask.value = undefined
    taskOptions.value = []
    detailLoading.value = false
    tasksLoading.value = false
    workspaceError.value = '项目或任务地址无效，请返回项目列表重新进入。'
    return
  }
  const projectChanged = selectedProject.value?.id !== projectId
  if (projectChanged) {
    selectedProject.value = undefined
    selectedTask.value = undefined
    taskOptions.value = []
    projectOverview.value = undefined
    visitedSections.value = new Set(['overview'])
    sectionScroll.clear()
    workbenchTab.value = 'overview'
  }
  detailLoading.value = projectChanged
  try {
    if (projectChanged) {
      const project = await ProjectApi.getProject(projectId)
      if (generation !== workspaceGeneration) return
      selectedProject.value = project
    }
    if (canQueryAnalysis.value) {
      const taskId = requestedTaskId || selectedTaskId.value || selectedProject.value?.latestTaskId
      if (projectChanged || taskId !== selectedTaskId.value) {
        selectedTask.value = undefined
        projectOverview.value = undefined
        tasksLoading.value = true
        const [task, page] = await Promise.all([
          taskId ? AnalysisApi.getAnalysisTask(projectId, taskId) : Promise.resolve(undefined),
          AnalysisApi.getAnalysisTaskPage(projectId, { pageNo: 1, pageSize: 20 })
        ])
        if (generation !== workspaceGeneration) return
        selectedTask.value = task
        taskOptions.value = task
          ? [task, ...page.list.filter((item) => item.id !== task.id)]
          : page.list
      }
    }
    if (generation !== workspaceGeneration) return
    await applySection()
    void loadProjectOverview()
  } catch {
    if (generation !== workspaceGeneration) return
    if (projectChanged && !selectedProject.value)
      workspaceError.value = '当前身份无法访问此项目，或项目已不可用。'
    else {
      selectedTask.value = undefined
      taskOptions.value = []
      taskError.value = '无法读取所选任务，请核对任务归属和权限后重试。'
    }
  } finally {
    if (generation === workspaceGeneration) {
      detailLoading.value = false
      tasksLoading.value = false
    }
  }
}
const reloadWorkspace = () => loadWorkspace()
watch(
  () => route.query,
  (query) => {
    if (pageActive.value) workspaceQuery.value = { ...query }
  }
)
watch(
  workspaceQuery,
  () => {
    if (pageActive.value) void loadWorkspace()
  },
  { immediate: true }
)
onActivated(() => {
  pageActive.value = true
  if (workspaceQuery.value.projectId !== route.query.projectId)
    workspaceQuery.value = { ...route.query }
})
onDeactivated(() => {
  pageActive.value = false
  workspaceGeneration++
  overviewGeneration++
})
watch(selectedTaskId, () => {
  sectionScroll.clear()
  void loadProjectOverview()
})

const projectStatusMeta = (status: string) => {
  const statuses: Record<
    string,
    { label: string; type: 'success' | 'warning' | 'danger' | 'info' }
  > = {
    CREATED: { label: '已创建', type: 'info' },
    UPLOADED: { label: '已上传', type: 'info' },
    ANALYZING: { label: '分析中', type: 'warning' },
    ANALYZED: { label: '分析完成', type: 'success' },
    PARTIAL: { label: '部分完成', type: 'warning' },
    FAILED: { label: '失败', type: 'danger' },
    ARCHIVED: { label: '归档', type: 'info' }
  }
  return statuses[status] || { label: status, type: 'info' as const }
}

const projectFormRef = ref<InstanceType<typeof ProjectForm>>()
const openProjectForm = (type: 'create' | 'update', id?: ProjectApi.RpglemaId) =>
  projectFormRef.value?.open(type, id)
const handleProjectSaved = async () => {
  await loadProjects()
  if (selectedProject.value) {
    selectedProject.value = await ProjectApi.getProject(selectedProject.value.id)
  }
}

const removeProject = async (project: ProjectApi.ProjectVO) => {
  try {
    await message.confirm(`确认删除项目“${project.projectName}”吗？该操作仅允许应用管理员执行。`)
    await ProjectApi.deleteProject(project.id)
    message.success('项目已删除')
    await loadProjects()
  } catch {}
}

onMounted(() => {
  window.addEventListener('storage', handleTenantStorageChange)
  tenantContextChanged.value = currentTenant() !== initialTenant
  if (!tenantContextChanged.value) return loadProjects()
})
onBeforeUnmount(() => {
  window.removeEventListener('storage', handleTenantStorageChange)
  workspaceGeneration++
  overviewGeneration++
})
</script>

<style scoped>
.project-workspace {
  background: var(--el-bg-color);
  border: 1px solid var(--el-border-color-light);
  border-radius: 8px;
}
.workspace-heading {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  padding: 18px 20px;
  border-bottom: 1px solid var(--el-border-color-light);
}
.workspace-title {
  min-width: 0;
}
.workspace-title span {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.workspace-title h1 {
  margin: 2px 0 0;
  font-size: 20px;
  font-weight: 500;
  overflow-wrap: anywhere;
}
.workspace-context {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
  align-items: center;
  padding: 14px 20px;
  border-bottom: 1px solid var(--el-border-color-light);
}
.workspace-task-select {
  width: 310px;
  max-width: 100%;
}
.workspace-error {
  width: 100%;
  margin: 0;
  color: var(--el-color-danger);
}
.workspace-layout {
  display: grid;
  grid-template-columns: 180px minmax(0, 1fr);
}
.workspace-nav {
  max-height: calc(100vh - 260px);
  overflow: auto;
  border-right: 1px solid var(--el-border-color-light);
  padding: 10px;
}
.workspace-nav-group {
  margin-bottom: 12px;
}
.workspace-nav-group p {
  font-size: 12px;
  color: var(--el-text-color-secondary);
  padding: 0 10px;
}
.workspace-nav-group button {
  display: block;
  width: 100%;
  margin: 3px 0;
  padding: 10px;
  border: 0;
  border-radius: 5px;
  text-align: left;
  font: inherit;
  color: var(--el-text-color-primary);
  background: transparent;
  cursor: pointer;
  overflow-wrap: anywhere;
}
.workspace-nav-group button:hover {
  background: var(--el-fill-color-light);
}
.workspace-nav-group button[aria-current='page'] {
  color: var(--el-color-primary);
  background: var(--el-color-primary-light-9);
}
.workspace-scroll {
  min-width: 0;
  padding: 20px;
  max-height: calc(100vh - 260px);
  min-height: 380px;
  overflow: auto;
}
.workspace-nav-toggle {
  display: none;
}
.workspace-actions {
  display: flex;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 16px;
}
.workspace-actions .el-button + .el-button {
  margin-left: 0;
}
.workspace-overview-title {
  margin: 0 0 10px;
  font-size: 16px;
  font-weight: 500;
}
@media (max-width: 760px) {
  .workspace-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .workspace-nav {
    max-height: 45vh;
    border-right: 0;
    border-bottom: 1px solid var(--el-border-color-light);
  }
  .workspace-nav-toggle {
    display: inline-flex;
  }
  .workspace-nav-groups {
    display: none;
  }
  .workspace-nav-groups.is-open {
    display: block;
  }
  .workspace-context,
  .workspace-heading,
  .workspace-scroll {
    padding: 12px;
  }
  .workspace-scroll {
    max-height: none;
  }
}
</style>
