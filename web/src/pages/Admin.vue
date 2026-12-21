<template>
  <div class="page">
    <AppHeader title="运营管理" />

    <main>
      <p v-if="error" class="error">{{ error }}</p>
      <p v-if="notice" class="notice">{{ notice }}</p>

      <div class="tabs">
        <button v-for="item in TABS" :key="item.key" :class="['tab', { active: tab === item.key }]"
                @click="switchTab(item.key)">
          {{ item.label }}
        </button>
      </div>

      <template v-if="tab === 'OVERVIEW'">
        <section v-if="stats" class="stats">
          <div v-for="card in statCards" :key="card.label" class="card">
            <span class="big">{{ card.value }}</span>
            <span class="muted">{{ card.label }}</span>
          </div>
        </section>
      </template>

      <template v-else-if="tab === 'COURSES'">
        <section class="panel">
          <h3>上架课程</h3>
          <form class="form" @submit.prevent="submitCourse">
            <input v-model="courseForm.name" placeholder="课程名称" required />
            <input v-model.number="courseForm.price" type="number" min="0" step="0.01" placeholder="价格" required />
            <input v-model.number="courseForm.lessonCount" type="number" min="0" placeholder="课时数" />
            <select v-model="courseForm.level">
              <option value="BEGINNER">入门</option>
              <option value="INTERMEDIATE">进阶</option>
              <option value="ADVANCED">高级</option>
            </select>
            <input v-model="courseForm.summary" placeholder="简介" />
            <button type="submit">新增课程</button>
          </form>
          <table>
            <thead>
              <tr><th>ID</th><th>名称</th><th>价格</th><th>课时</th><th>难度</th><th>状态</th><th></th></tr>
            </thead>
            <tbody>
              <tr v-for="course in courses" :key="course.id">
                <td>{{ course.id }}</td>
                <td>{{ course.name }}</td>
                <td>￥{{ course.price }}</td>
                <td>{{ course.lessonCount }}</td>
                <td>{{ course.level }}</td>
                <td><span :class="['badge', course.status === 'ON' ? 'on' : 'off']">{{ course.status === 'ON' ? '已上架' : '已下架' }}</span></td>
                <td>
                  <button @click="toggleCourse(course)">
                    {{ course.status === 'ON' ? '下架' : '上架' }}
                  </button>
                </td>
              </tr>
            </tbody>
          </table>
        </section>
      </template>

      <template v-else-if="tab === 'COUPONS'">
        <section class="panel">
          <h3>优惠券模板</h3>
          <form class="form" @submit.prevent="submitTemplate">
            <input v-model="templateForm.title" placeholder="券标题" required />
            <select v-model="templateForm.type">
              <option value="CASH">满减券</option>
              <option value="DISCOUNT">折扣券</option>
            </select>
            <input v-model.number="templateForm.threshold" type="number" min="0" step="0.01" placeholder="门槛金额" />
            <input v-model.number="templateForm.discount" type="number" min="0" step="0.01" placeholder="减免额/折扣率" required />
            <input v-model.number="templateForm.total" type="number" min="1" placeholder="发行量" required />
            <button type="submit">新增模板</button>
          </form>
          <table>
            <thead>
              <tr><th>ID</th><th>标题</th><th>类型</th><th>门槛</th><th>优惠</th><th>库存/总量</th><th>状态</th><th>发券</th></tr>
            </thead>
            <tbody>
              <tr v-for="item in templates" :key="item.id">
                <td>{{ item.id }}</td>
                <td>{{ item.title }}</td>
                <td>{{ item.type === 'CASH' ? '满减' : '折扣' }}</td>
                <td>￥{{ item.threshold }}</td>
                <td>{{ item.type === 'CASH' ? `减￥${item.discount}` : `${item.discount * 10}折` }}</td>
                <td>{{ item.stock }} / {{ item.total }}</td>
                <td><span :class="['badge', item.status === 'ON' ? 'on' : 'off']">{{ item.status === 'ON' ? '启用' : '停用' }}</span></td>
                <td>
                  <button @click="grant(item)">发给用户 {{ grantUserId || '?' }}</button>
                </td>
              </tr>
            </tbody>
          </table>
          <label class="inline">
            发券用户 ID：
            <input v-model.number="grantUserId" type="number" min="1" placeholder="如 2" />
          </label>
        </section>
      </template>

      <template v-else-if="tab === 'USERS'">
        <section class="panel">
          <h3>用户列表</h3>
          <table>
            <thead><tr><th>ID</th><th>手机号</th><th>昵称</th><th>角色</th><th>注册时间</th></tr></thead>
            <tbody>
              <tr v-for="user in users" :key="user.id">
                <td>{{ user.id }}</td>
                <td>{{ user.phone }}</td>
                <td>{{ user.name }}</td>
                <td>{{ user.role }}</td>
                <td>{{ user.createTime.slice(0, 10) }}</td>
              </tr>
            </tbody>
          </table>
        </section>
      </template>

      <template v-else>
        <section class="panel">
          <h3>最近订单</h3>
          <table>
            <thead><tr><th>订单号</th><th>课程</th><th>金额</th><th>优惠</th><th>状态</th><th>下单时间</th></tr></thead>
            <tbody>
              <tr v-for="order in orders" :key="order.orderNo">
                <td class="mono">{{ order.orderNo }}</td>
                <td>{{ order.courseName }}</td>
                <td>￥{{ order.amount }}</td>
                <td>{{ order.discount > 0 ? `￥${order.discount}` : '-' }}</td>
                <td>{{ order.status }}</td>
                <td>{{ order.createTime.slice(0, 16).replace('T', ' ') }}</td>
              </tr>
              <tr v-if="orders.length === 0"><td colspan="6" class="muted">暂无订单</td></tr>
            </tbody>
          </table>
        </section>
      </template>
    </main>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import AppHeader from '@/components/AppHeader.vue'
import {
  changeCourseStatus,
  createCourse,
  createTemplate,
  grantCoupon,
  listCourses,
  listOrders,
  listTemplates,
  listUsers,
  overview,
  type AdminCourse,
  type AdminOrder,
  type AdminOverview,
  type AdminTemplate,
  type AdminUser
} from '@/api/admin'

type TabKey = 'OVERVIEW' | 'COURSES' | 'COUPONS' | 'USERS' | 'ORDERS'

const TABS: { key: TabKey; label: string }[] = [
  { key: 'OVERVIEW', label: '概览' },
  { key: 'COURSES', label: '课程管理' },
  { key: 'COUPONS', label: '优惠券' },
  { key: 'USERS', label: '用户' },
  { key: 'ORDERS', label: '订单' }
]

const tab = ref<TabKey>('OVERVIEW')
const stats = ref<AdminOverview | null>(null)
const courses = ref<AdminCourse[]>([])
const templates = ref<AdminTemplate[]>([])
const users = ref<AdminUser[]>([])
const orders = ref<AdminOrder[]>([])
const grantUserId = ref(2)
const error = ref('')
const notice = ref('')

const courseForm = reactive({ name: '', price: 999, lessonCount: 10, level: 'BEGINNER', summary: '' })
const templateForm = reactive({ title: '', type: 'CASH', threshold: 0, discount: 20, total: 100 })

const statCards = computed(() => {
  const data = stats.value
  if (!data) {
    return []
  }
  return [
    { label: '课程数', value: data.courses },
    { label: '券模板', value: data.coupons },
    { label: '用户数', value: data.users },
    { label: '订单数', value: data.totalOrders },
    { label: '已支付', value: data.paidOrders },
    { label: '成交金额', value: `￥${data.revenue}` },
    { label: '报名课程', value: data.enrolledCourses },
    { label: '学完课时', value: data.finishedLessons }
  ]
})

function reset() {
  error.value = ''
  notice.value = ''
}

async function switchTab(next: TabKey) {
  tab.value = next
  reset()
  try {
    if (next === 'OVERVIEW') await loadOverview()
    if (next === 'COURSES') courses.value = await listCourses()
    if (next === 'COUPONS') templates.value = await listTemplates()
    if (next === 'USERS') users.value = await listUsers()
    if (next === 'ORDERS') orders.value = await listOrders()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  }
}

async function loadOverview() {
  stats.value = await overview()
}

async function submitCourse() {
  reset()
  try {
    await createCourse({ ...courseForm })
    courseForm.name = ''
    courseForm.summary = ''
    courses.value = await listCourses()
    notice.value = '课程已创建'
  } catch (err) {
    error.value = err instanceof Error ? err.message : '创建失败'
  }
}

async function toggleCourse(course: AdminCourse) {
  reset()
  try {
    await changeCourseStatus(course.id, course.status === 'ON' ? 'OFF' : 'ON')
    courses.value = await listCourses()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '操作失败'
  }
}

async function submitTemplate() {
  reset()
  try {
    await createTemplate({ ...templateForm })
    templateForm.title = ''
    templates.value = await listTemplates()
    notice.value = '券模板已创建'
  } catch (err) {
    error.value = err instanceof Error ? err.message : '创建失败'
  }
}

async function grant(template: AdminTemplate) {
  reset()
  if (!grantUserId.value) {
    error.value = '请先填写发券用户 ID'
    return
  }
  try {
    await grantCoupon(template.id, grantUserId.value)
    templates.value = await listTemplates()
    notice.value = `已把「${template.title}」发给用户 ${grantUserId.value}`
  } catch (err) {
    error.value = err instanceof Error ? err.message : '发券失败'
  }
}

onMounted(async () => {
  try {
    await loadOverview()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  }
})
</script>

<style scoped>
main {
  max-width: 1080px;
  margin: 0 auto;
  padding: 24px;
}

.tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
}

.tab {
  padding: 6px 14px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text-muted);
  font-size: 12px;
  cursor: pointer;
}

.tab.active {
  color: var(--text);
  border-color: var(--brand);
}

.stats {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 12px;
}

.card {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--surface);
}

.big {
  font-size: 22px;
  font-weight: 600;
  color: var(--brand);
}

.muted {
  color: var(--text-muted);
  font-size: 12px;
}

.panel {
  padding: 16px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--surface);
}

h3 {
  margin: 0 0 12px;
  font-size: 14px;
}

.form {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

input,
select {
  padding: 6px 10px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--bg);
  color: var(--text);
  font-size: 12px;
}

.form button,
table button {
  padding: 6px 12px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
}

table {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

th,
td {
  text-align: left;
  padding: 8px 10px;
  border-bottom: 1px solid var(--border);
}

th {
  color: var(--text-muted);
  font-weight: 500;
}

.mono {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
}

.badge {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  background: var(--bg);
}

.badge.on {
  color: #0a7f47;
}

.badge.off {
  color: #e8463a;
}

.inline {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 12px;
  font-size: 12px;
  color: var(--text-muted);
}

.notice {
  color: #0a7f47;
  font-size: 13px;
}

.error {
  color: #e8463a;
  font-size: 13px;
}
</style>