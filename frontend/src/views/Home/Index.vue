<template>
  <div class="flex flex-col gap-16px">
    <el-card shadow="never">
      <div class="flex items-center gap-16px">
        <img alt="Nex Logo" class="h-56px w-56px" src="@/assets/svgs/nex-logo.svg" />
        <div>
          <h1 class="m-0 text-24px font-700">Nex 应用开发平台</h1>
          <p class="mb-0 mt-8px text-14px text-[var(--el-text-color-secondary)]">
            欢迎回来，{{ username }}。从统一平台快速进入系统管理、基础设施与流程中心。
          </p>
        </div>
      </div>
    </el-card>

    <el-row :gutter="16">
      <el-col v-for="item in capabilities" :key="item.title" :lg="8" :md="8" :sm="24" :xs="24">
        <el-card class="mb-16px" shadow="hover">
          <div class="flex items-start gap-12px">
            <div
              class="h-40px w-40px flex items-center justify-center rounded-10px bg-[var(--el-color-primary-light-9)]"
            >
              <Icon :icon="item.icon" :size="22" color="var(--el-color-primary)" />
            </div>
            <div>
              <div class="text-16px font-600">{{ item.title }}</div>
              <div class="mt-6px text-13px leading-20px text-[var(--el-text-color-secondary)]">
                {{ item.description }}
              </div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script lang="ts" setup>
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'Index' })

const userStore = useUserStore()
const username = computed(() => userStore.getUser.nickname || '管理员')

const capabilities = [
  {
    title: '系统管理',
    description: '统一维护用户、组织、角色、权限与平台配置。',
    icon: 'ep:setting'
  },
  {
    title: '基础设施',
    description: '集中管理文件、任务、日志、接口与运行监控。',
    icon: 'ep:monitor'
  },
  {
    title: '流程中心',
    description: '设计、发布和跟踪业务流程，支撑应用审批协作。',
    icon: 'ep:connection'
  }
]
</script>
