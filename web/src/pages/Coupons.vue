<template>
  <div class="page">
    <AppHeader title="我的优惠券" />

    <main>
      <p v-if="error" class="error">{{ error }}</p>
      <p v-if="notice" class="notice">{{ notice }}</p>

      <div class="tabs">
        <button
          v-for="tab in TABS"
          :key="tab.key"
          :class="['tab', { active: active === tab.key }]"
          @click="switchTab(tab.key)"
        >
          {{ tab.label }}
        </button>
      </div>

      <ul v-if="active === 'AVAILABLE'" class="cards">
        <li v-for="item in templates" :key="item.id" class="card">
          <div class="value">
            <span class="big">{{ valueText(item) }}</span>
            <span class="muted">满 ￥{{ item.threshold }} 可用</span>
          </div>
          <div class="meta">
            <p class="title">{{ item.title }}</p>
            <span class="muted">有效期至 {{ item.endTime.slice(0, 10) }} · 剩余 {{ item.remaining }} 张</span>
          </div>
          <button :disabled="item.received || item.remaining === 0 || busy === item.id" @click="receive(item)">
            {{ item.received ? '已领取' : item.remaining === 0 ? '已领完' : busy === item.id ? '领取中…' : '立即领取' }}
          </button>
        </li>
      </ul>

      <ul v-else class="cards">
        <li v-for="item in mine" :key="item.id" class="card">
          <div class="value">
            <span class="big">{{ valueText(item) }}</span>
            <span class="muted">满 ￥{{ item.threshold }} 可用</span>
          </div>
          <div class="meta">
            <p class="title">{{ item.title }}</p>
            <span class="muted">
              领取于 {{ item.receiveTime.slice(0, 10) }} · 有效期至 {{ item.expireTime.slice(0, 10) }}
            </span>
          </div>
          <span :class="['badge', item.status.toLowerCase()]">{{ STATUS[item.status] }}</span>
        </li>
        <li v-if="mine.length === 0" class="empty muted">
          {{ active === 'UNUSED' ? '还没有可用券，去「可领取」领一张。' : '这里暂时没有记录。' }}
        </li>
      </ul>
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppHeader from '@/components/AppHeader.vue'
import {
  availableCoupons,
  myCoupons,
  receiveCoupon,
  type CouponTemplate,
  type UserCoupon
} from '@/api/coupon'

type TabKey = 'AVAILABLE' | 'UNUSED' | 'USED' | 'EXPIRED'

const TABS: { key: TabKey; label: string }[] = [
  { key: 'AVAILABLE', label: '可领取' },
  { key: 'UNUSED', label: '未使用' },
  { key: 'USED', label: '已使用' },
  { key: 'EXPIRED', label: '已过期' }
]

const STATUS: Record<string, string> = { UNUSED: '未使用', USED: '已使用', EXPIRED: '已过期' }

const active = ref<TabKey>('AVAILABLE')
const templates = ref<CouponTemplate[]>([])
const mine = ref<UserCoupon[]>([])
const busy = ref(0)
const error = ref('')
const notice = ref('')

function valueText(item: CouponTemplate | UserCoupon): string {
  return item.type === 'DISCOUNT' ? `${Number(item.discount) * 10} 折` : `减 ￥${item.discount}`
}

async function load(key: TabKey = active.value) {
  error.value = ''
  try {
    if (key === 'AVAILABLE') {
      templates.value = await availableCoupons()
    } else {
      mine.value = await myCoupons(key)
    }
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  }
}

async function switchTab(key: TabKey) {
  active.value = key
  notice.value = ''
  await load(key)
}

async function receive(item: CouponTemplate) {
  busy.value = item.id
  error.value = ''
  notice.value = ''
  try {
    await receiveCoupon(item.id)
    notice.value = `已领取「${item.title}」，下单时会自动抵扣`
    await load('AVAILABLE')
  } catch (err) {
    error.value = err instanceof Error ? err.message : '领取失败'
  } finally {
    busy.value = 0
  }
}

onMounted(() => load())
</script>

<style scoped>
main {
  max-width: 880px;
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

.cards {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.card {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 14px 16px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--surface);
}

.value {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  min-width: 96px;
  padding: 8px 10px;
  border-radius: 10px;
  background: var(--bg);
}

.big {
  font-size: 16px;
  font-weight: 600;
  color: var(--brand);
}

.meta {
  flex: 1;
  min-width: 0;
}

.title {
  margin: 0 0 4px;
  font-size: 13px;
  font-weight: 500;
}

.muted {
  color: var(--text-muted);
  font-size: 12px;
}

.card button {
  padding: 6px 14px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--bg);
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
}

.card button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.badge {
  font-size: 12px;
  padding: 3px 10px;
  border-radius: 999px;
  background: var(--bg);
  color: var(--text-muted);
}

.badge.unused {
  color: #0a7f47;
}

.empty {
  padding: 24px;
  text-align: center;
  list-style: none;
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