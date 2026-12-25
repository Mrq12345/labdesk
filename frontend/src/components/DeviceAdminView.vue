<script setup>
import { ref, watch } from 'vue'

const props = defineProps({
  devices: Array,
  busy: Boolean,
})
const emit = defineEmits(['add-device', 'update-device', 'toggle-device'])

const newName = ref('')
const draftNames = ref({})

watch(
  () => props.devices,
  (list) => {
    const map = {}
    for (const d of list) map[d.id] = d.name
    draftNames.value = map
  },
  { immediate: true }
)

function submitAdd() {
  if (!newName.value.trim()) return
  emit('add-device', newName.value.trim())
  newName.value = ''
}
</script>

<template>
  <div class="dv-wrap">
    <!-- Redis Lua Generation Cache Architecture Banner -->
    <section class="redis-banner">
      <div class="rb-left">
        <span class="rb-badge">REDIS LUA CACHE</span>
        <div>
          <h3>设备列表代际一致性缓存</h3>
          <p>写操作在 <code>afterCommit</code> 执行 Lua 原子轮换 <code class="mono">labdesk:cache:{devices}:generation</code> 并删除列表；读回填前校验代际防止旧读覆盖。</p>
        </div>
      </div>
      <div class="rb-stats">
        <div><strong>300s</strong><span>TTL + 0–20% 抖动</span></div>
        <div><strong>MySQL</strong><span>缓存异常自动降级</span></div>
      </div>
    </section>

    <!-- Add Device Bar -->
    <section class="card card-pad add-bar">
      <input v-model="newName" placeholder="输入新实验设备名称，例如：高分辨透射电镜" @keyup.enter="submitAdd" />
      <button class="btn btn-primary" :disabled="busy" @click="submitAdd">+ 新增设备</button>
    </section>

    <!-- 3-Column Visual Hardware Card Grid -->
    <section class="hw-grid">
      <article v-for="d in devices" :key="d.id" class="card hw-card" :class="{ off: !d.enabled }">
        <div class="hw-top">
          <div class="hw-icon" :class="{ off: !d.enabled }">
            <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.9"><rect x="2" y="3" width="20" height="14" rx="2"/><line x1="8" y1="21" x2="16" y2="21"/><line x1="12" y1="17" x2="12" y2="21"/></svg>
          </div>
          <span class="pill" :class="d.enabled ? 'pill-enabled' : 'pill-disabled'">{{ d.enabled ? '已启用' : '已停用' }}</span>
        </div>
        <div class="hw-id mono">DEVICE #{{ d.id }}</div>
        <input v-model="draftNames[d.id]" class="hw-input" maxlength="100" />
        <div class="hw-foot">
          <button class="btn btn-sm" :disabled="busy" @click="emit('update-device', { id: d.id, name: draftNames[d.id] })">保存名称</button>
          <button
            class="btn btn-sm"
            :class="d.enabled ? 'btn-danger-soft' : 'btn-primary'"
            :disabled="busy"
            @click="emit('toggle-device', { id: d.id, enabled: !d.enabled })"
          >
            {{ d.enabled ? '停用设备' : '启用设备' }}
          </button>
        </div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.dv-wrap { display: grid; gap: 16px; }
.redis-banner {
  background: linear-gradient(115deg, #09231f 0%, #113b34 100%);
  color: #f0fdfa; border-radius: 14px; padding: 20px 24px;
  display: flex; align-items: center; justify-content: space-between; gap: 20px; flex-wrap: wrap;
  box-shadow: var(--shadow-md);
}
.rb-left { display: grid; gap: 7px; max-width: 680px; }
.rb-badge {
  font-family: var(--font-mono); font-size: 10.5px; font-weight: 700; letter-spacing: 0.08em;
  background: rgba(45, 212, 191, 0.2); border: 1px solid rgba(94, 234, 212, 0.35);
  color: #5eead4; padding: 3px 9px; border-radius: 999px; width: fit-content;
}
.rb-left h3 { font-size: 18px; }
.rb-left p { font-size: 12.5px; color: #c7e6de; line-height: 1.5; }
.rb-left code { font-family: var(--font-mono); color: #99f6e4; background: rgba(255,255,255,0.08); padding: 1px 5px; border-radius: 4px; }
.rb-stats { display: flex; gap: 18px; }
.rb-stats div { display: grid; gap: 2px; border-left: 1px solid rgba(167,243,208,0.22); padding-left: 16px; }
.rb-stats strong { font-size: 20px; color: #5eead4; font-family: var(--font-mono); }
.rb-stats span { font-size: 11px; color: #99cdc1; }

.add-bar { display: flex; gap: 12px; align-items: center; }
.add-bar input { flex: 1; border: 1px solid var(--line-strong); border-radius: 9px; padding: 9px 12px; font-size: 13.5px; outline: none; }
.add-bar input:focus { border-color: var(--brand); box-shadow: 0 0 0 3px rgba(15,118,110,0.14); }

.hw-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 16px; }
.hw-card { padding: 18px 20px; display: grid; gap: 10px; border-top: 3px solid var(--brand); }
.hw-card.off { border-top-color: #e11d48; background: #fafcfb; }
.hw-top { display: flex; align-items: center; justify-content: space-between; }
.hw-icon { width: 46px; height: 46px; border-radius: 12px; background: var(--brand-soft); color: var(--brand); border: 1px solid var(--brand-border); display: grid; place-items: center; }
.hw-icon.off { background: var(--rose-soft); color: var(--rose-ink); border-color: var(--rose-border); }
.hw-id { font-size: 11px; font-weight: 700; color: var(--muted); letter-spacing: 0.06em; }
.hw-input { border: 1px solid var(--line-strong); border-radius: 8px; padding: 8px 10px; font-size: 14px; font-weight: 600; color: var(--ink); background: #fff; }
.hw-foot { display: flex; justify-content: space-between; gap: 8px; padding-top: 8px; border-top: 1px solid var(--line); }
</style>
