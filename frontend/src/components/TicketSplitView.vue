<script setup>
import { computed, ref, watch } from 'vue'
import { labRequest } from '../api'

const props = defineProps({
  devices: Array,
  tickets: Array,
  token: String,
  isAdmin: Boolean,
  busy: Boolean,
})
const emit = defineEmits(['create-ticket', 'transition-ticket'])

const filter = ref('ALL')
const selectedId = ref(null)
const events = ref([])
const noteText = ref('')
const showNew = ref(false)
const newTicket = ref({ deviceId: null, title: '', description: '' })

const stages = [
  { key: 'OPEN', label: '待受理' },
  { key: 'ACCEPTED', label: '已受理' },
  { key: 'PROCESSING', label: '处理中' },
  { key: 'RESOLVED', label: '已解决' },
  { key: 'CLOSED', label: '已关闭' },
]
const labels = Object.fromEntries(stages.map(s => [s.key, s.label]))
const nextMap = {
  OPEN: ['ACCEPTED', '受理报修'],
  ACCEPTED: ['PROCESSING', '开始处理'],
  PROCESSING: ['RESOLVED', '标记解决'],
  RESOLVED: ['CLOSED', '确认关闭'],
}

const filtered = computed(() => {
  if (filter.value === 'ACTIVE') return props.tickets.filter(t => t.status !== 'CLOSED')
  if (filter.value === 'CLOSED') return props.tickets.filter(t => t.status === 'CLOSED')
  return props.tickets
})

const selected = computed(() => filtered.value.find(t => t.id === selectedId.value) || filtered.value[0] || null)
const stageIndex = computed(() => selected.value ? stages.findIndex(s => s.key === selected.value.status) : -1)

function deviceName(id) {
  return props.devices.find(d => d.id === id)?.name || `设备 #${id}`
}

async function loadEvents(ticketId) {
  if (!ticketId) { events.value = []; return }
  events.value = await labRequest(`/tickets/${ticketId}/events`, undefined, {}, props.token).catch(() => [])
}

watch(() => selected.value?.id, (id) => loadEvents(id), { immediate: true })
watch(() => selected.value?.version, () => { if (selected.value?.id) loadEvents(selected.value.id) })

function canAdvance(t) {
  const step = nextMap[t?.status]
  return step && (props.isAdmin || step[0] === 'CLOSED')
}
function doTransition() {
  if (!selected.value) return
  const [target] = nextMap[selected.value.status]
  emit('transition-ticket', { id: selected.value.id, status: target, version: selected.value.version, note: noteText.value.trim() })
  noteText.value = ''
}
function submitNew() {
  emit('create-ticket', {
    deviceId: Number(newTicket.value.deviceId ?? props.devices[0]?.id),
    title: newTicket.value.title.trim(),
    description: newTicket.value.description.trim(),
  })
  newTicket.value = { deviceId: null, title: '', description: '' }
  showNew.value = false
}
</script>

<template>
  <div class="tk-wrap">
    <div class="tk-bar">
      <div class="filter-pills">
        <button class="fp" :class="{ active: filter === 'ALL' }" @click="filter = 'ALL'">全部 ({{ tickets.length }})</button>
        <button class="fp" :class="{ active: filter === 'ACTIVE' }" @click="filter = 'ACTIVE'">处理中 ({{ tickets.filter(t => t.status !== 'CLOSED').length }})</button>
        <button class="fp" :class="{ active: filter === 'CLOSED' }" @click="filter = 'CLOSED'">已关闭 ({{ tickets.filter(t => t.status === 'CLOSED').length }})</button>
      </div>
      <button class="btn btn-primary" @click="showNew = true">+ 创建故障工单</button>
    </div>

    <!-- True Master-Detail Split -->
    <div class="tk-split">
      <!-- Left Queue -->
      <aside class="card tk-queue">
        <button
          v-for="t in filtered"
          :key="t.id"
          class="q-item"
          :class="{ active: selected?.id === t.id }"
          @click="selectedId = t.id"
        >
          <div class="q-top">
            <span class="q-dev">{{ deviceName(t.device_id) }}</span>
            <span class="pill" :class="'pill-' + t.status.toLowerCase()">{{ labels[t.status] }}</span>
          </div>
          <strong class="q-title">{{ t.title }}</strong>
          <span class="q-meta mono">#{{ t.id }} · v{{ t.version }}</span>
        </button>
        <p v-if="!filtered.length" class="empty-txt">当前筛选下暂无工单。</p>
      </aside>

      <!-- Right Detail Panel -->
      <section v-if="selected" class="card card-pad tk-detail">
        <div class="td-head">
          <div>
            <div class="td-tags">
              <span class="pill pill-nodot pill-enabled">{{ deviceName(selected.device_id) }}</span>
              <span class="mono td-ver">工单 #{{ selected.id }} · 乐观锁版本 v{{ selected.version }}</span>
            </div>
            <h2>{{ selected.title }}</h2>
          </div>
          <span class="pill" :class="'pill-' + selected.status.toLowerCase()">{{ labels[selected.status] }}</span>
        </div>

        <!-- 5-Stage Horizontal Lifecycle Stepper -->
        <div class="lifecycle">
          <template v-for="(st, idx) in stages" :key="st.key">
            <div class="lc-node" :class="{ done: idx < stageIndex || (idx === 4 && stageIndex === 4), current: idx === stageIndex && stageIndex < 4 }">
              <div class="lc-dot">
                <svg v-if="idx < stageIndex || (idx === 4 && stageIndex === 4)" width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3"><polyline points="20 6 9 17 4 12"/></svg>
                <span v-else>{{ idx + 1 }}</span>
              </div>
              <span>{{ st.label }}</span>
            </div>
            <div v-if="idx < stages.length - 1" class="lc-line" :class="{ filled: idx < stageIndex }"></div>
          </template>
        </div>

        <div class="td-desc">
          <span class="desc-lbl">故障描述</span>
          <p>{{ selected.description }}</p>
        </div>

        <!-- Inline State Transition Control -->
        <div v-if="canAdvance(selected)" class="td-action">
          <input v-model="noteText" placeholder="填写本次流转说明（与状态变更同事务写入审计表）" />
          <button class="btn btn-primary" :disabled="busy" @click="doTransition">{{ nextMap[selected.status][1] }}</button>
        </div>

        <!-- Vertical Audit Event Timeline -->
        <div class="tl-box">
          <h3>同事务审计事件流水（共 {{ events.length }} 条）</h3>
          <div class="tl-list">
            <div v-for="e in events" :key="e.id" class="tl-row">
              <div class="tl-pin"></div>
              <span class="tl-time mono">{{ (e.createdAt || '').replace('T', ' ') }}</span>
              <span class="pill" :class="'pill-' + e.toStatus.toLowerCase()">
                {{ labels[e.fromStatus] || '新建' }} → {{ labels[e.toStatus] || e.toStatus }}
              </span>
              <span class="tl-note">{{ e.note || '—' }}</span>
            </div>
          </div>
        </div>
      </section>
    </div>

    <!-- New Ticket Modal -->
    <div v-if="showNew" class="modal-backdrop" @click.self="showNew = false">
      <div class="modal-box">
        <h3>创建故障报修工单</h3>
        <label class="field">设备<select v-model="newTicket.deviceId"><option v-for="d in devices" :key="d.id" :value="d.id">{{ d.name }}</option></select></label>
        <label class="field">工单标题<input v-model="newTicket.title" maxlength="100" required placeholder="简述故障主题" /></label>
        <label class="field">故障现象<textarea v-model="newTicket.description" rows="4" maxlength="4000" required placeholder="描述异常现象、时间与影响范围"></textarea></label>
        <div style="display:flex;justify-content:flex-end;gap:9px">
          <button class="btn" @click="showNew = false">取消</button>
          <button class="btn btn-primary" @click="submitNew">提交工单</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.tk-wrap { display: grid; gap: 16px; }
.tk-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.filter-pills { display: inline-flex; gap: 6px; background: #e3ece8; padding: 4px; border-radius: 10px; border: 1px solid var(--line); }
.fp { border: 0; background: transparent; padding: 6px 12px; border-radius: 7px; font-size: 12.5px; font-weight: 600; color: var(--muted); cursor: pointer; }
.fp.active { background: #fff; color: var(--brand); box-shadow: var(--shadow-sm); }

.tk-split { display: grid; grid-template-columns: 330px minmax(0, 1fr); gap: 16px; align-items: start; }
.tk-queue { padding: 12px; display: grid; gap: 8px; }
.q-item {
  width: 100%; text-align: left; border: 1px solid var(--line); border-radius: 11px;
  padding: 12px 13px; background: var(--surface-2); cursor: pointer; display: grid; gap: 6px; transition: all 0.14s ease;
}
.q-item:hover { background: #fff; border-color: var(--brand-border); }
.q-item.active { background: var(--brand-soft); border-color: var(--brand); box-shadow: inset 3px 0 0 var(--brand); }
.q-top { display: flex; align-items: center; justify-content: space-between; gap: 6px; }
.q-dev { font-size: 11.5px; font-weight: 600; color: var(--muted); }
.q-title { font-size: 13.5px; color: var(--ink); line-height: 1.35; }
.q-meta { font-size: 11px; color: var(--muted); }

.tk-detail { display: grid; gap: 18px; }
.td-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
.td-tags { display: flex; align-items: center; gap: 10px; margin-bottom: 6px; }
.td-ver { font-size: 11.5px; color: var(--muted); }
.td-head h2 { font-size: 20px; }

.lifecycle { display: flex; align-items: center; padding: 16px 18px; border-radius: 12px; background: var(--surface-2); border: 1px solid var(--line); overflow-x: auto; }
.lc-node { display: flex; flex-direction: column; align-items: center; gap: 6px; flex-shrink: 0; font-size: 11.5px; font-weight: 600; color: var(--muted); min-width: 58px; }
.lc-dot { width: 26px; height: 26px; border-radius: 999px; display: grid; place-items: center; font-size: 11.5px; background: #fff; border: 2px solid #cbd5e1; color: #64748b; }
.lc-node.done .lc-dot { background: var(--brand); border-color: var(--brand); color: #fff; }
.lc-node.done { color: var(--brand-ink); }
.lc-node.current .lc-dot { background: #1d4ed8; border-color: #1d4ed8; color: #fff; box-shadow: 0 0 0 4px rgba(29,78,216,0.18); }
.lc-node.current { color: #1d4ed8; }
.lc-line { flex: 1; min-width: 24px; height: 2.5px; background: #dce6e2; margin: 0 6px 18px; border-radius: 99px; }
.lc-line.filled { background: var(--brand); }

.td-desc { background: #fbfdfc; border: 1px solid var(--line); border-radius: 10px; padding: 12px 14px; display: grid; gap: 4px; }
.desc-lbl { font-size: 11px; font-weight: 700; color: var(--muted); letter-spacing: 0.05em; }
.td-desc p { font-size: 13.5px; color: var(--ink-2); }

.td-action { display: flex; gap: 10px; align-items: center; }
.td-action input { flex: 1; border: 1px solid var(--line-strong); border-radius: 9px; padding: 9px 12px; font-size: 13px; background: #fff; }

.tl-box h3 { font-size: 13px; font-weight: 700; color: var(--ink-2); margin-bottom: 12px; }
.tl-list { position: relative; padding-left: 20px; display: grid; gap: 10px; }
.tl-list::before { content: ""; position: absolute; left: 5px; top: 8px; bottom: 8px; width: 2px; background: #c5d9d2; }
.tl-row { position: relative; display: flex; align-items: center; gap: 10px; flex-wrap: wrap; font-size: 12.5px; }
.tl-pin { position: absolute; left: -19px; width: 10px; height: 10px; border-radius: 999px; background: var(--brand); border: 2px solid #fff; box-shadow: 0 0 0 1.5px var(--brand); }
.tl-time { font-size: 11.5px; color: var(--muted); min-width: 144px; }
.tl-note { color: var(--ink-2); }
.empty-txt { padding: 20px; text-align: center; color: var(--muted); font-size: 13px; }
</style>
