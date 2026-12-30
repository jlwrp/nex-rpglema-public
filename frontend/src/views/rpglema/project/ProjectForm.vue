<template>
  <Dialog
    v-model="dialogVisible"
    :before-close="projectEdit.close"
    :title="formType === 'create' ? '创建项目' : '编辑项目'"
  >
    <el-form
      ref="formRef"
      v-loading="formLoading"
      :model="formData"
      :disabled="formLoading"
      :rules="formRules"
      label-width="110px"
    >
      <el-form-item label="项目编码" prop="projectCode">
        <el-input v-model="formData.projectCode" :disabled="formType === 'update'" maxlength="64" />
      </el-form-item>
      <el-form-item label="项目名称" prop="projectName">
        <el-input v-model="formData.projectName" maxlength="128" />
      </el-form-item>
      <el-form-item label="系统名称" prop="systemName">
        <el-input v-model="formData.systemName" maxlength="128" />
      </el-form-item>
      <el-form-item label="子系统名称" prop="subsystemName">
        <el-input v-model="formData.subsystemName" maxlength="128" />
      </el-form-item>
      <el-form-item label="源码来源" prop="sourceOrigin">
        <el-input v-model="formData.sourceOrigin" maxlength="32" placeholder="例如：IBM i" />
      </el-form-item>
      <el-form-item label="默认编码" prop="defaultEncoding">
        <el-input
          v-model="formData.defaultEncoding"
          maxlength="32"
          placeholder="留空则由后端策略处理"
        />
      </el-form-item>
      <el-form-item label="迁移基础包" prop="basePackage">
        <el-input v-model="formData.basePackage" maxlength="255" />
      </el-form-item>
      <el-form-item label="项目描述" prop="description">
        <el-input
          v-model="formData.description"
          type="textarea"
          :rows="3"
          maxlength="1024"
          show-word-limit
        />
      </el-form-item>
      <el-form-item label="备注" prop="remark">
        <el-input
          v-model="formData.remark"
          type="textarea"
          :rows="2"
          maxlength="1024"
          show-word-limit
        />
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button type="primary" :disabled="formLoading" @click="submitForm">确定</el-button>
      <el-button @click="projectEdit.close()">取消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { useWorkspaceEdit } from './workspaceEdits'
import type { FormInstance, FormRules } from 'element-plus'
import * as ProjectApi from '@/api/rpglema/project'

defineOptions({ name: 'RpglemaProjectForm' })

const message = useMessage()
const dialogVisible = ref(false)
const formLoading = ref(false)
const formType = ref<'create' | 'update'>('create')
const projectId = ref<ProjectApi.RpglemaId>()
const formRef = ref<FormInstance>()
const formData = reactive<ProjectApi.ProjectSaveReqVO>({
  projectCode: '',
  projectName: '',
  systemName: '',
  subsystemName: '',
  description: '',
  sourceOrigin: '',
  defaultEncoding: '',
  basePackage: '',
  remark: ''
})
const projectEdit = useWorkspaceEdit(
  '项目编辑',
  dialogVisible,
  () => formData,
  () => submitForm()
)
const formRules: FormRules = {
  projectCode: [{ required: true, message: '项目编码不能为空', trigger: 'blur' }],
  projectName: [{ required: true, message: '项目名称不能为空', trigger: 'blur' }]
}

const resetForm = () => {
  Object.assign(formData, {
    projectCode: '',
    projectName: '',
    systemName: '',
    subsystemName: '',
    description: '',
    sourceOrigin: '',
    defaultEncoding: '',
    basePackage: '',
    remark: ''
  })
  projectId.value = undefined
  formRef.value?.resetFields()
}

const closeBeforeReopen = async () => {
  await projectEdit.close()
  return !dialogVisible.value
}
const open = async (type: 'create' | 'update', id?: ProjectApi.RpglemaId) => {
  if (formLoading.value) return
  if (dialogVisible.value && !(await closeBeforeReopen())) return
  formType.value = type
  resetForm()
  projectEdit.capture()
  dialogVisible.value = true
  if (type === 'update' && id) {
    formLoading.value = true
    projectEdit.saving.value = true
    try {
      projectId.value = id
      const project = await ProjectApi.getProject(id)
      Object.assign(formData, {
        projectCode: project.projectCode,
        projectName: project.projectName,
        systemName: project.systemName || '',
        subsystemName: project.subsystemName || '',
        description: project.description || '',
        sourceOrigin: project.sourceOrigin || '',
        defaultEncoding: project.defaultEncoding || '',
        basePackage: project.basePackage || '',
        remark: project.remark || ''
      })
      projectEdit.capture()
    } finally {
      projectEdit.saving.value = false
      formLoading.value = false
    }
  }
}
defineExpose({ open })

const emit = defineEmits<{ success: [] }>()
const submitForm = async (): Promise<void> => {
  if (formLoading.value || !formRef.value) return
  formLoading.value = true
  projectEdit.saving.value = true
  try {
    await formRef.value.validate()
    if (formType.value === 'create') {
      await ProjectApi.createProject({ ...formData })
      message.success('项目创建成功')
    } else if (projectId.value) {
      await ProjectApi.updateProject(projectId.value, { ...formData })
      message.success('项目更新成功')
    }
    projectEdit.capture()
    dialogVisible.value = false
    emit('success')
  } finally {
    projectEdit.saving.value = false
    formLoading.value = false
  }
}
</script>
