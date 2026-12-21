<template>
  <div class="page">
    <AppHeader title="积分与榜单" />

    <main>
      <p v-if="error" class="error">{{ error }}</p>

      <section class="summary">
        <div class="stat">
          <span class="big">{{ account.balance }}</span>
          <span class="muted">当前积分</span>
        </div>
        <div class="stat">
          <span class="big">{{ account.total }}</span>
          <span class="muted">累计获得</span>
        </div>
        <span class="hint muted">学完一节 +5 分，下单成功 +100 分</span>
      </section>

      <div class="tabs">
        <button :class="['tab', { active: tab === 'RECORDS' }]" @click="switchTab('RECORDS')">积分明细</button>
        <button :class="['tab', { active: tab === 'RANKING' }]" @click="switchTab('RANKING')">排行榜</button>
      </div>

      <ul v-if="tab === 'RECORDS'" class="rows">
        <li v-for="record in records" :key="record.id">
          <div>
            <p class="name">{{ record.reason }}</p>
            <span class="muted">{{ record.createTime.slice(0, 16) }} · 单号 {{ record.bizNo }}</span>
          </div>
          <span :class="['change', record.change >= 0 ? 'plus' : 'minus']">
            {{ record.change >= 0 ? '+' : '' }}{{ record.change }}
          </span>
        </li>
        <li v-if="records.length === 0" class="muted empty">还没有积分记录，学完一节课就会出现。</li>
      </ul>

      <template v-else>
        <div class="periods">
          <button v-for="item in PERIODS" :key="item.key"
                  :class="['tab', { active: period === item.key }]"
                  @click="loadRanking(item.key)">
            {{ item.label }}
          </button>
        </div>
        <ul class="rows">
          <li v-for="item in rankingData.items" :key="item.userId">
            <div class="rank-row">
              <span :class="['rank', item.rank <= 3 ? 'top' : '']">{{ item.rank }}</span>
              <span class="name">{{ item.nickname }}</span>
            </div>
            <span class="points">{{ item.points }} 分</span>
          </li>
          <li v-if="rankingData.items.length === 0" class="muted empty">榜单还没有数据。</li>
        </ul>
      </template>
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppHeader from '@/components/AppHeader.vue'
import {
  myPoints,
  pointsRecords,
  ranking,
  type PointAccount,
  type PointsRecord,
  type Ranking,
  type RankingPeriod
} from '@/api/interaction'

const PERIODS: { key: RankingPeriod; label: string }[] = [
  { key: 'WEEK', label: '本周' },
  { key: 'MONTH', label: '本月' },
  { key: 'ALL', label: '总榜' }
]

const account = ref<PointAccount>({ userId: 0, balance: 0, total: 0 })
const records = ref<PointsRecord[]>([])
const rankingData = ref<Ranking>({ period: 'WEEK', updatedAt: '', items: [] })
const tab = ref<'RECORDS' | 'RANKING'>('RECORDS')
const period = ref<RankingPeriod>('WEEK')
const error = ref('')

async function loadRanking(next: RankingPeriod = period.value) {
  period.value = next
  error.value = ''
  try {
    rankingData.value = await ranking(next)
  } catch (err) {
    error.value = err instanceof Error ? err.message : '榜单加载失败'
  }
}

async function switchTab(next: 'RECORDS' | 'RANKING') {
  tab.value = next
  if (next === 'RANKING') {
    await loadRanking()
  }
}

onMounted(async () => {
  try {
    const [accountData, recordList] = await Promise.all([myPoints(), pointsRecords()])
    account.value = accountData
    records.value = recordList
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  }
})
</script>

<style scoped>
main {
  max-width: 880px;
  margin: 0 auto;
  padding: 24px;
}

.summary {
  display: flex;
  align-items: baseline;
  gap: 28px;
  padding: 18px 20px;
  margin-bottom: 16px;
  border-radius: 12px;
  border: 1px solid var(--border);
  background: var(--surface);
}

.stat {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.big {
  font-size: 24px;
  font-weight: 600;
  color: var(--brand);
}

.hint {
  margin-left: auto;
}

.tabs,
.periods {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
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

.rows {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.rows li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 14px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface);
}

.name {
  margin: 0;
  font-size: 13px;
  font-weight: 500;
}

.muted {
  color: var(--text-muted);
  font-size: 12px;
}

.change {
  font-size: 14px;
  font-weight: 600;
}

.change.plus {
  color: #0a7f47;
}

.change.minus {
  color: #e8463a;
}

.rank-row {
  display: flex;
  align-items: center;
  gap: 12px;
}

.rank {
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--bg);
  border: 1px solid var(--border);
  font-size: 12px;
  color: var(--text-muted);
}

.rank.top {
  color: #b26a00;
  border-color: #f0c36d;
}

.points {
  font-size: 13px;
  color: var(--text-muted);
}

.empty {
  justify-content: center;
  border-style: dashed;
}

.error {
  color: #e8463a;
  font-size: 13px;
}
</style>