<template>
  <div>
    <div class="mb-12px flex items-center justify-between">
      <span class="text-14px text-gray-500">成员权限由平台按钮权限和项目角色共同决定。</span>
      <el-button v-if="editable" type="primary" @click="openMemberForm()">
        <Icon icon="ep:plus" class="mr-5px" />添加成员
      </el-button>
    </div>
    <el-table v-loading="loading" :data="members" stripe>
      <el-table-column label="用户" min-width="180"><template #default="{ row }"><span :title="`内部 ID：${row.userId}`">{{ row.nickname || '用户名称不可用' }}</span></template></el-table-column>
      <el-table-column label="项目角色" min-width="130">
        <template #default="scope">
          <el-tag :type="scope.row.projectRole === 'PROJECT_OWNER' ? 'success' : 'info'">
            {{ scope.row.projectRole === 'PROJECT_OWNER' ? '项目负责人' : '查看者' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="scope">
          <el-tag :type="scope.row.enabled ? 'success' : 'danger'">
            {{ scope.row.enabled ? '启用' : '停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="备注" prop="remark" min-width="180" show-overflow-tooltip />
      <el-table-column v-if="editable" label="操作" width="130" fixed="right">
        <template #default="scope">
          <el-button link type="primary" @click="openMemberForm(scope.row)">编辑</el-button>
          <el-button link type="danger" @click="removeMember(scope.row)">移除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <Dialog v-model="dialogVisible" title="项目成员" width="560px">
      <el-form ref="formRef" :model="formData" :rules="rules" label-width="90px">
        <el-form-item label="用户" prop="userId">
          <el-select
            v-model="formData.userId"
            :disabled="editing"
            :loading="userLoading"
            filterable
            class="w-100%"
            placeholder="请选择当前租户用户"
          >
            <el-option
              v-for="user in users"
              :key="String(user.id)"
              :label="formatUserOption(user)"
              :value="String(user.id)"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="项目角色" prop="projectRole">
          <el-radio-group v-model="formData.projectRole">
            <el-radio value="PROJECT_OWNER">项目负责人</el-radio>
            <el-radio value="VIEWER">查看者</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="状态" prop="enabled">
          <el-switch v-model="formData.enabled" />
        </el-form-item>
        <el-form-item label="备注" prop="remark">
          <el-input v-model="formData.remark" type="textarea" maxlength="512" show-word-limit />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button type="primary" :disabled="saving" @click="saveMember">确定</el-button>
        <el-button @click="dialogVisible = false">取消</el-button>
      </template>
    </Dialog>
  </div>
</template>

<script setup lang="ts">
import type { FormInstance, FormRules } from 'element-plus'
import * as ProjectApi from '@/api/rpglema/project'
import { getSimpleUserList, type UserVO } from '@/api/system/user'

defineOptions({ name: 'RpglemaProjectMembers' })

const props = defineProps<{ projectId: ProjectApi.RpglemaId; editable: boolean }>()
const message = useMessage()
const loading = ref(false)
const saving = ref(false)
const userLoading = ref(false)
const members = ref<ProjectApi.ProjectMemberVO[]>([])
const users = ref<UserVO[]>([])
const dialogVisible = ref(false)
const editing = ref(false)
const formRef = ref<FormInstance>()
const formData = reactive<ProjectApi.ProjectMemberSaveReqVO>({
  userId: '',
  projectRole: 'VIEWER',
  enabled: true,
  remark: ''
})
const rules: FormRules = {
  userId: [{ required: true, message: '请选择用户', trigger: 'change' }],
  projectRole: [{ required: true, message: '请选择项目角色', trigger: 'change' }]
}

const formatUserOption = (user: UserVO) => {
  const displayName = user.nickname || String(user.id)
  return user.username ? `${displayName} (${user.username})` : displayName
}

const loadMembers = async () => {
  loading.value = true
  try {
    members.value = await ProjectApi.getProjectMembers(props.projectId)
  } finally {
    loading.value = false
  }
}

const loadUsers = async () => {
  if (users.value.length) return
  userLoading.value = true
  try {
    users.value = await getSimpleUserList()
  } finally {
    userLoading.value = false
  }
}

const openMemberForm = async (member?: ProjectApi.ProjectMemberVO) => {
  editing.value = Boolean(member)
  Object.assign(formData, {
    userId: member?.userId ?? '',
    projectRole: member?.projectRole ?? 'VIEWER',
    enabled: member?.enabled ?? true,
    remark: member?.remark ?? ''
  })
  dialogVisible.value = true
  await loadUsers()
}

const saveMember = async () => {
  await formRef.value?.validate()
  saving.value = true
  try {
    await ProjectApi.saveProjectMember(props.projectId, formData)
    message.success('项目成员已保存')
    dialogVisible.value = false
    await loadMembers()
  } finally {
    saving.value = false
  }
}

const removeMember = async (member: ProjectApi.ProjectMemberVO) => {
  try {
    await message.confirm(`确认移除成员“${member.nickname}”吗？`)
    await ProjectApi.deleteProjectMember(props.projectId, member.id)
    message.success('项目成员已移除')
    await loadMembers()
  } catch {}
}

watch(
  () => props.projectId,
  () => {
    members.value = []
    loadMembers().catch(() => undefined)
  },
  { immediate: true }
)
</script>
