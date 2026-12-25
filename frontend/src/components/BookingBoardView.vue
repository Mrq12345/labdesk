<script setup>
import { computed, ref } from 'vue'

const props = defineProps({
  devices: Array,
  bookings: Array,
  tickets: Array,
  agentConfigured: Boolean,
  isAdmin: Boolean,
  busy: Boolean,
})
const emit = defineEmits(['book', 'cancel'])

const form = ref({
  deviceId: null,
  start: '',
  end: '',
})

const selectedDeviceId = computed({
  get: () => form.value.deviceId ?? props.devices.find(d => d.enabled)?.id ?? '',
  set: (v) => { form.value.deviceId = Number(v) },
})

const enabledCount = computed(() => props.devices.filter(d => d.enabled).length)
const confirmedCount = computed(() => props.bookings.filter(b => b.status === 'CONFIRMED').length)
const activeTickets = computed(() => props.tickets.filter(t => t.status !== 'CLOSED').length)

function deviceName(id) {
  return props.devices.find(d => d.id === id)?.name || `设备 #${id}`
}

// Build 08:00 - 22:00 occupancy segments for each device from CONFIRMED bookings
function occupancyFor(deviceId) {
  const active = props.bookings.filter(b => b.device_id === deviceId && b.status === 'CONFIRMED')
  if (!active.length) return []
  return active.map(b => {
    const sh = parseInt((b.start_at.split('T')[1] || '08:00').slice(0, 2), 10)
    const sm = parseInt((b.start_at.split('T')[1] || '08:00').slice(3, 5), 10)
    const eh = parseInt((b.end_at.split('T')[1] || '09:00').slice(0, 2), 10)
    const em = parseInt((b.end_at.split('T')[1] || '09:00').slice(3, 5), 10)
    const startMin = Math.max(8 * 60, sh * 60 + sm)
    const endMin = Math.min(22 * 60, eh * 60 + em)
    const span = 14 * 60
    const left = ((startMin - 8 * 60) / span) * 100
    const width = Math.max(4, ((endMin - startMin) / span) * 100)
    return {
      id: b.id,
      left: left.toFixed(1),
      width: Math.min(100 - left, width).toFixed(1),
      label: `${(b.start_at.split('T')[1] || '').slice(0, 5)}–${(b.end_at.split('T')[1] || '').slice(0, 5)}`,
    }
  })
}

function submitBook() {
  const norm = (v) => (v.length === 16 ? v + ':00' : v)
  emit('book', {
    deviceId: Number(selectedDeviceId.value),
    start: norm(form.value.start),
    end: norm(form.value.end),
  })
}
</script>

<template>
  <div class="bb-wrap">
    <!-- Top 4 KPI Cards -->
    <section class="kpi-grid">
      <div class="kpi-card">
        <span class="kpi-top">可用设备 <i class="dot green"></i></span>
        <strong>{{ enabledCount }} / {{ devices.length }}</strong>
        <span>Redis Lua 代际缓存保护</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-top">有效预约 <i class="dot blue"></i></span>
        <strong>{{ confirmedCount }}</strong>
        <span>总预约记录 {{ bookings.length }} 条</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-top">活跃工单 <i class="dot amber"></i></span>
        <strong>{{ activeTickets }}</strong>
        <span>累计报修工单 {{ tickets.length }} 件</span>
      </div>
      <div class="kpi-card">
        <span class="kpi-top">AI 预约助手 <i class="dot" :class="agentConfigured ? 'green' : 'slate'"></i></span>
        <strong class="kpi-sm">{{ agentConfigured ? '已就绪 · 只读' : '未配置' }}</strong>
        <span>上限 4 轮模型 / 8 次工具</span>
      </div>
    </section>

    <!-- Visual Equipment Occupancy Timeline Cards (08:00 - 22:00) -->
    <section class="occ-grid">
      <article
        v-for="d in devices"
        :key="d.id"
        class="card occ-card"
        :class="{ selected: Number(selectedDeviceId) === d.id, disabled: !d.enabled }"
        @click="d.enabled && (selectedDeviceId = d.id)"
      >
        <div class="occ-head">
          <div>
            <strong>{{ d.name }}</strong>
            <span class="mono">#{{ d.id }}</span>
          </div>
          <span class="pill" :class="d.enabled ? 'pill-enabled' : 'pill-disabled'">{{ d.enabled ? '运行中' : '已停用' }}</span>
        </div>
        <div class="occ-bar-wrap">
          <div class="occ-bar">
            <div
              v-for="seg in occupancyFor(d.id)"
              :key="seg.id"
              class="occ-seg"
              :style="{ left: seg.left + '%', width: seg.width + '%' }"
              :title="seg.label"
            >
              <span>{{ seg.label }}</span>
            </div>
          </div>
          <div class="occ-ticks mono">
            <span>08:00</span><span>12:00</span><span>16:00</span><span>20:00</span><span>22:00</span>
          </div>
        </div>
      </article>
    </section>

    <!-- Split Booking Desk & Live Reservation Table -->
    <div class="bb-split">
      <section class="card card-pad">
        <div class="sec-title">
          <h3>发起时段预约</h3>
          <span class="pill pill-nodot pill-enabled">Idempotency-Key 幂等</span>
        </div>
        <form class="bk-form" @submit.prevent="submitBook">
          <label class="field">
            目标设备
            <select v-model="selectedDeviceId" required>
              <option v-for="d in devices" :key="d.id" :value="d.id" :disabled="!d.enabled">
                {{ d.name }}{{ d.enabled ? '' : '（停用）' }}
              </option>
            </select>
          </label>
          <label class="field">开始时间（北京时间）<input v-model="form.start" type="datetime-local" step="1" required /></label>
          <label class="field">结束时间（北京时间）<input v-model="form.end" type="datetime-local" step="1" required /></label>
          <button class="btn btn-primary" style="width:100%" :disabled="busy">提交防重叠预约</button>
        </form>
        <p class="bk-hint">事务内对设备主键加 <code>FOR UPDATE</code> 行锁，按半开区间 <code>[start, end)</code> 校验重叠，相邻时段可无缝衔接。</p>
      </section>

      <section class="card card-pad">
        <div class="sec-title">
          <h3>{{ isAdmin ? '全部预约记录' : '我的预约记录' }}</h3>
          <span class="count-tag">{{ bookings.length }} 条</span>
        </div>
        <div class="tbl-wrap">
          <table>
            <thead><tr><th>设备</th><th>开始时间</th><th>结束时间</th><th>状态</th><th>操作</th></tr></thead>
            <tbody>
              <tr v-for="b in bookings" :key="b.id">
                <td><strong>{{ deviceName(b.device_id) }}</strong></td>
                <td class="mono">{{ b.start_at.replace('T', ' ') }}</td>
                <td class="mono">{{ b.end_at.replace('T', ' ') }}</td>
                <td><span class="pill" :class="'pill-' + b.status.toLowerCase()">{{ b.status === 'CONFIRMED' ? '已预约' : '已取消' }}</span></td>
                <td>
                  <button v-if="b.status === 'CONFIRMED'" class="btn btn-sm" :disabled="busy" @click="emit('cancel', b)">取消</button>
                  <span v-else class="muted-xs">—</span>
                </td>
              </tr>
              <tr v-if="!bookings.length"><td colspan="5" style="text-align:center;color:#64748b;padding:24px">暂无预约记录</td></tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.bb-wrap { display: grid; gap: 16px; }
.kpi-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.kpi-card { background: #fff; border: 1px solid var(--line); border-radius: 13px; padding: 15px 17px; box-shadow: var(--shadow-md); display: grid; gap: 4px; }
.kpi-top { display: flex; justify-content: space-between; align-items: center; font-size: 12px; font-weight: 600; color: var(--muted); }
.kpi-card strong { font-size: 26px; font-weight: 800; letter-spacing: -0.02em; font-variant-numeric: tabular-nums; line-height: 1.2; }
.kpi-card strong.kpi-sm { font-size: 19px; padding-top: 4px; }
.kpi-card > span:last-child { font-size: 11.5px; color: var(--muted); }
.dot { width: 8px; height: 8px; border-radius: 999px; }
.dot.green { background: #10b981; }
.dot.blue { background: #3b82f6; }
.dot.amber { background: #f59e0b; }
.dot.slate { background: #94a3b8; }

.occ-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; }
.occ-card { padding: 15px 17px; cursor: pointer; display: grid; gap: 12px; transition: all 0.15s ease; }
.occ-card:hover:not(.disabled) { border-color: var(--brand-border); }
.occ-card.selected { border-color: var(--brand); box-shadow: 0 0 0 2px rgba(15, 118, 110, 0.18), var(--shadow-md); }
.occ-card.disabled { opacity: 0.7; cursor: default; background: #fafcfb; }
.occ-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.occ-head div { display: flex; align-items: baseline; gap: 7px; }
.occ-head strong { font-size: 14.5px; }
.occ-head span.mono { font-size: 11px; color: var(--muted); }
.occ-bar-wrap { display: grid; gap: 5px; }
.occ-bar { position: relative; height: 26px; border-radius: 8px; background: #e8f3ef; border: 1px solid #d1e6df; overflow: hidden; }
.occ-seg {
  position: absolute; top: 2px; bottom: 2px; border-radius: 6px;
  background: linear-gradient(90deg, #0f766e 0%, #0d9488 100%);
  color: #fff; font-family: var(--font-mono); font-size: 8.5px; font-weight: 600; letter-spacing: -0.02em; padding: 0 3px;
  display: flex; align-items: center; justify-content: center; overflow: hidden; white-space: nowrap;
}
.occ-ticks { display: flex; justify-content: space-between; font-size: 10px; color: var(--muted); }

.bb-split { display: grid; grid-template-columns: 0.42fr 0.58fr; gap: 16px; align-items: start; }
.sec-title { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 14px; padding-bottom: 10px; border-bottom: 1px solid var(--line); }
.sec-title h3 { font-size: 14.5px; font-weight: 700; }
.count-tag { font-size: 11.5px; color: var(--muted); background: var(--surface-2); border: 1px solid var(--line); border-radius: 999px; padding: 2px 9px; }

.bk-form { display: grid; gap: 12px; }
.bk-hint { margin-top: 12px; font-size: 11.5px; color: var(--muted); background: var(--surface-2); border: 1px solid var(--line); border-radius: 9px; padding: 9px 11px; line-height: 1.5; }
.bk-hint code { font-family: var(--font-mono); color: var(--brand); background: #e6f4f0; padding: 1px 4px; border-radius: 4px; }

.tbl-wrap { overflow-x: auto; border: 1px solid var(--line); border-radius: 10px; }
table { width: 100%; border-collapse: collapse; font-size: 12.5px; }
th, td { text-align: left; padding: 10px 12px; border-bottom: 1px solid var(--line); white-space: nowrap; }
tbody tr:last-child td { border-bottom: 0; }
tbody tr:hover { background: #f8fbfa; }
th { background: #f2f7f5; color: var(--ink-2); font-size: 12px; font-weight: 700; }
.muted-xs { color: #94a3b8; }
</style>
