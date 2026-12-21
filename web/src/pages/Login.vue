<template>
  <div class="login-page">
    <form class="login-card" @submit.prevent="submit">
      <h1>知行课堂</h1>
      <p class="subtitle">AI 学习助手 · 重构版</p>

      <label>
        手机号
        <input v-model="phone" autocomplete="username" placeholder="13800000001" />
      </label>

      <label>
        密码
        <input v-model="password" type="password" autocomplete="current-password" placeholder="123456" />
      </label>

      <p v-if="error" class="error">{{ error }}</p>

      <button type="submit" :disabled="loading">{{ loading ? '登录中…' : '登录' }}</button>
      <p class="hint">演示账号：13800000001 / 123456</p>
    </form>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()

const phone = ref('13800000001')
const password = ref('123456')
const loading = ref(false)
const error = ref('')

async function submit() {
  loading.value = true
  error.value = ''
  try {
    await auth.login(phone.value.trim(), password.value)
    await router.push({ name: 'chat' })
  } catch (err) {
    error.value = err instanceof Error ? err.message : '登录失败'
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.login-page {
  min-height: 100vh;
  display: grid;
  place-items: center;
  background: var(--bg);
}

.login-card {
  width: 340px;
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 32px 28px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 14px;
}

h1 {
  margin: 0;
  font-size: 22px;
}

.subtitle {
  margin: 0 0 6px;
  color: var(--text-muted);
  font-size: 13px;
}

label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  color: var(--text-muted);
}

input {
  padding: 10px 12px;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--bg);
  color: var(--text);
  font-size: 14px;
  outline: none;
}

input:focus {
  border-color: var(--brand);
}

button {
  margin-top: 6px;
  padding: 10px;
  border: none;
  border-radius: 8px;
  background: var(--brand);
  color: #05301a;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}

button:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.error {
  margin: 0;
  color: #e8463a;
  font-size: 13px;
}

.hint {
  margin: 0;
  color: var(--text-muted);
  font-size: 12px;
  text-align: center;
}
</style>