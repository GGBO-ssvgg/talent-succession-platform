<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import MarkdownIt from 'markdown-it'
import DOMPurify from 'dompurify'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  chatStream,
  deleteAgentSession,
  listAgentMessages,
  listAgentSessions,
  type AgentSession,
  type AgentView,
} from '@/api/agent'
import AgentDataCard from '@/components/AgentDataCard.vue'
import AppIcon from '@/components/AppIcon.vue'

const route = useRoute()
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })
const render = (src: string) => DOMPurify.sanitize(md.render(src))

interface Message {
  role: 'user' | 'assistant'
  text: string
  html?: string
  tools?: string[]
  thinking?: string
  view?: AgentView
}

const sessions = ref<AgentSession[]>([])
const sessionsLoading = ref(false)
const historyVisible = ref(false)
const sessionId = ref<string>(crypto.randomUUID())
const messages = ref<Message[]>([])
const input = ref('')
const sending = ref(false)
const listRef = ref<HTMLDivElement>()

const currentTitle = computed(
  () => sessions.value.find((s) => s.sessionId === sessionId.value)?.title || '新会话',
)

const quickPrompts = [
  '本月流失风险最高的部门是哪个？',
  '研发中心的继任储备是否充足？',
  '哪些员工高潜但绩效偏低？',
  '近三年培训 ROI 变化如何？',
]

function welcome(): Message {
  const m: Message = {
    role: 'assistant',
    text: '我是人才梯队智能助手。所有结论都来自系统工具查询，可追溯到具体数据。',
  }
  m.html = render(m.text)
  return m
}

async function loadSessions() {
  sessionsLoading.value = true
  try {
    sessions.value = await listAgentSessions()
  } finally {
    sessionsLoading.value = false
  }
}

function newSession() {
  historyVisible.value = false
  sessionId.value = crypto.randomUUID()
  messages.value = [welcome()]
  input.value = ''
  scrollBottom()
}

async function switchSession(s: AgentSession) {
  if (sending.value) {
    ElMessage.warning('正在回答中，请稍候')
    return
  }
  sessionId.value = s.sessionId
  const history = await listAgentMessages(s.sessionId)
  messages.value = history.length
    ? history.map((m) => ({ role: m.role, text: m.content, html: render(m.content) }))
    : [welcome()]
  historyVisible.value = false
  scrollBottom()
}

async function removeSession(s: AgentSession) {
  try {
    await ElMessageBox.confirm(`确定删除会话「${s.title}」？`, '提示', { type: 'warning' })
  } catch {
    return
  }
  await deleteAgentSession(s.sessionId)
  if (s.sessionId === sessionId.value) newSession()
  await loadSessions()
}

async function scrollBottom() {
  await nextTick()
  if (listRef.value) listRef.value.scrollTop = listRef.value.scrollHeight
}

async function send(text?: string) {
  const content = (text ?? input.value).trim()
  if (!content || sending.value) return
  input.value = ''
  messages.value.push({ role: 'user', text: content, html: render(content) })
  const target: Message = { role: 'assistant', text: '', html: '' }
  messages.value.push(target)
  sending.value = true
  const tools: string[] = []
  await scrollBottom()

  try {
    await chatStream(content, sessionId.value, (ev) => {
      if (ev.event === 'thought') {
        target.thinking = '正在分析…'
      } else if (ev.event === 'tool') {
        if (ev.data.status === 'running') {
          const name = String(ev.data.name || '')
          if (name && !tools.includes(name)) tools.push(name)
        }
      } else if (ev.event === 'delta') {
        target.thinking = ''
        const chunk = String(ev.data.text || '')
        target.text = ev.data.append ? target.text + chunk : chunk
        target.html = render(target.text)
        target.tools = [...tools]
      } else if (ev.event === 'render') {
        target.view = ev.data.view as AgentView
      } else if (ev.event === 'done') {
        target.thinking = ''
        const doneTools = (ev.data.tools as string[]) || []
        target.tools = [...new Set([...tools, ...doneTools])]
        target.html = render(target.text)
      } else if (ev.event === 'error') {
        target.text = `调用失败：${ev.data.message}`
        target.html = render(target.text)
        target.thinking = ''
      }
      scrollBottom()
    }, undefined, route.path)
  } catch (e) {
    target.text = `连接失败：${(e as Error).message}`
    target.html = render(target.text)
  } finally {
    sending.value = false
    target.thinking = ''
    target.html = render(target.text)
    await loadSessions()
    scrollBottom()
  }
}

function onEnter(e: KeyboardEvent) {
  if (e.isComposing || e.keyCode === 229) return
  if (!e.shiftKey) {
    e.preventDefault()
    send()
  }
}

onMounted(async () => {
  await loadSessions()
  messages.value = [welcome()]
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Agent Workbench</div>
    <h2 class="page-title">Agent 工作台</h2>

    <div class="workbench">
      <section class="chat-panel">
        <div class="chat-head">
          <div class="chat-head-main">
            <div class="chat-title">{{ currentTitle }}</div>
            <div class="cell-sub">当前会话 · 上下文 /agent</div>
          </div>
          <div class="chat-head-ops">
            <div class="quick head-quick">
              <el-button v-for="p in quickPrompts.slice(0, 2)" :key="p" size="small" @click="send(p)">{{ p }}</el-button>
            </div>

            <el-tooltip content="新建会话" placement="bottom" :show-after="300">
              <button class="icon-btn" aria-label="新建会话" @click="newSession">
                <AppIcon name="plus" :size="16" />
              </button>
            </el-tooltip>

            <el-popover
              v-model:visible="historyVisible"
              placement="bottom-end"
              :width="300"
              trigger="click"
              popper-class="agent-history-popper"
              :show-arrow="false"
            >
              <template #reference>
                <button
                  class="icon-btn"
                  :class="{ active: historyVisible }"
                  aria-label="历史会话"
                  title="历史会话"
                >
                  <AppIcon name="history" :size="16" />
                  <span v-if="sessions.length" class="icon-badge">
                    {{ sessions.length > 99 ? '99+' : sessions.length }}
                  </span>
                </button>
              </template>

              <div class="history-pop">
                <div class="history-pop-head">
                  <span class="history-pop-title">历史会话</span>
                  <button class="history-new" @click="newSession">
                    <AppIcon name="plus" :size="12" />
                    新会话
                  </button>
                </div>
                <div v-loading="sessionsLoading" class="history-list">
                  <div
                    v-for="s in sessions"
                    :key="s.sessionId"
                    :class="['history-item', { active: s.sessionId === sessionId }]"
                    role="button"
                    tabindex="0"
                    @click="switchSession(s)"
                    @keydown.enter="switchSession(s)"
                  >
                    <div class="history-item-main">
                      <div class="history-item-title">{{ s.title || '未命名会话' }}</div>
                      <div class="history-item-meta">{{ s.messageCount }} 条 · {{ s.updateTime }}</div>
                    </div>
                    <button class="history-del" title="删除会话" @click.stop="removeSession(s)">
                      <AppIcon name="trash" :size="13" />
                    </button>
                  </div>
                  <div v-if="!sessions.length && !sessionsLoading" class="history-empty">暂无历史会话</div>
                </div>
              </div>
            </el-popover>
          </div>
        </div>

        <div ref="listRef" class="chat-list">
          <div v-for="(m, i) in messages" :key="i" :class="['bubble-row', m.role]">
            <div v-if="m.role === 'assistant'" class="avatar">AI</div>
            <div class="bubble">
              <div v-if="m.thinking" class="thinking">{{ m.thinking }}</div>
              <div v-if="m.html" class="markdown" v-html="m.html" />
              <div v-if="m.tools?.length" class="tool-tags">
                <el-tag v-for="t in m.tools" :key="t" size="small" type="info">工具 · {{ t }}</el-tag>
              </div>
              <AgentDataCard v-if="m.view" :view="m.view" />
              <div v-if="!m.html && !m.thinking" class="thinking">正在思考…</div>
            </div>
          </div>
          <div v-if="!messages.length" class="empty">输入问题开始对话</div>
        </div>

        <div class="chat-input">
          <el-input
            v-model="input"
            type="textarea"
            :rows="3"
            resize="none"
            placeholder="输入问题，Enter 发送，Shift + Enter 换行"
            @keydown.enter="onEnter"
          />
          <div class="input-actions">
            <div class="quick">
              <el-button v-for="p in quickPrompts.slice(2)" :key="p" size="small" @click="send(p)">{{ p }}</el-button>
            </div>
            <el-button type="primary" :loading="sending" @click="send()">发送</el-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.workbench {
  height: calc(100vh - 220px);
  min-height: 520px;
  margin-top: 16px;
}
.chat-panel {
  border: 1px solid var(--tp-line);
  border-radius: 10px;
  background: #fff;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  height: 100%;
}
.chat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 16px;
  border-bottom: 1px solid var(--tp-line);
  flex-wrap: wrap;
}
.chat-head-main {
  min-width: 0;
}
.chat-head-ops {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  flex-wrap: wrap;
}
.head-quick {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.icon-btn {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 32px;
  height: 32px;
  padding: 0;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  background: #fff;
  color: #565b64;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease,
    transform 0.12s ease;
}
.icon-btn:hover {
  background: #f6f8fc;
  border-color: #dbe3f0;
  color: var(--tp-primary);
}
.icon-btn:active {
  transform: scale(0.94);
}
.icon-btn.active {
  background: var(--tp-primary-soft);
  border-color: #cfe2f7;
  color: var(--tp-primary);
}
.icon-badge {
  position: absolute;
  top: -6px;
  right: -6px;
  min-width: 16px;
  height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--tp-primary);
  color: #fff;
  font-size: 10px;
  font-weight: 600;
  line-height: 16px;
  text-align: center;
}
.history-pop {
  width: 100%;
}
.history-pop-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 4px 10px;
}
.history-pop-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--tp-ink);
}
.history-new {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 6px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: var(--tp-primary);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: background 0.15s ease;
}
.history-new:hover {
  background: var(--tp-primary-soft);
}
.history-list {
  max-height: 320px;
  overflow-y: auto;
  margin: 0 -4px;
}
.history-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  outline: none;
  transition: background 0.15s ease;
}
.history-item:hover,
.history-item:focus-visible {
  background: #f7f9fc;
}
.history-item.active {
  background: var(--tp-primary-soft);
}
.history-item-main {
  flex: 1;
  min-width: 0;
}
.history-item-title {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--tp-ink);
}
.history-item.active .history-item-title {
  color: var(--tp-primary);
}
.history-item-meta {
  margin-top: 2px;
  font-size: 11px;
  color: var(--tp-sub);
}
.history-del {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #b3b8c2;
  cursor: pointer;
  opacity: 0.45;
  transition: opacity 0.15s ease, background 0.15s ease, color 0.15s ease;
}
.history-item:hover .history-del,
.history-item:focus-within .history-del {
  opacity: 1;
}
.history-del:hover {
  background: #fdeeee;
  color: #dc2626;
}
.history-empty {
  padding: 24px 0;
  text-align: center;
  font-size: 12px;
  color: var(--tp-sub);
}
.chat-title {
  max-width: 46vw;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13.5px;
  font-weight: 600;
}
.chat-list {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  background: #fbfcfe;
}
.bubble-row {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}
.bubble-row.user {
  justify-content: flex-end;
}
.avatar {
  width: 28px;
  height: 28px;
  border-radius: 8px;
  background: var(--tp-primary);
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.bubble {
  max-width: 78%;
  padding: 10px 12px;
  border-radius: 10px;
  background: #fff;
  border: 1px solid var(--tp-line);
  font-size: 13px;
  line-height: 1.65;
}
.bubble-row.user .bubble {
  background: var(--tp-primary);
  color: #fff;
  border-color: var(--tp-primary);
}
.markdown :deep(p) {
  margin: 0 0 6px;
}
.markdown :deep(a) {
  color: var(--tp-primary);
}
.thinking {
  font-size: 12px;
  color: var(--tp-sub);
  font-style: italic;
}
.tool-tags {
  display: flex;
  gap: 4px;
  flex-wrap: wrap;
  margin-top: 6px;
}
.chat-input {
  border-top: 1px solid var(--tp-line);
  padding: 10px 14px 12px;
}
.input-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 8px;
  flex-wrap: wrap;
}
.quick {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}
.quick :deep(.el-button) {
  font-size: 11px;
}
.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  margin-top: 2px;
}
.empty {
  text-align: center;
  color: var(--tp-sub);
  font-size: 12.5px;
  padding: 32px 0;
}
@media (max-width: 1100px) {
  .head-quick {
    display: none;
  }
}
@media (max-width: 768px) {
  .workbench {
    height: calc(100vh - 200px);
    min-height: 460px;
  }
  .chat-head {
    padding: 10px 12px;
  }
  .chat-title {
    max-width: 58vw;
  }
  .chat-list {
    padding: 12px;
  }
  .bubble {
    max-width: 88%;
  }
  .chat-input {
    padding: 8px 12px 10px;
  }
}
</style>

<style>
.agent-history-popper.el-popover.el-popper {
  padding: 10px;
  border: 1px solid var(--tp-line);
  border-radius: 12px;
  box-shadow: 0 12px 32px rgba(16, 24, 40, 0.12);
}
.agent-history-popper .el-popper__arrow {
  display: none;
}
</style>
