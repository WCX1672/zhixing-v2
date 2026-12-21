<template>
  <router-view />
</template>

<script setup lang="ts">
import { onMounted } from 'vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()

// 老会话（登录时还没存 role）在刷新后补一次角色，避免管理端入口时有时无
onMounted(() => {
  void auth.ensureRole()
})
</script>