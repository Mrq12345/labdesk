<script setup>
import { ref } from 'vue'
import { labRequest } from '../api'

const props = defineProps({
  token: String,
  username: String,
  agentConfigured: Boolean,
})

const mode = ref('agent') // 'agent' | 'knowledge'
const input = ref('')
const busy = ref(false)
const messages = ref([])
const knowledgeAns = ref(null)
const history = []

const prompts = [
  '查询可用电子显微镜',
  '查看明天 08:00-18:00 的空闲时段',
  '查询我最近的预约记录',
]

async function send(text) {
  const q = (text ?? input.value).trim()
  if (!q || busy.value) return
  input.value = ''
  busy.value = true
  try {
    if (mode.value === 'knowledge') {
      knowledgeAns.value = await labRequest('/knowledge/ask', { question: q }, {}, props.token)
      return
    }
    messages.value.push({ role: 'user', text: q, tools: [] })
    const res = await labRequest('/agent/chat', { message: q, history: history.slice(-6) }, {}, props.token)
    messages.value.push({ role: 'assistant', text: res.answer, mode: res.mode, tools: res.tools || [] })
    if (res.mode === 'AGENT') {
      history.push({ role: 'user', content: q }, { role: 'assistant', content: res.answer.slice(0, 4000) })
    }
  } catch (e) {
    messages.value.push({ role: 'assistant', text: e.message, tools: [] })
  } finally {
    busy.value = false
  }
}

const toolsMeta = [
  { name: 'search_devices', desc: '按关键词检索实验室设备及启停状态' },
  { name: 'query_availability', desc: 'O(n) 区间裁剪/合并/求补计算空闲时间窗口' },
  { name: 'list_my_bookings', desc: '仅查询服务端绑定账号本人预约（101 行截断保护）' },
]
</script>

<template>
  <div class="cp-split">
    <!-- Left 65%: Chat / Knowledge Canvas -->
    <section class="card cp-chat">
      <div class="cp-head">
        <div class="cp-switch">
          <button :class="{ active: mode === 'agent' }" @click="mode = 'agent'">AI 预约助手</button>
          <button :class="{ active: mode === 'knowledge' }" @click="mode = 'knowledge'">知识规则问答</button>
        </div>
        <button v-if="messages.length && mode === 'agent'" class="btn btn-sm" @click="messages = []; history.length = 0">清空对话</button>
      </div>

      <div v-if="mode === 'agent'" class="cp-body">
        <div v-if="!messages.length" class="cp-welcome">
          <div class="cw-icon">
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z"/></svg>
          </div>
          <h3>你好，{{ username }}！我可以帮你只读查询设备与预约</h3>
          <p>通过 Spring AI Alibaba 接入 DashScope，手动控制工具循环并严格绑定当前登录身份。</p>
          <div class="cw-chips">
            <button v-for="p in prompts" :key="p" class="btn btn-sm" @click="send(p)">{{ p }}</button>
          </div>
        </div>

        <div v-else class="cp-msgs">
          <div v-for="(m, idx) in messages" :key="idx" class="msg-wrap" :class="m.role">
            <div class="bubble" :class="m.role">
              <span class="b-role">{{ m.role === 'user' ? username : 'LabDesk Copilot' }}</span>
              <p>{{ m.text }}</p>
            </div>
            <details v-for="(t, ti) in m.tools" :key="ti" class="tool-card" open>
              <summary>
                <span class="tc-check">✓</span>
                <code class="mono">{{ t.name }}</code>
                <span class="tc-tag">{{ t.success ? '调用成功' : '已拦截' }}</span>
              </summary>
              <pre class="tc-json">{{ JSON.stringify(t.result ?? t.error ?? t, null, 2) }}</pre>
            </details>
          </div>
        </div>
      </div>

      <div v-else class="cp-body">
        <div v-if="knowledgeAns" class="qa-box">
          <span class="pill pill-enabled">{{ knowledgeAns.mode }}</span>
          <p class="qa-text">{{ knowledgeAns.answer }}</p>
          <div v-if="knowledgeAns.sources?.length" class="qa-src">
            <span v-for="s in knowledgeAns.sources" :key="s.id" class="pill pill-nodot pill-accepted">[{{ s.id }}] {{ s.title }}</span>
          </div>
        </div>
        <div v-else class="cp-welcome">
          <h3>实验室规则与流程知识库</h3>
          <p>输入例如「预约取消后时段是否释放？」或「故障工单如何处理？」。</p>
        </div>
      </div>

      <form class="cp-input" @submit.prevent="send()">
        <input v-model="input" :placeholder="mode === 'agent' ? '输入问题，例如：查询明天电子显微镜空闲时段' : '输入实验室规则问题…'" />
        <button class="btn btn-primary" :disabled="busy">{{ busy ? '查询中…' : '发送' }}</button>
      </form>
    </section>

    <!-- Right 35%: Guardrail & Capability Inspector -->
    <aside class="cp-side">
      <section class="card card-pad">
        <div class="gi-head">
          <h3>运行态与安全护栏</h3>
          <span class="pill" :class="agentConfigured ? 'pill-enabled' : 'pill-cancelled'">{{ agentConfigured ? 'DashScope 已就绪' : '未配置' }}</span>
        </div>
        <div class="gi-stat">
          <span>服务端绑定身份</span>
          <strong class="mono">{{ username }}</strong>
        </div>
        <div class="gi-stat">
          <span>单次循环预算上限</span>
          <strong>4 轮模型 / 8 次工具</strong>
        </div>
        <div class="gi-stat">
          <span>框架自动工具执行</span>
          <strong class="mono" style="color:var(--brand)">enabled = false</strong>
        </div>
      </section>

      <section class="card card-pad">
        <h3 style="font-size:13.5px;margin-bottom:10px">已注册只读工具 (3)</h3>
        <div class="tool-list">
          <div v-for="t in toolsMeta" :key="t.name" class="tl-card">
            <code class="mono">{{ t.name }}</code>
            <p>{{ t.desc }}</p>
          </div>
        </div>
      </section>
    </aside>
  </div>
</template>

<style scoped>
.cp-split { display: grid; grid-template-columns: 1.55fr 0.85fr; gap: 16px; align-items: start; }
.cp-chat { display: flex; flex-direction: column; min-height: 580px; overflow: hidden; }
.cp-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border-bottom: 1px solid var(--line); background: var(--surface-2); }
.cp-switch { display: inline-flex; padding: 3px; background: #e1ebe7; border-radius: 9px; gap: 3px; }
.cp-switch button { border: 0; background: transparent; padding: 5px 12px; border-radius: 7px; font-size: 12.5px; font-weight: 600; color: var(--muted); cursor: pointer; }
.cp-switch button.active { background: #fff; color: var(--brand); box-shadow: var(--shadow-sm); }

.cp-body { flex: 1; padding: 18px 20px; overflow-y: auto; display: flex; flex-direction: column; }
.cp-welcome { margin: auto; text-align: center; max-width: 440px; display: grid; gap: 10px; justify-items: center; }
.cw-icon { width: 48px; height: 48px; border-radius: 14px; background: var(--brand-soft); color: var(--brand); display: grid; place-items: center; border: 1px solid var(--brand-border); }
.cp-welcome p { font-size: 13px; color: var(--muted); }
.cw-chips { display: flex; gap: 8px; flex-wrap: wrap; justify-content: center; margin-top: 6px; }

.cp-msgs { display: grid; gap: 12px; }
.msg-wrap { display: grid; gap: 6px; max-width: 88%; }
.msg-wrap.user { justify-self: end; }
.msg-wrap.assistant { justify-self: start; }
.bubble { padding: 11px 14px; border-radius: 12px; font-size: 13.5px; line-height: 1.55; }
.bubble.user { background: linear-gradient(135deg, #0f766e 0%, #0d625b 100%); color: #fff; border-bottom-right-radius: 3px; }
.bubble.assistant { background: #f5faf8; border: 1px solid var(--line); color: var(--ink); border-bottom-left-radius: 3px; }
.b-role { display: block; font-size: 10.5px; font-weight: 700; opacity: 0.78; margin-bottom: 3px; }

.tool-card { border: 1px solid #d1e6df; border-radius: 10px; background: #fbfdfc; overflow: hidden; }
.tool-card summary { display: flex; align-items: center; gap: 8px; padding: 7px 11px; cursor: pointer; font-size: 12px; background: #eff7f4; }
.tc-check { color: var(--brand); font-weight: 800; }
.tc-tag { margin-left: auto; font-size: 11px; color: var(--brand-ink); font-weight: 600; }
.tc-json { margin: 0; padding: 10px 12px; background: #0a221e; color: #ccfbf1; font-family: var(--font-mono); font-size: 11px; line-height: 1.45; overflow-x: auto; max-height: 170px; }

.qa-box { background: var(--surface-2); border: 1px solid var(--line); border-radius: 12px; padding: 18px; display: grid; gap: 10px; justify-items: start; }
.qa-text { font-size: 14px; line-height: 1.6; }
.qa-src { display: flex; gap: 8px; flex-wrap: wrap; }

.cp-input { display: flex; gap: 10px; padding: 12px 16px; border-top: 1px solid var(--line); background: #fff; }
.cp-input input { flex: 1; border: 1px solid var(--line-strong); border-radius: 9px; padding: 9px 12px; font-size: 13.5px; outline: none; }
.cp-input input:focus { border-color: var(--brand); box-shadow: 0 0 0 3px rgba(15,118,110,0.14); }

.cp-side { display: grid; gap: 14px; }
.gi-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 12px; }
.gi-head h3 { font-size: 13.5px; font-weight: 700; }
.gi-stat { display: flex; align-items: center; justify-content: space-between; padding: 8px 0; border-top: 1px solid var(--line); font-size: 12.5px; }
.gi-stat span { color: var(--muted); }
.tool-list { display: grid; gap: 9px; }
.tl-card { padding: 10px 12px; border-radius: 10px; background: var(--surface-2); border: 1px solid var(--line); display: grid; gap: 3px; }
.tl-card code { font-size: 12px; font-weight: 700; color: var(--brand); }
.tl-card p { font-size: 11.5px; color: var(--muted); line-height: 1.45; }
</style>
