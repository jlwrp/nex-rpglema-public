<template>
  <el-result
    v-if="route.query.reason === 'permissions'"
    icon="warning"
    title="无法加载当前租户权限"
    sub-title="请返回登录时所在的租户，或重新登录。"
  >
    <template #extra>
      <el-button v-if="getVisitTenantId()" type="primary" @click="returnToLoginTenant">
        返回登录租户
      </el-button>
      <el-button @click="restartLogin">重新登录</el-button>
    </template>
  </el-result>
  <Error v-else type="403" @error-click="push('/')" />
</template>
<script lang="ts" setup>
import { CACHE_KEY, deleteUserCache, useCache } from '@/hooks/web/useCache'
import { getVisitTenantId, removeToken } from '@/utils/auth'

defineOptions({ name: 'Error403' })

const route = useRoute()
const { push } = useRouter()
const returnToLoginTenant = () => {
  const { wsCache } = useCache()
  wsCache.delete(CACHE_KEY.VisitTenantId)
  window.location.replace('/')
}
const restartLogin = () => {
  removeToken()
  deleteUserCache()
  window.location.replace('/login')
}
</script>
