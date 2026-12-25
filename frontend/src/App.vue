<script setup>
import { computed, ref } from 'vue'
import { labRequest } from './api'
import LoginView from './components/LoginView.vue'
import BookingBoardView from './components/BookingBoardView.vue'
import TicketSplitView from './components/TicketSplitView.vue'
import AgentCopilotView from './components/AgentCopilotView.vue'
import DeviceAdminView from './components/DeviceAdminView.vue'

const session = ref(null)
const loginErr = ref('')
const busy = ref(false)
const toast = ref({ text: '', err: false })
const tab = ref('bookings')

const devices = ref([])
const bookings = ref([])
const tickets = ref([])
const agentConfigured = ref(false)

const isAdmin = computed(() => session.value?.role === 'ADMIN')
const headMap = {
  bookings: ['Equipment Occupancy', '设备预约看板', '实时可视化占用时段，行锁与半开区间保障并发防重叠。'],
  tickets: ['Fault Ticket Desk', '故障工单台', '主从双栏流转视图，五阶段状态机与同事务审计流水。'],
  agent: ['Read-Only Copilot', 'AI 预约助手', '服务端绑定身份的 DashScope 只读工具调用与规则知识库。'],
  devices: ['Hardware & Cache', '设备与缓存管理', 'Redis Lua 代际校验一致性缓存与设备启停控制台。'],
}

function notify(text, err = false) {
  toast.value = { text, err }
  if (text && !err) setTimeout(() => { if (toast.value.text === text) toast.value.text = '' }, 3200)
}

async function refresh() {
  if (!session.value?.token) return
  const tok = session.value.token
  const [d, b, t, a] = await Promise.all([
    labRequest('/devices', undefined, {}, tok),
    labRequest('/bookings', undefined, {}, tok),
    labRequest('/tickets', undefined, {}, tok),
    labRequest('/agent/status', undefined, {}, tok),
  ])
  devices.value = d
  bookings.value = b
  tickets.value = t
  agentConfigured.value = !!a.configured
}

async function handleLogin({ username, password }) {
  busy.value = true
  loginErr.value = ''
  try {
    session.value = await labRequest('/login', { username, password })
    tab.value = 'bookings'
    await refresh()
  } catch (e) {
    loginErr.value = e.message
  } finally {
    busy.value = false
  }
}

async function handleLogout() {
  try { await labRequest('/logout', {}, {}, session.value?.token) } catch {}
  session.value = null
  devices.value = []
  bookings.value = []
  tickets.value = []
}

async function act(fn, okText) {
  busy.value = true
  try {
    await fn()
    if (okText) notify(okText)
    await refresh()
  } catch (e) {
    notify(e.message, true)
  } finally {
    busy.value = false
  }
}

const onBook = (payload) => act(
  () => labRequest('/bookings', payload, { 'Idempotency-Key': crypto.randomUUID() }, session.value.token),
  '预约已提交并写入防重叠校验事务'
)
const onCancel = (b) => act(
  () => labRequest(`/bookings/${b.id}/cancel`, { version: b.version }, {}, session.value.token),
  '预约已取消，时段已释放'
)
const onCreateTicket = (p) => act(() => labRequest('/tickets', p, {}, session.value.token), '故障工单已创建')
const onTransitionTicket = ({ id, status, version, note }) => act(
  () => labRequest(`/tickets/${id}/transition`, { status, version, note }, {}, session.value.token),
  '工单状态已流转并记录审计事件'
)
const onAddDevice = (name) => act(() => labRequest('/devices', { name }, {}, session.value.token), '设备已新增并轮换缓存代次')
const onUpdateDevice = ({ id, name }) => act(() => labRequest(`/devices/${id}/update`, { name }, {}, session.value.token), '设备名称已更新')
const onToggleDevice = ({ id, enabled }) => act(() => labRequest(`/devices/${id}/status`, { enabled }, {}, session.value.token), enabled ? '设备已启用' : '设备已停用')
</script>

<template>
  <LoginView v-if="!session" :error="loginErr" :busy="busy" @login="handleLogin" />

  <div v-else class="ld-shell">
    <!-- Persistent Deep-Pine Sidebar -->
    <aside class="ld-side">
      <div class="ld-brand">
        <span class="ld-logo">
          <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M9 3h6"/><path d="M10 3v6.5L5.2 18a2 2 0 0 0 1.7 3h10.2a2 2 0 0 0 1.7-3L14 9.5V3"/></svg>
        </span>
        <div><strong>LabDesk</strong><span>Smart Lab v1.0</span></div>
      </div>

      <nav class="ld-nav" aria-label="功能导航">
        <button class="ld-nav-btn" data-tab="bookings" :class="{ active: tab === 'bookings' }" @click="tab = 'bookings'">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/></svg>
          设备预约看板
        </button>
        <button class="ld-nav-btn" data-tab="tickets" :class="{ active: tab === 'tickets' }" @click="tab = 'tickets'">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z"/></svg>
          故障工单台
        </button>
        <button class="ld-nav-btn" data-tab="agent" :class="{ active: tab === 'agent' }" @click="tab = 'agent'">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
          AI 预约助手
        </button>
        <button v-if="isAdmin" class="ld-nav-btn" data-tab="devices" :class="{ active: tab === 'devices' }" @click="tab = 'devices'">
          <svg width="17" height="17" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg>
          设备与缓存管理
        </button>
      </nav>

      <div class="ld-side-foot">
        <div class="ld-user">
          <span class="ld-avatar">{{ (session.username[0] || 'U').toUpperCase() }}</span>
          <div><strong>{{ session.username }}</strong><span>{{ isAdmin ? '管理员' : '实验室成员' }}</span></div>
        </div>
        <button class="ld-logout" @click="handleLogout">退出</button>
      </div>
    </aside>

    <!-- Main Dynamic Workspace -->
    <main class="ld-main">
      <header class="ld-head">
        <div>
          <span class="ld-eyebrow">{{ headMap[tab][0] }}</span>
          <h1>{{ headMap[tab][1] }}</h1>
          <p>{{ headMap[tab][2] }}</p>
        </div>
      </header>

      <div v-if="toast.text" class="ld-toast" :class="{ err: toast.err }">{{ toast.text }}</div>

      <BookingBoardView
        v-if="tab === 'bookings'"
        :devices="devices" :bookings="bookings" :tickets="tickets"
        :agent-configured="agentConfigured" :is-admin="isAdmin" :busy="busy"
        @book="onBook" @cancel="onCancel"
      />
      <TicketSplitView
        v-else-if="tab === 'tickets'"
        :devices="devices" :tickets="tickets"
        :token="session.token" :is-admin="isAdmin" :busy="busy"
        @create-ticket="onCreateTicket" @transition-ticket="onTransitionTicket"
      />
      <AgentCopilotView
        v-else-if="tab === 'agent'"
        :token="session.token" :username="session.username" :agent-configured="agentConfigured"
      />
      <DeviceAdminView
        v-else-if="tab === 'devices' && isAdmin"
        :devices="devices" :busy="busy"
        @add-device="onAddDevice" @update-device="onUpdateDevice" @toggle-device="onToggleDevice"
      />
    </main>
  </div>
</template>
