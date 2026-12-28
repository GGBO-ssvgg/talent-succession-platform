<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createKbDoc,
  deleteKbDoc,
  getKbStatus,
  listKbChunks,
  listKbDocs,
  resetKbDoc,
  syncKb,
  type KbChunkVO,
  type KbDocVO,
  type KbStatus,
} from '@/api/kb'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const canManage = computed(() => auth.can('kb:manage'))

const docs = ref<KbDocVO[]>([])
const loading = ref(false)
const keyword = ref('')

const statusData = ref<KbStatus | null>(null)
const statusError = ref('')
const syncing = ref(false)

const filtered = computed(() => {
  const kw = keyword.value.trim()
  if (!kw) return docs.value
  return docs.value.filter((d) => d.title.includes(kw) || (d.source || '').includes(kw))
})

const dimText = computed(() => {
  const dims = statusData.value?.dims || {}
  const keys = Object.keys(dims)
  return keys.length ? keys.join(' / ') : '-'
})

const statCards = computed(() => [
  { label: '文档数', value: docs.value.length, unit: '篇' },
  { label: '已就绪', value: docs.value.filter((d) => d.status === 1).length, unit: '篇' },
  { label: '索引分块', value: statusData.value?.chunks ?? '-', unit: '块' },
  { label: '向量维度', value: dimText.value, unit: '' },
])

const pendingCount = computed(() => docs.value.filter((d) => d.status !== 1).length)

async function fetchDocs() {
  loading.value = true
  try {
    docs.value = await listKbDocs()
  } finally {
    loading.value = false
  }
}

async function fetchStatus() {
  try {
    statusData.value = await getKbStatus()
    statusError.value = ''
  } catch (e) {
    statusData.value = null
    statusError.value = e instanceof Error ? e.message : 'Agent 服务不可用'
  }
}

async function handleSync() {
  syncing.value = true
  try {
    const res = await syncKb()
    if (res.failed && res.failed.length) {
      ElMessage.warning(`已处理 ${res.docs} 篇，其中 ${res.failed.length} 篇失败，详见文档状态`)
    } else {
      ElMessage.success(`已向量化 ${res.docs} 篇文档，共 ${res.chunks} 个分块`)
    }
    await Promise.all([fetchDocs(), fetchStatus()])
  } catch (e) {
    ElMessage.error(e instanceof Error ? e.message : '同步失败')
  } finally {
    syncing.value = false
  }
}

// ---------- 新增文档 ----------
const dialog = ref(false)
const saving = ref(false)
const form = reactive({ title: '', source: '', content: '' })

function openCreate() {
  Object.assign(form, { title: '', source: '', content: '' })
  dialog.value = true
}

async function saveDoc() {
  if (!form.title.trim()) {
    ElMessage.warning('请填写文档标题')
    return
  }
  if (!form.content.trim()) {
    ElMessage.warning('请粘贴正文（支持 Markdown，按 # 标题分段）')
    return
  }
  saving.value = true
  try {
    await createKbDoc({
      title: form.title.trim(),
      source: form.source.trim() || undefined,
      content: form.content,
    })
    ElMessage.success('已保存，点击「同步向量化」后 Agent 才能检索到')
    dialog.value = false
    await fetchDocs()
  } finally {
    saving.value = false
  }
}

// ---------- 行操作 ----------
async function resetDoc(row: KbDocVO) {
  await resetKbDoc(row.id)
  ElMessage.success('已置为待向量化，点击「同步向量化」生效')
  await fetchDocs()
}

async function removeDoc(row: KbDocVO) {
  try {
    await ElMessageBox.confirm(
      `删除《${row.title}》及其 ${row.chunkCount} 个分块？该操作不可恢复。`,
      '删除确认',
      { type: 'warning' },
    )
  } catch {
    return
  }
  await deleteKbDoc(row.id)
  ElMessage.success('已删除')
  await Promise.all([fetchDocs(), fetchStatus()])
}

// ---------- 分块预览 ----------
const drawer = ref(false)
const chunksLoading = ref(false)
const chunks = ref<KbChunkVO[]>([])
const currentDoc = ref<KbDocVO | null>(null)

async function openChunks(row: KbDocVO) {
  currentDoc.value = row
  drawer.value = true
  chunksLoading.value = true
  try {
    chunks.value = await listKbChunks(row.id)
  } finally {
    chunksLoading.value = false
  }
}

function statusTagType(status: number) {
  if (status === 1) return 'success'
  if (status === 2) return 'danger'
  return 'warning'
}

function formatTime(value?: string) {
  return (value || '').slice(0, 16).replace('T', ' ')
}

onMounted(() => {
  fetchDocs()
  fetchStatus()
})
</script>

<template>
  <div class="page">
    <div class="page-eyebrow">Knowledge Base</div>
    <h2 class="page-title">知识库</h2>
    <p class="page-sub">
      制度、流程、规范类文档的原文库。上传后由 Agent 服务切分成块并向量化，Agent 回答制度类问题时只依据检索片段作答并标注引用编号。
    </p>

    <div class="stat-grid">
      <div v-for="s in statCards" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div v-if="statusError" class="notice">
      <span class="notice-text">
        索引状态读取失败：{{ statusError }}。请确认 Agent 服务（8000）已启动，文档仍可正常维护。
      </span>
      <el-button link type="primary" @click="fetchStatus">重试</el-button>
    </div>
    <div v-else-if="statusData" class="notice notice-ok">
      <span class="notice-text">
        检索模型 <b class="mono">{{ statusData.embeddingModel || '未配置' }}</b>
        · TopK {{ statusData.topK }}
        · 相似度下限 {{ statusData.minScore }}
        · 只剔除近零噪声，相关性由提示词判断
      </span>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="keyword"
          placeholder="标题 / 来源"
          clearable
          style="width: 200px"
        />
        <span v-if="pendingCount" class="cell-sub">有 {{ pendingCount }} 篇待向量化或失败</span>
      </div>
      <div class="actions">
        <el-button v-if="canManage" :loading="syncing" @click="handleSync">同步向量化</el-button>
        <el-button v-if="canManage" type="primary" @click="openCreate">新增文档</el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="filtered" class="flat-table" style="width: 100%">
      <el-table-column label="文档" min-width="250">
        <template #default="{ row }">
          <div class="cell-main">{{ row.title }}</div>
          <div class="cell-sub">{{ row.source || '未标注来源' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="104">
        <template #default="{ row }">
          <el-tag size="small" :type="statusTagType(row.status)">
            {{ row.statusText || (row.status === 1 ? '已就绪' : '待向量化') }}
          </el-tag>
          <div v-if="row.status === 2 && row.errorMsg" class="cell-sub err">
            {{ row.errorMsg }}
          </div>
        </template>
      </el-table-column>
      <el-table-column label="分块" width="74">
        <template #default="{ row }">{{ row.chunkCount }} 块</template>
      </el-table-column>
      <el-table-column label="字数" width="80">
        <template #default="{ row }">{{ row.contentLength }}</template>
      </el-table-column>
      <el-table-column label="创建时间" width="132">
        <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="188" align="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openChunks(row)">分块</el-button>
          <template v-if="canManage">
            <el-button link type="primary" @click="resetDoc(row)">重新向量化</el-button>
            <el-button link type="danger" @click="removeDoc(row)">删除</el-button>
          </template>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">
          暂无文档。{{ canManage ? '点击「新增文档」粘贴制度原文。' : '' }}
        </div>
      </template>
    </el-table>

    <el-dialog v-model="dialog" title="新增知识库文档" width="720px" destroy-on-close>
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="标题">
              <el-input v-model="form.title" placeholder="如 员工离职管理制度" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="来源（可选）">
              <el-input v-model="form.source" placeholder="如 员工离职管理制度.md" />
            </el-form-item>
          </el-col>
          <el-col :span="24">
            <el-form-item label="正文（Markdown，用 # / ## 分章节，切分时会保留标题）">
              <el-input
                v-model="form.content"
                type="textarea"
                :rows="14"
                class="mono-input"
                placeholder="# 员工离职管理制度&#10;&#10;## 离职率计算口径&#10;离职率 = 当期离职人数 ÷ 期初在职人数 × 100%。"
              />
            </el-form-item>
          </el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveDoc">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer" :title="currentDoc?.title || '分块预览'" size="620px">
      <div v-loading="chunksLoading" class="chunk-list">
        <div v-if="!chunks.length && !chunksLoading" class="cell-sub">
          该文档还没有分块，先点击「同步向量化」。
        </div>
        <div v-for="c in chunks" :key="c.id" class="chunk-item">
          <div class="chunk-head">
            <span class="chunk-index">#{{ c.chunkIndex }}</span>
            <span class="chunk-heading">{{ c.heading || '（无标题）' }}</span>
            <span class="cell-sub">{{ c.dim }} 维</span>
          </div>
          <pre class="chunk-text">{{ c.text }}</pre>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 12px;
  margin-bottom: 14px;
}

.stat-card {
  background: #fff;
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 14px 16px;
}

.stat-label {
  font-size: 11.5px;
  color: var(--tp-sub);
}

.stat-value {
  font-size: 24px;
  font-weight: 650;
  margin-top: 6px;
  letter-spacing: -0.03em;
}

.unit {
  font-size: 11px;
  font-weight: 400;
  color: var(--tp-sub);
  margin-left: 4px;
}

.notice {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  background: #fff8ec;
  border: 1px solid #f2dcb6;
  border-radius: 8px;
  padding: 9px 14px;
  margin-bottom: 12px;
}

.notice-ok {
  background: #f4f9ff;
  border-color: #d7e6f8;
}

.notice-text {
  font-size: 12px;
  color: var(--tp-sub);
  line-height: 1.5;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-bottom: 14px;
}

.filters,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}

.cell-main {
  font-size: 13px;
  font-weight: 500;
  line-height: 1.4;
}

.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.4;
  margin-top: 2px;
}

.cell-sub.err {
  color: #c45656;
  word-break: break-all;
}

.mono {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.mono-input :deep(textarea) {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 12px;
}

.chunk-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.chunk-item {
  border: 1px solid var(--tp-line);
  border-radius: 8px;
  padding: 10px 12px;
}

.chunk-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}

.chunk-index {
  font-family: 'JetBrains Mono', Consolas, monospace;
  font-size: 11.5px;
  color: var(--tp-primary);
  background: var(--tp-primary-soft);
  border-radius: 4px;
  padding: 1px 6px;
}

.chunk-heading {
  font-size: 12.5px;
  font-weight: 600;
  flex: 1;
}

.chunk-text {
  margin: 0;
  font-size: 12px;
  line-height: 1.65;
  color: #333;
  white-space: pre-wrap;
  word-break: break-word;
  background: #f7f9fc;
  border-radius: 6px;
  padding: 8px 10px;
  max-height: 240px;
  overflow: auto;
}
</style>
