<template>
  <div class="chat-layout">
    <aside class="sidebar">
      <div class="brand">知行课堂 · AI</div>
      <nav class="nav">
        <RouterLink :to="{ name: 'learning' }">学习中心</RouterLink>
        <RouterLink :to="{ name: 'orders' }">我的订单</RouterLink>
        <RouterLink :to="{ name: 'coupons' }">优惠券</RouterLink>
        <RouterLink :to="{ name: 'points' }">积分榜单</RouterLink>
        <RouterLink v-if="isAdmin" :to="{ name: 'admin' }">管理端</RouterLink>
      </nav>
      <button class="new-session" :disabled="sending" @click="newSession">＋ 新对话</button>

      <ul class="session-list">
        <li
          v-for="item in sessions"
          :key="item.sessionId"
          :class="['session-item', { active: item.sessionId === currentSessionId }]"
          @click="switchSession(item.sessionId)"
        >
          <span class="title">{{ item.title || '新对话' }}</span>
          <button class="remove" title="删除会话" @click.stop="removeSession(item.sessionId)">×</button>
        </li>
      </ul>

      <button class="logout" @click="logout">退出登录</button>
    </aside>

    <main class="main">
      <header class="topbar">
        <div>
          <strong>知行课堂 AI 学习助手</strong>
          <span class="meta">agentId 1001 · {{ traceId ? `trace ${traceId}` : '未开始' }}</span>
        </div>
        <button v-if="sending" class="stop" @click="stop">停止生成</button>
      </header>

      <section ref="listRef" class="messages">
        <p v-if="messages.length === 0" class="empty">
          试着问：帮我推荐一门适合零基础的课程 / 我的学习进度 / 我想购买《Java 进阶编程实战》/ 这门课多少钱
        </p>

        <div v-for="(message, index) in messages" :key="index" :class="['bubble', message.role.toLowerCase()]">
          <div v-if="message.role === 'ASSISTANT'" class="markdown" v-html="render(message.content)"></div>
          <p v-else class="plain">{{ message.content }}</p>

          <div v-if="message.tools?.length" class="tools">
            <span v-for="(tool, toolIndex) in message.tools" :key="toolIndex" class="tool-tag">
              工具调用 · {{ tool }}
            </span>
          </div>
        </div>

        <p v-if="error" class="error">{{ error }}</p>
      </section>

      <footer class="composer">
        <textarea
          v-model="input"
          rows="2"
          placeholder="输入问题，Enter 发送，Shift+Enter 换行"
          :disabled="sending"
          @keydown.enter.exact.prevent="send"
        ></textarea>
        <button :disabled="sending || !input.trim()" @click="send">发送</button>
      </footer>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { marked } from 'marked'
import { useRouter } from 'vue-router'
import {
  createSession,
  deleteSession,
  listSessions,
  loadMessages,
  stopChat,
  streamChat,
  type SessionItem
} from '@/api/chat'
import { useAuthStore } from '@/stores/auth'

interface ChatMessage {
  role: 'USER' | 'ASSISTANT'
  content: string
  tools?: string[]
}

const router = useRouter()
const auth = useAuthStore()
const isAdmin = computed(() => auth.isAdmin)

const sessions = ref<SessionItem[]>([])
const currentSessionId = ref('')
const messages = ref<ChatMessage[]>([])
const input = ref('')
const sending = ref(false)
const error = ref('')
const traceId = ref('')
const listRef = ref<HTMLElement | null>(null)
let controller: AbortController | null = null

marked.setOptions({ gfm: true, breaks: true })

function render(text: string): string {
  return marked.parse(text, { async: false }) as string
}

async function scrollToBottom() {
  await nextTick()
  listRef.value?.scrollTo({ top: listRef.value.scrollHeight, behavior: 'smooth' })
}

async function refreshSessions() {
  sessions.value = await listSessions()
}

async function openSession(sessionId: string) {
  currentSessionId.value = sessionId
  error.value = ''
  const history = await loadMessages(sessionId)
  messages.value = history.map((item) => ({ role: item.type, content: item.content }))
  await scrollToBottom()
}

async function newSession() {
  if (sending.value) return
  const session = await createSession()
  await refreshSessions()
  currentSessionId.value = session.sessionId
  messages.value = []
  error.value = ''
}

async function switchSession(sessionId: string) {
  if (sending.value || sessionId === currentSessionId.value) return
  await openSession(sessionId)
}

async function removeSession(sessionId: string) {
  await deleteSession(sessionId)
  await refreshSessions()
  if (sessionId === currentSessionId.value) {
    if (sessions.value.length > 0) {
      await openSession(sessions.value[0].sessionId)
    } else {
      await newSession()
    }
  }
}

async function send() {
  const question = input.value.trim()
  if (!question || sending.value) return

  error.value = ''
  if (!currentSessionId.value) {
    await newSession()
  }

  input.value = ''
  messages.value.push({ role: 'USER', content: question })
  const assistant: ChatMessage = { role: 'ASSISTANT', content: '', tools: [] }
  messages.value.push(assistant)
  sending.value = true
  controller = new AbortController()
  await scrollToBottom()

  try {
    await streamChat(
      { question, sessionId: currentSessionId.value },
      (event) => {
        traceId.value = event.traceId
        if (event.event === 'text') {
          assistant.content += String((event.data as { delta?: string }).delta ?? '')
          void scrollToBottom()
        } else if (event.event === 'tool_result') {
          const name = String((event.data as { name?: string }).name ?? 'tool')
          assistant.tools = [...(assistant.tools ?? []), name]
        } else if (event.event === 'error') {
          error.value = String((event.data as { message?: string }).message ?? '生成失败')
        }
      },
      controller.signal
    )
  } catch (err) {
    if ((err as Error).name !== 'AbortError') {
      error.value = err instanceof Error ? err.message : '生成失败'
    }
  } finally {
    sending.value = false
    controller = null
    await refreshSessions()
  }
}

async function stop() {
  if (!currentSessionId.value) return
  await stopChat(currentSessionId.value).catch(() => undefined)
  controller?.abort()
  sending.value = false
}

function logout() {
  auth.logout()
  void router.push({ name: 'login' })
}

onMounted(async () => {
  try {
    await refreshSessions()
    if (sessions.value.length > 0) {
      await openSession(sessions.value[0].sessionId)
    } else {
      await newSession()
    }
  } catch (err) {
    error.value = err instanceof Error ? err.message : '初始化失败'
  }
})
</script>

<style scoped>
.chat-layout {
  display: grid;
  grid-template-columns: 232px 1fr;
  height: 100vh;
}

.sidebar {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px 12px;
  border-right: 1px solid var(--border);
  background: var(--surface);
}

.brand {
  font-weight: 600;
  font-size: 14px;
  padding: 0 4px;
}

.new-session,
.logout {
  padding: 9px 10px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--bg);
  color: var(--text);
  font-size: 13px;
  cursor: pointer;
}

.nav {
  display: flex;
  gap: 14px;
  padding: 0 4px;
}

.nav a {
  color: var(--text-muted);
  text-decoration: none;
  font-size: 13px;
}

.nav a:hover {
  color: var(--text);
}

.new-session {
  border-style: dashed;
}

.session-list {
  flex: 1;
  overflow-y: auto;
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.session-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 8px;
  font-size: 13px;
  color: var(--text-muted);
  cursor: pointer;
}

.session-item:hover {
  background: var(--bg);
}

.session-item.active {
  background: var(--bg);
  color: var(--text);
  box-shadow: inset 2px 0 0 var(--brand);
}

.title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.remove {
  border: none;
  background: transparent;
  color: var(--text-muted);
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
}

.main {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.topbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 20px;
  border-bottom: 1px solid var(--border);
}

.meta {
  margin-left: 10px;
  color: var(--text-muted);
  font-size: 12px;
}

.stop {
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
}

.messages {
  flex: 1;
  overflow-y: auto;
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.empty {
  color: var(--text-muted);
  font-size: 13px;
}

.bubble {
  max-width: 760px;
  padding: 12px 14px;
  border-radius: 12px;
  font-size: 14px;
  line-height: 1.65;
}

.bubble.user {
  align-self: flex-end;
  background: var(--brand-soft);
  color: #05301a;
  white-space: pre-wrap;
}

.bubble.assistant {
  background: var(--surface);
  border: 1px solid var(--border);
}

.markdown :deep(p) {
  margin: 0 0 8px;
}

.markdown :deep(p:last-child) {
  margin-bottom: 0;
}

.markdown :deep(code) {
  background: var(--bg);
  padding: 1px 4px;
  border-radius: 4px;
  font-size: 12px;
}

.tools {
  margin-top: 8px;
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.tool-tag {
  font-size: 11px;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--border);
  color: var(--text-muted);
}

.error {
  color: #e8463a;
  font-size: 13px;
}

.composer {
  display: flex;
  gap: 10px;
  padding: 14px 20px 20px;
  border-top: 1px solid var(--border);
}

textarea {
  flex: 1;
  resize: none;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 14px;
  font-family: inherit;
  outline: none;
}

textarea:focus {
  border-color: var(--brand);
}

.composer button {
  align-self: flex-end;
  padding: 10px 20px;
  border: none;
  border-radius: 10px;
  background: var(--brand);
  color: #05301a;
  font-weight: 600;
  cursor: pointer;
}

.composer button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}
</style>