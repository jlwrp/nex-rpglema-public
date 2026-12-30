<template>
  <div>
    <SourceVersions
      ref="versionPanel"
      :project-id="projectId"
      :can-upload="canUpload"
      :can-run="canRun"
      @published="refreshAll"
      @task-created="(taskId, projectId) => emit('taskCreated', taskId, projectId)"
    />
    <div v-if="false" class="mb-12px flex flex-wrap items-center gap-8px">
      <el-button v-if="canUpload" type="primary" :loading="uploading" @click="zipInput?.click()">
        <Icon icon="ep:upload" class="mr-5px" />上传 ZIP
      </el-button>
      <el-button v-if="canUpload" :loading="uploading" @click="directoryInput?.click()">
        <Icon icon="ep:folder-add" class="mr-5px" />上传目录
      </el-button>
      <el-button @click="refreshAll"><Icon icon="ep:refresh" class="mr-5px" />刷新</el-button>
      <span class="text-13px text-gray-500">
        压缩包仅支持 ZIP，不支持 RAR；在线查看默认读取前 500 行，源码始终按纯文本显示。
      </span>
      <input
        ref="zipInput"
        class="hidden"
        type="file"
        accept=".zip,application/zip"
        @change="handleZip"
      />
      <input
        ref="directoryInput"
        class="hidden"
        type="file"
        multiple
        webkitdirectory
        @change="handleDirectory"
      />
    </div>

    <el-alert
      v-if="uploading"
      class="mb-12px"
      type="info"
      show-icon
      :closable="false"
      title="正在上传并登记源码"
      description="文件较多时需要一些时间，请等待结果，勿重复上传或关闭页面。"
    />
    <el-tabs v-model="sourceTab">
      <el-tab-pane label="源码目录" name="tree">
        <div class="source-layout">
          <el-card shadow="never" class="source-tree-card">
            <el-tree
              v-loading="treeLoading"
              :data="tree"
              node-key="key"
              :props="{ label: 'title', children: 'children' }"
              highlight-current
              @node-click="openTreeNode"
            />
          </el-card>
          <el-card shadow="never" class="source-preview-card">
            <template #header>
              <div class="flex items-center justify-between gap-12px">
                <span>{{ content?.relativePath || '选择文件查看源码' }}</span>
                <div v-if="selectedFile" class="flex items-center gap-8px">
                  <span v-if="content" class="text-13px text-gray-500">
                    第 {{ lineStart }}–{{ visibleEndLine }} 行 / 共 {{ content.lineCount }} 行
                  </span>
                  <el-button :disabled="lineStart <= 1 || contentLoading" @click="changePage(-1)"
                    >上一段</el-button
                  >
                  <el-button
                    :disabled="!content || visibleEndLine >= content.lineCount || contentLoading"
                    @click="changePage(1)"
                  >
                    下一段
                  </el-button>
                  <el-button v-if="canEdit" link type="primary" @click="openEdit(selectedFile)">
                    修正元数据
                  </el-button>
                </div>
              </div>
            </template>
            <el-empty v-if="!content && !contentLoading" description="请从左侧选择源码文件" />
            <div v-loading="contentLoading" class="source-code">
              <div v-for="line in content?.lines || []" :key="line.lineNo" class="source-line">
                <span class="line-number">{{ line.lineNo }}</span
                ><code>{{ line.content }}</code>
              </div>
            </div>
          </el-card>
        </div>
      </el-tab-pane>

      <el-tab-pane label="文件列表" name="files">
        <el-form :model="query" inline class="mb-8px">
          <el-form-item label="关键词"
            ><el-input v-model="query.keyword" clearable @keyup.enter="search"
          /></el-form-item>
          <el-form-item label="文件类型"
            ><el-input v-model="query.fileType" clearable @keyup.enter="search"
          /></el-form-item>
          <el-form-item label="解析状态"
            ><el-input v-model="query.parseStatus" clearable @keyup.enter="search"
          /></el-form-item>
          <el-form-item>
            <el-button type="primary" @click="search"
              ><Icon icon="ep:search" class="mr-5px" />查询</el-button
            >
            <el-button @click="resetSearch">重置</el-button>
          </el-form-item>
        </el-form>
        <el-table v-loading="fileLoading" :data="files" stripe @row-dblclick="openFile">
          <el-table-column
            label="相对路径"
            prop="relativePath"
            min-width="260"
            show-overflow-tooltip
          />
          <el-table-column label="类型" prop="fileType" width="110" />
          <el-table-column label="编码" prop="encoding" width="110" />
          <el-table-column label="行数" prop="lineCount" width="90" />
          <el-table-column label="解析状态" prop="parseStatus" width="120" />
          <el-table-column label="大小" width="110">
            <template #default="scope">{{ formatBytes(scope.row.fileSize) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right">
            <template #default="scope">
              <el-button link type="primary" @click="openFile(scope.row)">查看</el-button>
              <el-button v-if="canEdit" link type="primary" @click="openEdit(scope.row)"
                >修正</el-button
              >
            </template>
          </el-table-column>
        </el-table>
        <Pagination
          v-model:limit="query.pageSize"
          v-model:page="query.pageNo"
          :total="fileTotal"
          @pagination="loadFiles"
        />
      </el-tab-pane>

      <el-tab-pane label="上传批次" name="batches">
        <el-table v-loading="batchLoading" :data="batches" stripe>
          <el-table-column label="批次号" prop="batchNo" min-width="220" />
          <el-table-column label="方式" prop="uploadType" width="110" />
          <el-table-column
            label="原始文件"
            prop="originalFileName"
            min-width="200"
            show-overflow-tooltip
          />
          <el-table-column label="文件数" prop="fileCount" width="100" />
          <el-table-column label="总大小" width="120">
            <template #default="scope">{{ formatBytes(scope.row.totalSize) }}</template>
          </el-table-column>
          <el-table-column label="状态" prop="uploadStatus" width="110" />
          <el-table-column
            label="上传时间"
            prop="createTime"
            :formatter="dateFormatter"
            min-width="180"
          />
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <Dialog v-model="editVisible" title="修正源码元数据" width="560px">
      <el-form ref="editFormRef" :model="editData" :rules="editRules" label-width="90px">
        <el-form-item label="文件类型" prop="manualFileType">
          <el-input v-model="editData.manualFileType" maxlength="32" />
        </el-form-item>
        <el-form-item label="编码" prop="encoding"
          ><el-input v-model="editData.encoding" maxlength="32"
        /></el-form-item>
        <el-form-item label="说明" prop="description">
          <el-input
            v-model="editData.description"
            type="textarea"
            maxlength="1024"
            show-word-limit
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :disabled="editSaving" @click="saveSource">确定</el-button>
        <el-button @click="editVisible = false">取消</el-button>
      </template>
    </Dialog>
  </div>
</template>

<script setup lang="ts">
import SourceVersions from './SourceVersions.vue'
import type { FormInstance, FormRules } from 'element-plus'
import type { RpglemaId } from '@/api/rpglema/project'
import * as SourceApi from '@/api/rpglema/source'
import { dateFormatter } from '@/utils/formatTime'

defineOptions({ name: 'RpglemaSourceWorkbench' })

const props = defineProps<{
  projectId: RpglemaId
  canUpload: boolean
  canEdit: boolean
  canRun: boolean
}>()
const emit = defineEmits<{ taskCreated: [taskId: RpglemaId, projectId: RpglemaId] }>()
const message = useMessage()
const sourceTab = ref('tree')
const uploading = ref(false)
const treeLoading = ref(false)
const fileLoading = ref(false)
const batchLoading = ref(false)
const contentLoading = ref(false)
const tree = ref<SourceApi.SourceTreeNodeVO[]>([])
const files = ref<SourceApi.SourceFileVO[]>([])
const batches = ref<SourceApi.UploadBatchVO[]>([])
const fileTotal = ref(0)
const content = ref<SourceApi.SourceContentVO>()
const selectedFile = ref<SourceApi.SourceFileVO>()
const lineStart = ref(1)
const linePageSize = 500
const zipInput = ref<HTMLInputElement>()
const directoryInput = ref<HTMLInputElement>()
const query = reactive<SourceApi.SourceFilePageReqVO>({
  pageNo: 1,
  pageSize: 20,
  keyword: '',
  fileType: '',
  parseStatus: ''
})

const loadTree = async () => {
  treeLoading.value = true
  try {
    tree.value = await SourceApi.getSourceTree(props.projectId)
  } finally {
    treeLoading.value = false
  }
}
const loadFiles = async () => {
  fileLoading.value = true
  try {
    const data = await SourceApi.getSourceFilePage(props.projectId, query)
    files.value = data.list
    fileTotal.value = data.total
  } finally {
    fileLoading.value = false
  }
}
const loadBatches = async () => {
  batchLoading.value = true
  try {
    batches.value = await SourceApi.getUploadBatches(props.projectId)
  } finally {
    batchLoading.value = false
  }
}
const refreshAll = async () => Promise.all([loadTree(), loadFiles(), loadBatches()])

const search = () => {
  query.pageNo = 1
  loadFiles()
}
const resetSearch = () => {
  Object.assign(query, { pageNo: 1, keyword: '', fileType: '', parseStatus: '' })
  loadFiles()
}

const loadContent = async (start: number) => {
  if (!selectedFile.value) return
  content.value = undefined
  lineStart.value = Math.max(1, start)
  contentLoading.value = true
  try {
    content.value = await SourceApi.getSourceContent(
      props.projectId,
      selectedFile.value.id,
      lineStart.value,
      lineStart.value + linePageSize - 1
    )
  } finally {
    contentLoading.value = false
  }
}
const openFile = async (file: SourceApi.SourceFileVO) => {
  selectedFile.value = file
  sourceTab.value = 'tree'
  await loadContent(1)
}
const visibleEndLine = computed(() => {
  const lastLine = content.value?.lines.at(-1)?.lineNo
  return lastLine ?? lineStart.value - 1
})
const changePage = (direction: -1 | 1) => {
  loadContent(lineStart.value + direction * linePageSize).catch(() => undefined)
}
const openTreeNode = async (node: SourceApi.SourceTreeNodeVO) => {
  if (node.directory || !node.sourceFileId) return
  const file = await SourceApi.getSourceFile(props.projectId, node.sourceFileId)
  await openFile(file)
}

const handleZip = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) return
  if (!file.name.toLowerCase().endsWith('.zip')) {
    message.error('仅支持 ZIP 压缩包，不支持 RAR；也可直接使用“上传目录”')
    input.value = ''
    return
  }
  uploading.value = true
  try {
    await SourceApi.uploadZip(props.projectId, file)
    message.success('ZIP 源码上传成功')
    await refreshAll()
  } finally {
    uploading.value = false
    input.value = ''
  }
}

const handleDirectory = async (event: Event) => {
  const input = event.target as HTMLInputElement
  const selected = Array.from(input.files || [])
  if (!selected.length) return
  if (!selected.every((file) => file.webkitRelativePath)) {
    message.error('当前浏览器不支持目录相对路径，请改用 ZIP 上传')
    input.value = ''
    return
  }
  uploading.value = true
  try {
    await SourceApi.uploadDirectory(props.projectId, selected)
    message.success('源码目录上传成功')
    await refreshAll()
  } finally {
    uploading.value = false
    input.value = ''
  }
}

const editVisible = ref(false)
const editSaving = ref(false)
const editSourceId = ref<RpglemaId>()
const editIsVersioned = ref(false)
const versionPanel = ref<InstanceType<typeof SourceVersions>>()
const editFormRef = ref<FormInstance>()
const editData = reactive<SourceApi.SourceFileUpdateReqVO>({
  manualFileType: '',
  encoding: '',
  description: ''
})
const editRules: FormRules = {
  manualFileType: [{ required: true, message: '文件类型不能为空', trigger: 'blur' }]
}
const openEdit = (file: SourceApi.SourceFileVO) => {
  editSourceId.value = file.id
  editIsVersioned.value = !!file.sourceVersionId && String(file.sourceVersionId) !== '0'
  Object.assign(editData, {
    manualFileType: file.manualFileType || file.fileType || '',
    encoding: file.encoding || '',
    description: file.description || ''
  })
  editVisible.value = true
}
const saveSource = async () => {
  await editFormRef.value?.validate()
  if (!editSourceId.value) return
  editSaving.value = true
  try {
    if (editIsVersioned.value) {
      await SourceApi.prepareMetadataVersion(props.projectId, editSourceId.value, editData)
      await versionPanel.value?.load()
      message.success('元数据核对完成，请查看源码版本并核对待发布的差异')
    } else {
      await SourceApi.updateSourceFile(props.projectId, editSourceId.value, editData)
      message.success('源码元数据已更新')
    }
    editVisible.value = false
    await Promise.all([loadTree(), loadFiles()])
  } finally {
    editSaving.value = false
  }
}

const formatBytes = (value?: number) => {
  if (value === undefined || value === null) return '-'
  if (value < 1024) return `${value} B`
  if (value < 1024 * 1024) return `${(value / 1024).toFixed(1)} KiB`
  return `${(value / 1024 / 1024).toFixed(1)} MiB`
}

watch(
  () => props.projectId,
  () => {
    tree.value = []
    files.value = []
    batches.value = []
    fileTotal.value = 0
    content.value = undefined
    selectedFile.value = undefined
    lineStart.value = 1
    query.pageNo = 1
    refreshAll().catch(() => undefined)
  },
  { immediate: true }
)
</script>

<style scoped>
.source-layout {
  display: grid;
  grid-template-columns: minmax(240px, 30%) 1fr;
  gap: 12px;
  min-height: 520px;
}

.source-tree-card,
.source-preview-card {
  min-width: 0;
}

.source-code {
  max-height: 65vh;
  min-height: 420px;
  overflow: auto;
  color: #d4d4d4;
  background: #1e1e1e;
  border-radius: 4px;
}

.source-line {
  display: grid;
  grid-template-columns: 64px 1fr;
  min-height: 22px;
  font-family: Consolas, 'Courier New', monospace;
  white-space: pre;
}

.line-number {
  padding-right: 12px;
  color: #858585;
  text-align: right;
  border-right: 1px solid #3c3c3c;
  user-select: none;
}

.source-line code {
  padding-left: 12px;
}

@media (width <= 900px) {
  .source-layout {
    grid-template-columns: 1fr;
  }
}
</style>
