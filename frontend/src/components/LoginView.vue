<script setup>
import { ref } from 'vue'
const emit = defineEmits(['login'])
const props = defineProps({ error: String, busy: Boolean })
const username = ref('admin')
const password = ref('labdesk-demo')
function submit() {
  emit('login', { username: username.value.trim(), password: password.value })
}
function fill(u) {
  username.value = u
  password.value = 'labdesk-demo'
}
</script>

<template>
  <div class="ld-login">
    <section class="ld-hero">
      <div class="hero-mesh" aria-hidden="true"></div>
      <div class="hero-content">
        <div class="hb">
          <span class="hb-logo">
            <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2"><path d="M9 3h6"/><path d="M10 3v6.5L5.2 18a2 2 0 0 0 1.7 3h10.2a2 2 0 0 0 1.7-3L14 9.5V3"/></svg>
          </span>
          <strong>LabDesk</strong>
          <span class="hb-tag">v1.0</span>
        </div>
        <h1>智能实验室设备<br/><span>预约、运维与只读助手</span></h1>
        <p>基于 MySQL 行锁与半开区间的防重叠预约、同事务工单审计状态机、Redis Lua 代际缓存一致性，以及绑定身份的 DashScope 只读预约助手。</p>
        <div class="hero-feats">
          <div><strong>20 并发争抢 1 成功</strong><span>FOR UPDATE + 联合唯一键幂等</span></div>
          <div><strong>5 状态强一致审计</strong><span>乐观锁 + ticket_event 同事务</span></div>
          <div><strong>Lua 代际防旧读</strong><span>afterCommit 原子轮换</span></div>
        </div>
      </div>
    </section>
    <section class="ld-form-pane">
      <div class="lf-card">
        <span class="pill pill-enabled">Smart Lab Console</span>
        <h2>登录工作台</h2>
        <p class="lf-sub">选择演示账号或输入实验室凭据进入系统。</p>
        <div class="demo-chips">
          <button type="button" class="btn btn-sm" @click="fill('admin')">admin（管理员）</button>
          <button type="button" class="btn btn-sm" @click="fill('alice')">alice（成员）</button>
          <button type="button" class="btn btn-sm" @click="fill('bob')">bob（成员）</button>
        </div>
        <form @submit.prevent="submit" class="lf-form">
          <label class="field">用户名<input id="username" v-model="username" required /></label>
          <label class="field">密码<input id="password" v-model="password" type="password" required /></label>
          <div v-if="props.error" class="ld-toast err">{{ props.error }}</div>
          <button class="btn btn-primary lf-btn" :disabled="props.busy">{{ props.busy ? '登录中…' : '进入工作台' }}</button>
        </form>
      </div>
    </section>
  </div>
</template>

<style scoped>
.ld-login { display: grid; grid-template-columns: 1.15fr 0.85fr; min-height: 100vh; }
.ld-hero {
  position: relative; overflow: hidden;
  background: linear-gradient(145deg, #061c18 0%, #0b2c26 52%, #0f453c 100%);
  color: #f0fdfa; display: flex; align-items: center; padding: 56px clamp(36px, 6vw, 80px);
}
.hero-mesh {
  position: absolute; inset: 0;
  background-image: linear-gradient(rgba(167,243,208,0.07) 1px, transparent 1px), linear-gradient(90deg, rgba(167,243,208,0.07) 1px, transparent 1px);
  background-size: 40px 40px;
  mask-image: radial-gradient(ellipse at 30% 45%, black 30%, transparent 82%);
}
.hero-content { position: relative; z-index: 1; display: grid; gap: 28px; max-width: 560px; }
.hb { display: flex; align-items: center; gap: 12px; }
.hb-logo { width: 42px; height: 42px; border-radius: 12px; display: grid; place-items: center; background: linear-gradient(135deg, #14b8a6 0%, #0f766e 100%); }
.hb strong { font-size: 22px; }
.hb-tag { font-family: var(--font-mono); font-size: 11px; padding: 2px 9px; border-radius: 999px; background: rgba(45,212,191,0.18); border: 1px solid rgba(94,234,212,0.35); color: #99f6e4; }
.hero-content h1 { font-size: clamp(30px, 3.4vw, 40px); font-weight: 800; line-height: 1.2; letter-spacing: -0.02em; }
.hero-content h1 span { background: linear-gradient(90deg, #5eead4 0%, #34d399 100%); -webkit-background-clip: text; background-clip: text; color: transparent; }
.hero-content p { font-size: 14.5px; color: #ccf0e8; line-height: 1.65; }
.hero-feats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 10px; }
.hero-feats div { background: rgba(255,255,255,0.06); border: 1px solid rgba(167,243,208,0.2); border-radius: 11px; padding: 12px; display: grid; gap: 3px; }
.hero-feats strong { font-size: 13px; color: #fff; }
.hero-feats span { font-size: 11px; color: #99cdc1; }

.ld-form-pane { display: grid; place-items: center; padding: 40px; background: var(--bg); }
.lf-card { width: min(410px, 100%); background: #fff; border: 1px solid var(--line); border-radius: 18px; padding: 34px 30px; box-shadow: var(--shadow-lg); display: grid; gap: 12px; }
.lf-card h2 { font-size: 24px; }
.lf-sub { font-size: 13px; color: var(--muted); }
.demo-chips { display: flex; gap: 7px; flex-wrap: wrap; }
.lf-form { display: grid; gap: 14px; margin-top: 6px; }
.lf-btn { width: 100%; padding: 10px; margin-top: 4px; }
</style>
