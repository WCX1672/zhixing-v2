<template>
  <header class="app-header">
    <div class="left">
      <strong>{{ title }}</strong>
      <nav>
        <RouterLink :to="{ name: 'chat' }">AI 对话</RouterLink>
        <RouterLink :to="{ name: 'learning' }">学习中心</RouterLink>
        <RouterLink :to="{ name: 'orders' }">我的订单</RouterLink>
        <RouterLink :to="{ name: 'coupons' }">优惠券</RouterLink>
        <RouterLink :to="{ name: 'points' }">积分榜单</RouterLink>
        <RouterLink v-if="auth.isAdmin" :to="{ name: 'admin' }">管理端</RouterLink>
      </nav>
    </div>
    <div class="right">
      <span class="user">{{ auth.name || '学员' }}</span>
      <button @click="logout">退出</button>
    </div>
  </header>
</template>

<script setup lang="ts">
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

defineProps<{ title: string }>()

const router = useRouter()
const auth = useAuthStore()

function logout() {
  auth.logout()
  void router.push({ name: 'login' })
}
</script>

<style scoped>
.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 24px;
  background: var(--surface);
  border-bottom: 1px solid var(--border);
}

.left {
  display: flex;
  align-items: center;
  gap: 24px;
}

strong {
  font-size: 15px;
}

nav {
  display: flex;
  gap: 16px;
}

nav a {
  color: var(--text-muted);
  text-decoration: none;
  font-size: 13px;
  padding-bottom: 2px;
}

nav a.router-link-active {
  color: var(--text);
  border-bottom: 2px solid var(--brand);
}

.right {
  display: flex;
  align-items: center;
  gap: 12px;
}

.user {
  font-size: 13px;
  color: var(--text-muted);
}

button {
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--bg);
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
}
</style>