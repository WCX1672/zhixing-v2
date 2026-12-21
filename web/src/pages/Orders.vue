<template>
  <div class="page">
    <AppHeader title="我的订单" />

    <main>
      <p v-if="error" class="error">{{ error }}</p>

      <p v-if="!loading && orders.length === 0" class="muted">
        还没有订单。去对话页说「我想购买某门课程」，AI 会先帮你预下单。
      </p>

      <ul v-else>
        <li v-for="order in orders" :key="order.orderNo">
          <div class="info">
            <p class="name">{{ order.courseName }}</p>
            <span class="muted">
              订单号 {{ order.orderNo }} · ￥{{ order.amount }}
              <template v-if="order.discount > 0">（已优惠 ￥{{ order.discount }}）</template>
            </span>
          </div>
          <div class="actions">
            <span :class="['badge', order.status.toLowerCase()]">{{ label(order.status) }}</span>
            <button v-if="order.status === 'PRE_PLACED'" :disabled="paying === order.orderNo"
                    @click="pay(order.orderNo)">
              {{ paying === order.orderNo ? '支付中…' : '确认支付' }}
            </button>
          </div>
        </li>
      </ul>
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppHeader from '@/components/AppHeader.vue'
import { myOrders, placeOrder, type OrderItem } from '@/api/trade'

const orders = ref<OrderItem[]>([])
const loading = ref(false)
const paying = ref('')
const error = ref('')

const LABELS: Record<string, string> = {
  PRE_PLACED: '待支付',
  PAID: '已支付',
  CANCELLED: '已取消'
}

function label(status: string): string {
  return LABELS[status] ?? status
}

async function load() {
  orders.value = await myOrders()
}

async function pay(orderNo: string) {
  paying.value = orderNo
  error.value = ''
  try {
    await placeOrder(orderNo)
    await load()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '支付失败'
  } finally {
    paying.value = ''
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await load()
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
main {
  max-width: 880px;
  margin: 0 auto;
  padding: 24px;
}

ul {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 14px 16px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
}

.name {
  margin: 0 0 4px;
  font-size: 14px;
  font-weight: 500;
}

.muted {
  color: var(--text-muted);
  font-size: 12px;
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.badge {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 999px;
  border: 1px solid var(--border);
  color: var(--text-muted);
}

.badge.paid {
  color: #0a7f47;
  border-color: rgba(10, 127, 71, 0.3);
  background: var(--brand-soft);
}

button {
  padding: 6px 14px;
  border-radius: 8px;
  border: none;
  background: var(--brand);
  color: #05301a;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
}

button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.error {
  color: #e8463a;
  font-size: 13px;
}
</style>