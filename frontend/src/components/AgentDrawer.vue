<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import MarkdownIt from 'markdown-it'
import DOMPurify from 'dompurify'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  chatStream,
  deleteAgentSession,
  listAgentMessages,
  listAgentSessions,
  renameAgentSession,
  type AgentMessage,
  type AgentSession,
  type AgentView,
} from '@/api/agent'
import { useAuthStore } from '@/stores/auth'
import AgentDataCard from './AgentDataCard.vue'
import AppIcon from './AppIcon.vue'
import LlmConfigDialog from './LlmConfigDialog.vue'

const auth = useAuthStore()
const route = useRoute()

const md = new MarkdownIt({
  html: false, // 禁止内嵌 HTML，配合 DOMPurify 双重防注入
  linkify: true,
  breaks: true, // 模型输出常用单换行分段，不转 <br> 会挤成一块
})

function render(src: string): string {
  return DOMPurify.sanitize(md.render(src))
}

interface Message {
  role: 'user' | 'assistant'
  text: string
  html?: string
  tools?: string[]
  /** 工具明细折叠状态 */
  toolsOpen?: boolean
  /** 思考中的提示文案，独立于正文，避免和流式增量拼在一起 */
  thinking?: string
  /** 展示型卡片描述符：明细由卡片自行加载，不进入模型上下文 */
  view?: AgentView
}

const visible = ref(false)
const configVisible = ref(false)
/** 会话侧栏是否展开 */
const historyOpen = ref(false)
const input = ref('')
const sending = ref(false)
/** 正在逐字输出，用于显示光标 */
const streaming = ref(false)
const messages = ref<Message[]>([])
const listRef = ref<HTMLDivElement>()
const inputRef = ref<HTMLTextAreaElement>()
const sessionId = ref<string>(crypto.randomUUID())
const pendingTools = ref<string[]>([])
/** 历史会话列表 */
const sessions = ref<AgentSession[]>([])
const sessionsLoading = ref(false)
/** 正在重命名的会话 id */
const renamingId = ref('')
const renameText = ref('')
/** 当前会话是否已有真实对话（用于决定要不要提示保存） */
const currentTitle = computed(
  () => sessions.value.find((s) => s.sessionId === sessionId.value)?.title || '新会话',
)

async function loadSessions() {
  sessionsLoading.value = true
  try {
    sessions.value = await listAgentSessions()
  } catch {
    // 历史列表拿不到不影响聊天，静默忽略
  } finally {
    sessionsLoading.value = false
  }
}

function newSession() {
  // 切会话时丢弃上一轮未执行的流式渲染，避免旧消息被后续节流任务改到
  cancelPaint()
  sessionId.value = crypto.randomUUID()
  messages.value = [welcomeMessage()]
  historyOpen.value = false
}

function welcomeMessage(): Message {
  const m: Message = {
    role: 'assistant',
    text: `${currentUi.value.welcome}\n\n所有结论都来自系统数据，可追溯到具体查询。`,
  }
  m.html = render(m.text)
  return m
}

/** 切换到某个历史会话，回填完整对话 */
async function switchSession(s: AgentSession) {
  if (s.sessionId === sessionId.value) {
    historyOpen.value = false
    return
  }
  if (sending.value) {
    ElMessage.warning('正在回答中，请稍候')
    return
  }
  const sid = s.sessionId
  try {
    const rows = await listAgentMessages(sid)
    if (rows.length) {
      messages.value = rows.map((r: AgentMessage) => {
        const m: Message = { role: r.role === 'user' ? 'user' : 'assistant', text: r.content || '' }
        if (m.role === 'assistant') m.html = render(m.text)
        return m
      })
    } else {
      messages.value = [welcomeMessage()]
    }
    sessionId.value = sid
    historyOpen.value = false
    await scrollToBottom()
  } catch (e) {
    ElMessage.error(`加载会话失败：${(e as Error).message}`)
  }
}

function startRename(s: AgentSession) {
  renamingId.value = s.sessionId
  renameText.value = s.title
}

async function commitRename(s: AgentSession) {
  const title = renameText.value.trim()
  renamingId.value = ''
  if (!title || title === s.title) return
  try {
    await renameAgentSession(s.sessionId, title)
    s.title = title
  } catch (e) {
    ElMessage.error(`重命名失败：${(e as Error).message}`)
  }
}

async function removeSession(s: AgentSession) {
  try {
    await ElMessageBox.confirm(`确认删除会话「${s.title}」？删除后不可恢复。`, '删除会话', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await deleteAgentSession(s.sessionId)
    sessions.value = sessions.value.filter((x) => x.sessionId !== s.sessionId)
    if (s.sessionId === sessionId.value) {
      newSession()
    }
    ElMessage.success('已删除')
  } catch (e) {
    ElMessage.error(`删除失败：${(e as Error).message}`)
  }
}

interface PageUi {
  welcome: string
  suggestions: { icon: string; text: string }[]
}

const DEFAULT_UI: PageUi = {
  welcome: '你好，我可以查询员工画像、继任候选、流失预警、健康度指标等数据。',
  suggestions: [
    { icon: 'alert', text: '本部门有哪些高危流失预警？' },
    { icon: 'trophy', text: '研发总监岗的继任候选前三名是谁？' },
    { icon: 'chart', text: '当前梯队健康度如何？' },
    { icon: 'user', text: '帮我找一个员工的画像' },
  ],
}

/** 按侧边栏页面给出与该页业务一致的欢迎语与快捷问题。 */
const PAGE_UI: Record<string, PageUi> = {
  '/home': {
    welcome: '我在总览页。可以帮你查梯队健康度、未来趋势和部门风险对比。',
    suggestions: [
      { icon: 'chart', text: '当前梯队健康度如何？' },
      { icon: 'chart', text: '未来几个季度流失率趋势如何？' },
      { icon: 'alert', text: '哪个部门风险最高？' },
      { icon: 'alert', text: '本部门有多少高危流失预警？' },
    ],
  },
  '/my': {
    welcome: '我在我的工作台。可以查本人画像、绩效、技能差距与学习路径进度。',
    suggestions: [
      { icon: 'user', text: '查看我的完整画像' },
      { icon: 'trophy', text: '我的学习路径进行到哪一步？' },
      { icon: 'chart', text: '我最需要补的技能是什么？' },
      { icon: 'chart', text: '我的最近绩效表现如何？' },
    ],
  },
  '/archive': {
    welcome: '我在员工档案页。可以按部门、岗位、学历、绩效等条件筛人并查看分布。',
    suggestions: [
      { icon: 'user', text: '研发部有多少人？' },
      { icon: 'chart', text: '本科学历以上员工有多少？' },
      { icon: 'trophy', text: '工龄最长的员工是谁？' },
      { icon: 'user', text: '列出试用期员工名单' },
    ],
  },
  '/archive/skills': {
    welcome: '我在技能树页。可以查技能分类、核心技能，以及谁会某项技能。',
    suggestions: [
      { icon: 'trophy', text: '有哪些核心技能？' },
      { icon: 'chart', text: '技术类技能分类下有哪些技能？' },
      { icon: 'user', text: '谁会 Python 且达到 4 级？' },
      { icon: 'user', text: '哪些员工持有技能证书？' },
    ],
  },
  '/succession': {
    welcome: '我在梯队规划页。可以查关键岗位、继任候选排名与继任风险。',
    suggestions: [
      { icon: 'alert', text: '哪些关键岗位没有合格继任者？' },
      { icon: 'alert', text: '风险最高的关键岗位是哪些？' },
      { icon: 'trophy', text: '研发总监岗的继任候选前三名是谁？' },
      { icon: 'chart', text: '各岗位储备充足率如何？' },
    ],
  },
  '/succession/churn': {
    welcome: '我在流失预警与人才池页。可以查员工流失预警、处理状态和人才池供需缺口。',
    suggestions: [
      { icon: 'alert', text: '当前高危流失预警有哪些？' },
      { icon: 'chart', text: '预警集中在哪些部门？' },
      { icon: 'chart', text: '人才池缺口多少？' },
      { icon: 'alert', text: '哪些关键岗位继任风险最高？' },
    ],
  },
  '/training': {
    welcome: '我在智能培训页。可以查课程、学习路径生成结果与培训效果。',
    suggestions: [
      { icon: 'trophy', text: '有哪些领导力课程？' },
      { icon: 'user', text: '推荐适合研发经理的课程' },
      { icon: 'chart', text: '某员工的学习路径进行到哪一步？' },
      { icon: 'chart', text: '培训路径效果如何？' },
    ],
  },
  '/promotion': {
    welcome: '我在晋升决策页。可以查晋升计划、候选人、多人对比、模拟评估与历史案例。',
    suggestions: [
      { icon: 'trophy', text: '有哪些晋升计划？' },
      { icon: 'user', text: '某计划里谁符合晋升条件？' },
      { icon: 'chart', text: '比较两名候选人的岗位匹配度' },
      { icon: 'chart', text: '某员工晋升目标岗位的成功率如何？' },
    ],
  },
}

const currentUi = computed(() => PAGE_UI[route.path] || DEFAULT_UI)
const suggestions = computed(() => currentUi.value.suggestions)

// 页面切换后，若还在欢迎态就把欢迎语与建议同步到新页面
watch(
  () => route.path,
  () => {
    if (sending.value || messages.value.length > 1) return
    messages.value = [welcomeMessage()]
  },
)

const canSend = computed(() => input.value.trim().length > 0 && !sending.value)

function pushMessage(role: 'user' | 'assistant', text: string): Message {
  const m: Message = { role, text }
  if (role === 'assistant') m.html = render(text)
  messages.value.push(m)
  // 必须返回 reactive 代理：直接改数组里的原始对象属性不会触发视图更新，
  // 增量会全部攒到下一次其他状态变化时才一次性显示（表现为"等半天突然全出来"）
  return messages.value[messages.value.length - 1] as Message
}

/**
 * 流式渲染节流：模型可能 10ms 吐一个分片，每片都全量跑
 * MarkdownIt + DOMPurify 会把主线程占满，浏览器来不及绘制中间帧。
 * 这里按 80ms 合并刷新，既保留打字机观感，也不阻塞渲染。
 */
const PAINT_INTERVAL = 80
let paintTimer = 0
let paintTarget: Message | null = null
let lastPaint = 0

function paintSoon(target: Message) {
  paintTarget = target
  if (paintTimer) return
  const wait = Math.max(0, PAINT_INTERVAL - (performance.now() - lastPaint))
  paintTimer = window.setTimeout(() => {
    paintTimer = 0
    lastPaint = performance.now()
    const t = paintTarget
    if (!t) return
    t.html = render(t.text)
    scrollToBottom()
  }, wait)
}

function cancelPaint() {
  if (paintTimer) {
    clearTimeout(paintTimer)
    paintTimer = 0
  }
  paintTarget = null
}

/** 立即渲染最终内容，并取消未执行的节流任务 */
function paintNow(target: Message) {
  cancelPaint()
  target.html = render(target.text)
  scrollToBottom()
}

function open() {
  visible.value = true
  // 历史列表只在首开/发消息后加载，打开面板时补一次，避免点历史图标看到空列表
  loadSessions()
  if (!messages.value.length) {
    messages.value = [welcomeMessage()]
  }
}

// 历史浮层展开时刷新列表（新建/切换会话都会关掉浮层，只在展开瞬间拉一次）
watch(historyOpen, (v) => {
  if (v) loadSessions()
})

// 关闭抽屉时同步收起历史浮层，避免浮层残留在页面上
watch(visible, (v) => {
  if (!v) historyOpen.value = false
})

function toggleTools(m: Message) {
  m.toolsOpen = !m.toolsOpen
}

async function scrollToBottom() {
  await nextTick()
  if (listRef.value) {
    listRef.value.scrollTop = listRef.value.scrollHeight
  }
}

/** 输入框随内容增高，上限约 5 行 */
function autoGrow(el: HTMLTextAreaElement | undefined) {
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 110)}px`
}

function onEnter(e: KeyboardEvent) {
  // 中文输入法候选框未结束（e.isComposing / keyCode 229）时，Enter 属于选词，不能发送
  if (e.isComposing || e.keyCode === 229) return
  // Shift+Enter 换行，Enter 直接发送（飞书交互习惯）
  if (!e.shiftKey) {
    e.preventDefault()
    send()
  }
}

async function send(text?: string) {
  const content = (text ?? input.value).trim()
  if (!content || sending.value) return
  input.value = ''
  pushMessage('user', content)
  const target = pushMessage('assistant', '')
  sending.value = true
  pendingTools.value = []
  await scrollToBottom()

  try {
    await chatStream(content, sessionId.value, (ev) => {
      if (ev.event === 'thought') {
        // 思考提示单独占位：delta 是追加写入，写进 text 会把提示词拼到回答开头
        target.thinking = '正在分析…'
      } else if (ev.event === 'tool') {
        const name = String(ev.data.name || '')
        if (ev.data.status === 'running') {
          pendingTools.value.push(name)
        }
      } else if (ev.event === 'delta') {
        // append=true 表示增量片段，直接拼接形成打字机效果；
        // 降级兜底分支不带 append，是整段文本
        const chunk = String(ev.data.text || '')
        target.thinking = ''
        target.text = ev.data.append ? target.text + chunk : chunk
        target.tools = [...new Set(pendingTools.value)]
        streaming.value = true
        paintSoon(target)
      } else if (ev.event === 'render') {
        // 展示解耦：只收描述符，明细由卡片自己拉，模型上下文里没有这些数据
        target.view = ev.data.view as AgentView
      } else if (ev.event === 'done') {
        const tools = (ev.data.tools as string[]) || []
        target.tools = [...new Set([...(target.tools || []), ...tools])]
        target.thinking = ''
        streaming.value = false
        paintNow(target)
      } else if (ev.event === 'error') {
        target.text = `调用失败：${ev.data.message}`
        target.thinking = ''
        streaming.value = false
        paintNow(target)
      }
      scrollToBottom()
    }, undefined, route.path)
  } catch (e) {
    target.text = `连接失败：${(e as Error).message}`
    paintNow(target)
  } finally {
    sending.value = false
    streaming.value = false
    pendingTools.value = []
    // 收尾兜底：任何分支结束时都保证最终内容已渲染，且清掉未执行的节流任务
    paintNow(target)
    scrollToBottom()
    // 后端已用首条消息生成标题，刷新列表让侧栏同步显示
    loadSessions()
  }
}

function reset() {
  newSession()
  loadSessions()
}
</script>

<template>
  <div>
    <button class="fab" title="智能助手" @click="open">
      <span>AI</span>
    </button>

    <el-drawer v-model="visible" size="600px" :with-header="false" class="agent-drawer">
      <div class="chat">
        <!-- 顶栏 -->
        <header class="head">
          <div class="head-l">
            <span class="logo">AI</span>
            <div class="head-t">
              <div class="title">{{ currentTitle }}</div>
              <div class="sub">结论均可溯源到具体查询</div>
            </div>
          </div>
          <div class="head-ops">
            <el-tooltip content="新会话" placement="bottom">
              <button class="icon-btn" @click="reset">
                <AppIcon name="plus" :size="16" />
              </button>
            </el-tooltip>
            <el-popover
              v-model:visible="historyOpen"
              placement="bottom-end"
              :width="300"
              trigger="click"
              popper-class="drawer-history-popper"
              :show-arrow="false"
            >
              <template #reference>
                <button class="icon-btn" :class="{ active: historyOpen }" title="历史会话">
                  <AppIcon name="history" :size="16" />
                </button>
              </template>

              <div class="hp">
                <div class="hp-head">
                  <span class="hp-title">历史会话</span>
                  <button class="hp-new" @click="newSession">
                    <AppIcon name="plus" :size="12" />
                    新会话
                  </button>
                </div>
                <div class="hp-list">
                  <p v-if="sessionsLoading" class="hp-empty">加载中…</p>
                  <p v-else-if="!sessions.length" class="hp-empty">暂无历史会话</p>
                  <div
                    v-for="s in sessions"
                    :key="s.sessionId"
                    :class="['hp-item', { on: s.sessionId === sessionId }]"
                    @click="switchSession(s)"
                  >
                    <div class="hp-main">
                      <div class="hp-row">
                        <input
                          v-if="renamingId === s.sessionId"
                          v-model="renameText"
                          class="hp-input"
                          @click.stop
                          @keyup.enter="commitRename(s)"
                          @keyup.esc="renamingId = ''"
                          @blur="commitRename(s)"
                        />
                        <span v-else class="hp-name">{{ s.title }}</span>
                        <span class="hp-count">{{ s.messageCount }}</span>
                      </div>
                    </div>
                    <div v-if="renamingId !== s.sessionId" class="hp-ops">
                      <button class="hp-op" title="重命名" @click.stop="startRename(s)">
                        <AppIcon name="edit" :size="13" />
                      </button>
                      <button class="hp-op danger" title="删除" @click.stop="removeSession(s)">
                        <AppIcon name="trash" :size="13" />
                      </button>
                    </div>
                  </div>
                </div>
              </div>
            </el-popover>
            <el-tooltip v-if="auth.can('system:manage')" content="大模型配置" placement="bottom">
              <button class="icon-btn" @click="configVisible = true">
                <AppIcon name="gear" :size="16" />
              </button>
            </el-tooltip>
            <button class="icon-btn" @click="visible = false">
              <AppIcon name="close" :size="16" />
            </button>
          </div>
        </header>

        <!-- 消息区 -->
        <div ref="listRef" class="messages">
          <template v-for="(m, i) in messages" :key="i">
            <!-- 用户：右对齐气泡 -->
            <div v-if="m.role === 'user'" class="row user">
              <div class="u-bubble">{{ m.text }}</div>
              <div class="avatar u">我</div>
            </div>

            <!-- 助手：左对齐，无气泡 -->
            <div v-else class="row ai">
              <div class="avatar ai">AI</div>
              <div class="a-col">
                <!-- 工具调用：可折叠灰条 -->
                <div v-if="m.tools?.length" class="tools" @click="toggleTools(m)">
                  <AppIcon name="search" :size="12" />
                  <span>已查询 {{ m.tools.length }} 项数据</span>
                  <AppIcon :name="m.toolsOpen ? 'chevronDown' : 'chevronRight'" :size="12" />
                </div>
                <div v-if="m.toolsOpen && m.tools?.length" class="tools-detail">
                  <span v-for="t in m.tools" :key="t" class="t-chip">{{ t }}</span>
                </div>

                <!-- 正文 -->
                <div class="a-body">
                  <!-- eslint-disable-next-line vue/no-v-html -- 已过 DOMPurify，html:false 禁用内嵌标签 -->
                  <div v-if="m.html" class="md" v-html="m.html" />
                  <div v-else class="thinking">
                    <span v-if="m.thinking" class="think-text">{{ m.thinking }}</span>
                    <span class="dot" /><span class="dot" /><span class="dot" />
                  </div>
                  <span v-if="streaming && i === messages.length - 1" class="caret" />
                </div>

                <!-- 展示解耦：明细卡片独立取数，不经过模型 -->
                <AgentDataCard v-if="m.view" :view="m.view" />
              </div>
            </div>
          </template>

          <!-- 欢迎区建议卡片 -->
          <div v-if="messages.length <= 1" class="welcome">
            <div class="w-title">可以这样问</div>
            <div class="w-grid">
              <button
                v-for="s in suggestions"
                :key="s.text"
                class="w-card"
                :disabled="sending"
                @click="send(s.text)"
              >
                <span class="w-ico"><AppIcon :name="s.icon" :size="15" /></span>
                <span class="w-txt">{{ s.text }}</span>
              </button>
            </div>
          </div>
        </div>

        <!-- 输入区 -->
        <footer class="composer">
          <div class="c-box">
            <textarea
              ref="inputRef"
              v-model="input"
              class="c-input"
              rows="1"
              placeholder="输入你的问题，Enter 发送 / Shift+Enter 换行"
              :disabled="sending"
              @input="autoGrow($event.target as HTMLTextAreaElement)"
              @keydown.enter="onEnter"
            />
            <button class="c-send" :disabled="!canSend" @click="send()">
              <span v-if="sending" class="spin" />
              <AppIcon v-else name="send" :size="16" />
            </button>
          </div>
          <div class="c-tip">平台仅支持查询，写操作请到对应页面</div>
        </footer>
      </div>
    </el-drawer>

    <LlmConfigDialog v-if="auth.can('system:manage')" v-model="configVisible" />
  </div>
</template>

<style scoped>
/* ---------- 悬浮入口 ---------- */
.fab {
  position: fixed;
  right: 28px;
  bottom: 32px;
  width: 50px;
  height: 50px;
  border-radius: 14px;
  border: none;
  background: linear-gradient(135deg, #2b8bf5, #66b4ff);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  letter-spacing: 0.5px;
  cursor: pointer;
  box-shadow: 0 6px 16px rgba(43, 139, 245, 0.28);
  z-index: 2000;
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.fab:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 22px rgba(43, 139, 245, 0.34);
}

/* ---------- 骨架 ---------- */
.chat {
  display: flex;
  flex-direction: column;
  height: 100%;
  padding: 18px 0 14px;
  background: #fff;
}

/* 抽屉自身留白：顶栏不顶视口，底部不贴边 */
:deep(.agent-drawer .el-drawer__body) {
  padding: 0 20px;
}

/* ---------- 顶栏 ---------- */
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 2px 16px;
  border-bottom: 1px solid #f0f2f5;
  flex-shrink: 0;
}

.head-l {
  display: flex;
  align-items: center;
  gap: 10px;
}

.logo {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  background: linear-gradient(135deg, #2b8bf5, #66b4ff);
  color: #fff;
  font-size: 12px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.head-t .title {
  font-size: 15px;
  font-weight: 600;
  color: #1f2329;
  line-height: 1.3;
}

.head-t .sub {
  font-size: 11px;
  color: #9198a1;
  margin-top: 1px;
}

.head-ops {
  display: flex;
  align-items: center;
  gap: 2px;
}

.icon-btn {
  width: 30px;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: none;
  border-radius: 6px;
  background: transparent;
  cursor: pointer;
  color: #646a73;
  transition: background 0.14s ease, color 0.14s ease;
}

.icon-btn:hover {
  background: #f2f5f9;
  color: #2b8bf5;
}

.icon-btn.active {
  background: #eef4fd;
  color: #2b8bf5;
}

/* ---------- 历史会话浮层 ---------- */
.hp-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 2px 2px 10px;
}

.hp-title {
  font-size: 13px;
  font-weight: 600;
  color: #1f2329;
}

.hp-new {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 6px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #2b8bf5;
  font-family: inherit;
  font-size: 12px;
  cursor: pointer;
  transition: background 0.14s ease;
}

.hp-new:hover {
  background: #eef4fd;
}

.hp-list {
  max-height: 320px;
  overflow-y: auto;
  margin: 0 -4px;
}

.hp-empty {
  margin: 22px 0;
  text-align: center;
  font-size: 12.5px;
  color: #a6acb4;
}

.hp-item {
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 8px;
  cursor: pointer;
  border: 1px solid transparent;
  transition: background 0.14s ease, border-color 0.14s ease;
}

.hp-item:hover {
  background: #f7f8fa;
}

.hp-item:hover .hp-ops {
  opacity: 1;
}

.hp-item.on {
  background: #f2f7fe;
  border-color: #c5ddf9;
}

.hp-main {
  flex: 1;
  min-width: 0;
}

.hp-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.hp-name {
  flex: 1;
  min-width: 0;
  font-size: 12.5px;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.hp-item.on .hp-name {
  color: #2b8bf5;
  font-weight: 500;
}

.hp-count {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 9px;
  background: #f0f2f5;
  color: #8f959e;
  font-size: 11px;
}

.hp-input {
  flex: 1;
  min-width: 0;
  padding: 3px 7px;
  border: 1px solid #2b8bf5;
  border-radius: 5px;
  outline: none;
  font-family: inherit;
  font-size: 12.5px;
  color: #1f2329;
}

.hp-ops {
  display: flex;
  gap: 2px;
  opacity: 0.45;
  transition: opacity 0.14s ease;
}

.hp-op {
  width: 24px;
  height: 24px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: #8f959e;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.hp-op:hover {
  background: #e8eaed;
  color: #1f2329;
}

.hp-op.danger:hover {
  background: #fef0ef;
  color: #d1453b;
}

/* ---------- 消息区 ---------- */
.messages {
  flex: 1;
  overflow-y: auto;
  padding: 18px 4px 8px;
}

.row {
  display: flex;
  gap: 10px;
  margin-bottom: 22px;
}

.row.user {
  justify-content: flex-end;
}

.row.ai {
  align-items: flex-start;
}

.avatar {
  width: 30px;
  height: 30px;
  border-radius: 8px;
  font-size: 11px;
  font-weight: 700;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.avatar.ai {
  background: linear-gradient(135deg, #2b8bf5, #66b4ff);
  color: #fff;
}

.avatar.u {
  background: #eef1f5;
  color: #5c6470;
}

.u-bubble {
  max-width: 78%;
  padding: 9px 13px;
  border-radius: 10px 10px 3px 10px;
  background: #eef4fd;
  color: #1f2329;
  font-size: 13.5px;
  line-height: 1.7;
  white-space: pre-wrap;
  word-break: break-word;
}

.a-col {
  flex: 1;
  min-width: 0;
}

/* 工具调用折叠条 */
.tools {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  margin-bottom: 8px;
  padding: 4px 9px;
  border-radius: 6px;
  background: #f7f8fa;
  border: 1px solid #eef0f3;
  font-size: 11.5px;
  color: #646a73;
  cursor: pointer;
  user-select: none;
  transition: background 0.14s ease;
}

.tools:hover {
  background: #eef1f5;
}

.tools > :last-child {
  color: #9198a1;
}

.tools-detail {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
  margin-bottom: 8px;
}

.t-chip {
  padding: 2px 7px;
  border-radius: 4px;
  background: #f2f5f9;
  color: #5c6470;
  font-size: 11px;
  font-family: Consolas, Monaco, monospace;
}

.a-body {
  position: relative;
  font-size: 13.5px;
  line-height: 1.78;
  color: #1f2329;
  word-break: break-word;
}

/* 打字光标 */
.caret {
  display: inline-block;
  width: 2px;
  height: 14px;
  margin-left: 2px;
  vertical-align: -2px;
  background: #2b8bf5;
  animation: blink 1s steps(2, start) infinite;
}

@keyframes blink {
  to {
    visibility: hidden;
  }
}

/* 思考中三点 */
.thinking {
  display: flex;
  align-items: center;
  gap: 4px;
  padding: 6px 0;
}

.think-text {
  margin-right: 3px;
  font-size: 12.5px;
  color: #9198a1;
}

.dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #b6bcc4;
  animation: bounce 1.1s infinite ease-in-out;
}

.dot:nth-child(2) {
  animation-delay: 0.15s;
}

.dot:nth-child(3) {
  animation-delay: 0.3s;
}

@keyframes bounce {
  0%,
  60%,
  100% {
    transform: translateY(0);
    opacity: 0.5;
  }
  30% {
    transform: translateY(-4px);
    opacity: 1;
  }
}

/* ---------- 欢迎建议 ---------- */
.welcome {
  padding: 4px 0 8px 40px;
}

.w-title {
  font-size: 12px;
  color: #9198a1;
  margin-bottom: 10px;
}

.w-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.w-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 11px;
  border: 1px solid #e8eaed;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  text-align: left;
  font-family: inherit;
  transition: border-color 0.14s ease, background 0.14s ease;
}

.w-card:hover:not(:disabled) {
  border-color: #a8cdf7;
  background: #f8fbff;
}

.w-card:disabled {
  cursor: not-allowed;
  opacity: 0.55;
}

.w-ico {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  border-radius: 6px;
  background: #f2f6fc;
  color: #2b8bf5;
}

.w-txt {
  font-size: 12.5px;
  color: #39424e;
  line-height: 1.5;
}

/* ---------- 输入区 ---------- */
.composer {
  flex-shrink: 0;
  padding-top: 10px;
  border-top: 1px solid #f0f2f5;
}

.c-box {
  position: relative;
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding: 8px 8px 8px 12px;
  border: 1px solid #e5e8ec;
  border-radius: 10px;
  background: #fff;
  transition: border-color 0.14s ease, box-shadow 0.14s ease;
}

.c-box:focus-within {
  border-color: #a8cdf7;
  box-shadow: 0 0 0 3px rgba(43, 139, 245, 0.08);
}

.c-input {
  flex: 1;
  border: none;
  outline: none;
  resize: none;
  font-family: inherit;
  font-size: 13.5px;
  line-height: 1.65;
  color: #1f2329;
  max-height: 110px;
  padding: 3px 0;
  background: transparent;
}

.c-input::placeholder {
  color: #b0b5bd;
}

.c-send {
  width: 30px;
  height: 30px;
  flex-shrink: 0;
  border: none;
  border-radius: 7px;
  background: #2b8bf5;
  color: #fff;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background 0.14s ease, opacity 0.14s ease;
}

.c-send:disabled {
  background: #dfe3e8;
  cursor: not-allowed;
}

.spin {
  width: 12px;
  height: 12px;
  border: 2px solid rgba(255, 255, 255, 0.45);
  border-top-color: #fff;
  border-radius: 50%;
  animation: spin 0.7s linear infinite;
}

@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}

.c-tip {
  margin-top: 7px;
  font-size: 11px;
  color: #a6acb4;
  text-align: center;
}

/* ---------- Markdown 排版 ---------- */
.md > :first-child {
  margin-top: 0;
}

.md > :last-child {
  margin-bottom: 0;
}

.md p {
  margin: 0 0 9px;
}

.md strong {
  font-weight: 600;
  color: #10151c;
}

.md h1,
.md h2,
.md h3,
.md h4 {
  margin: 16px 0 8px;
  font-size: 14px;
  font-weight: 600;
  line-height: 1.5;
}

.md ul,
.md ol {
  margin: 6px 0 10px;
  padding-left: 20px;
}

.md li {
  margin: 4px 0;
}

.md li > p {
  margin: 0;
}

.md ul {
  list-style: disc;
}

.md ol {
  list-style: decimal;
}

.md code {
  padding: 1px 5px;
  border-radius: 4px;
  background: #f0f2f5;
  color: #d1453b;
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
}

.md pre {
  margin: 10px 0;
  padding: 11px 13px;
  border-radius: 8px;
  background: #f7f8fa;
  border: 1px solid #eef0f3;
  overflow-x: auto;
}

.md pre code {
  padding: 0;
  background: transparent;
  color: #39424e;
  font-size: 12px;
  line-height: 1.6;
}

.md blockquote {
  margin: 10px 0;
  padding: 2px 0 2px 12px;
  border-left: 3px solid #dfe3e8;
  color: #646a73;
}

.md table {
  width: 100%;
  margin: 10px 0;
  border-collapse: collapse;
  font-size: 12.5px;
}

.md th,
.md td {
  padding: 7px 9px;
  border: 1px solid #e5e8ec;
  text-align: left;
}

.md th {
  background: #f7f8fa;
  font-weight: 600;
  color: #39424e;
}

.md tr:nth-child(even) td {
  background: #fbfcfd;
}

.md hr {
  margin: 14px 0;
  border: none;
  border-top: 1px solid #eef0f3;
}

.md a {
  color: #2b8bf5;
  text-decoration: none;
}

.md a:hover {
  text-decoration: underline;
}
</style>

<style>
/* 历史浮层被 teleport 到 body，样式需脱离 scoped 作用域 */
.drawer-history-popper.el-popover.el-popper {
  padding: 10px;
  border: 1px solid #e5e8ec;
  border-radius: 10px;
  box-shadow: 0 12px 32px rgba(16, 24, 40, 0.12);
}
</style>
