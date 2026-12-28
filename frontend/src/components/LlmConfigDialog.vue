<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  activateLlmConfig,
  createLlmConfig,
  deleteLlmConfig,
  listLlmConfigs,
  testLlmConnection,
  updateLlmConfig,
  type LlmConfigForm,
  type LlmConfigVO,
} from '@/api/llmConfig'
import AppIcon from './AppIcon.vue'

const visible = defineModel<boolean>({ default: false })

const list = ref<LlmConfigVO[]>([])
const loading = ref(false)
const saving = ref(false)
const testing = ref(false)
const testResult = ref<{ ok: boolean; msg: string } | null>(null)

const empty = (): LlmConfigForm => ({
  providerName: '',
  baseUrl: 'https://api.deepseek.com/v1',
  apiKey: '',
  modelName: 'deepseek-flash',
  modelHeavy: '',
  timeoutSec: 30,
  isActive: 0,
  remark: '',
})

const form = reactive<LlmConfigForm>(empty())
const editing = computed(() => form.id != null)

/** 切换到某个已保存方案 */
function pick(row: LlmConfigVO) {
  form.id = row.id
  form.providerName = row.providerName
  form.baseUrl = row.baseUrl
  form.apiKey = ''
  form.modelName = row.modelName
  form.modelHeavy = row.modelHeavy || ''
  form.timeoutSec = row.timeoutSec || 30
  form.isActive = row.isActive
  form.remark = row.remark || ''
  testResult.value = null
}

function reset() {
  Object.assign(form, empty())
  testResult.value = null
}

async function load() {
  loading.value = true
  try {
    list.value = await listLlmConfigs()
    if (!editing.value) {
      const active = list.value.find((r) => r.isActive === 1)
      if (active) pick(active)
    }
  } catch (e) {
    ElMessage.error(`加载方案失败：${(e as Error).message}`)
  } finally {
    loading.value = false
  }
}

watch(visible, (v) => {
  if (v) {
    reset()
    load()
  }
})

async function onTest() {
  if (!form.baseUrl || !form.modelName) {
    testResult.value = { ok: false, msg: '请先填写接口地址与模型名称' }
    return
  }
  testing.value = true
  testResult.value = null
  try {
    const r = await testLlmConnection({ ...form })
    testResult.value = {
      ok: r.success,
      msg: r.success ? `连接正常 · ${r.latencyMs}ms` : r.message,
    }
  } catch (e) {
    testResult.value = { ok: false, msg: (e as Error).message }
  } finally {
    testing.value = false
  }
}

async function onSave() {
  if (!form.providerName || !form.baseUrl || !form.modelName) {
    ElMessage.warning('方案名、接口地址、模型名称为必填项')
    return
  }
  if (!editing.value && !form.apiKey) {
    ElMessage.warning('新方案必须填写 API Key')
    return
  }
  saving.value = true
  try {
    if (editing.value) await updateLlmConfig(form.id as number, { ...form })
    else await createLlmConfig({ ...form })
    ElMessage.success('已保存，Agent 下次对话立即生效')
    await load()
    const active = list.value.find((r) => r.isActive === 1)
    if (active) pick(active)
  } catch (e) {
    ElMessage.error(`保存失败：${(e as Error).message}`)
  } finally {
    saving.value = false
  }
}

async function onActivate(row: LlmConfigVO) {
  try {
    await activateLlmConfig(row.id)
    ElMessage.success(`已切换到「${row.providerName}」`)
    await load()
    pick(list.value.find((r) => r.isActive === 1) || row)
  } catch (e) {
    ElMessage.error(`切换失败：${(e as Error).message}`)
  }
}

async function onDelete(row: LlmConfigVO) {
  try {
    await ElMessageBox.confirm(`确认删除方案「${row.providerName}」？`, '删除确认', {
      type: 'warning',
    })
  } catch {
    return
  }
  try {
    await deleteLlmConfig(row.id)
    ElMessage.success('已删除')
    if (form.id === row.id) reset()
    await load()
  } catch (e) {
    ElMessage.error(`删除失败：${(e as Error).message}`)
  }
}
</script>

<template>
  <el-dialog v-model="visible" width="740px" top="8vh" class="llm-dialog" :show-close="false">
    <template #header>
      <div class="d-head">
        <span class="d-ico"><AppIcon name="cpu" :size="18" /></span>
        <div class="d-t">
          <div class="d-title">大模型配置</div>
          <div class="d-sub">可保存多套接入方案，切换后助手立即生效</div>
        </div>
        <button class="d-close" @click="visible = false">
          <AppIcon name="close" :size="16" />
        </button>
      </div>
    </template>

    <div class="wrap">
      <!-- 左：已保存方案 -->
      <div class="side">
        <div class="side-head">
          <span class="side-title">已保存方案</span>
          <button class="side-add" @click="reset">
            <AppIcon name="plus" :size="13" />
            新建
          </button>
        </div>
        <el-scrollbar v-loading="loading" class="side-body">
          <div
            v-for="row in list"
            :key="row.id"
            :class="['item', { on: form.id === row.id }]"
            @click="pick(row)"
          >
            <div class="item-top">
              <span class="name">{{ row.providerName }}</span>
              <span v-if="row.isActive === 1" class="badge">使用中</span>
            </div>
            <div class="meta">
              <span class="m-model">{{ row.modelName }}</span>
              <span class="m-url">{{ row.baseUrl }}</span>
            </div>
            <div class="ops">
              <button
                v-if="row.isActive !== 1"
                class="op"
                @click.stop="onActivate(row)"
              >
                <AppIcon name="check" :size="12" />
                设为当前
              </button>
              <button class="op danger" @click.stop="onDelete(row)">
                <AppIcon name="trash" :size="12" />
                删除
              </button>
            </div>
          </div>
          <el-empty v-if="!loading && !list.length" description="暂无方案" :image-size="60" />
        </el-scrollbar>
      </div>

      <!-- 右：表单 -->
      <div class="form">
        <div class="form-title">
          {{ form.id ? '编辑方案' : '新建方案' }}
        </div>
        <el-form label-position="top" class="f-form">
          <el-form-item label="方案名" required>
            <el-input v-model="form.providerName" placeholder="如 DeepSeek / 通义千问 / 本地 Ollama" />
          </el-form-item>
          <el-form-item label="接口地址" required>
            <el-input v-model="form.baseUrl" placeholder="https://api.deepseek.com/v1" />
          </el-form-item>
          <el-form-item label="API Key" :required="!editing">
            <el-input
              v-model="form.apiKey"
              type="password"
              show-password
              :placeholder="editing ? '留空表示沿用已保存密钥' : 'sk-...'"
            />
          </el-form-item>
          <el-form-item label="模型名称" required>
            <el-input v-model="form.modelName" placeholder="deepseek-chat" />
          </el-form-item>
          <el-form-item label="复杂模型">
            <el-input v-model="form.modelHeavy" placeholder="留空则与模型名称相同" />
          </el-form-item>
          <el-form-item label="超时(秒)">
            <el-input-number
              v-model="form.timeoutSec"
              :min="5"
              :max="300"
              :step="5"
              :controls="false"
              style="width: 120px"
            />
          </el-form-item>
          <el-form-item label="设为当前">
            <div class="switch-row">
              <el-switch v-model="form.isActive" :active-value="1" :inactive-value="0" />
              <span class="hint">同一时间只有一个方案生效</span>
            </div>
          </el-form-item>
          <el-form-item label="备注">
            <el-input v-model="form.remark" placeholder="选填" />
          </el-form-item>

          <el-form-item label-width="0">
            <div class="acts">
              <el-button :loading="testing" @click="onTest">
                <AppIcon name="plug" :size="13" />
                <span class="btn-txt">测试连接</span>
              </el-button>
              <el-button type="primary" :loading="saving" @click="onSave">
                <AppIcon name="check" :size="13" />
                <span class="btn-txt">保存</span>
              </el-button>
              <span v-if="testResult" :class="['test', testResult.ok ? 'ok' : 'bad']">
                {{ testResult.msg }}
              </span>
            </div>
          </el-form-item>
        </el-form>
        <div class="tip">
          <AppIcon name="alert" :size="13" />
          <span>保存后助手下次对话立即使用该方案，无需重启服务。密钥仅保存在本机数据库，列表中只显示脱敏值。</span>
        </div>
      </div>
    </div>
  </el-dialog>
</template>

<style scoped>
/* ---------- 弹窗外壳留白 ---------- */
:deep(.llm-dialog) {
  border-radius: 12px;
  padding: 0;
  overflow: hidden;
}

:deep(.llm-dialog .el-dialog__header) {
  padding: 16px 22px 14px;
  margin: 0;
  border-bottom: 1px solid #f0f2f5;
}

:deep(.llm-dialog .el-dialog__body) {
  padding: 18px 22px 20px;
}

/* ---------- 自定义头部 ---------- */
.d-head {
  display: flex;
  align-items: center;
  gap: 11px;
}

.d-ico {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  background: #f2f6fc;
  color: #2b8bf5;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.d-t {
  flex: 1;
  min-width: 0;
}

.d-title {
  font-size: 13.5px;
  font-weight: 600;
  color: #1f2329;
  line-height: 1.35;
}

.d-sub {
  font-size: 11px;
  color: #9198a1;
  margin-top: 1px;
  letter-spacing: 0.1px;
}

.d-close {
  width: 26px;
  height: 26px;
  border: none;
  border-radius: 6px;
  background: transparent;
  color: #8f959e;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  transition: background 0.14s ease, color 0.14s ease;
}

.d-close:hover {
  background: #f2f5f9;
  color: #1f2329;
}

/* ---------- 两栏 ---------- */
.wrap {
  display: flex;
  gap: 26px;
  min-height: 430px;
}

.side {
  width: 236px;
  flex-shrink: 0;
  border-right: 1px solid #f0f2f5;
  padding-right: 22px;
  display: flex;
  flex-direction: column;
}

.side-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 12px;
  border-bottom: 1px solid #f0f2f5;
}

.side-title {
  font-size: 11.5px;
  font-weight: 600;
  color: #5c6470;
  letter-spacing: 0.2px;
}

.side-add {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 7px;
  border: none;
  border-radius: 5px;
  background: transparent;
  color: #2b8bf5;
  font-size: 11.5px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.14s ease;
}

.side-add:hover {
  background: #f2f6fc;
}

.side-body {
  flex: 1;
  max-height: 400px;
  padding-right: 2px;
}

.item {
  padding: 9px 10px;
  border-radius: 7px;
  cursor: pointer;
  margin-top: 8px;
  border: 1px solid transparent;
  transition: background 0.14s ease, border-color 0.14s ease;
}

.item:hover {
  background: #f7f8fa;
}

.item.on {
  background: #f2f7fe;
  border-color: #c5ddf9;
}

.item-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
}

.name {
  font-size: 12.5px;
  font-weight: 600;
  color: #1f2329;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.badge {
  flex-shrink: 0;
  padding: 1px 6px;
  border-radius: 4px;
  background: #e6f7ed;
  color: #1a9c5b;
  font-size: 10.5px;
  font-weight: 500;
}

.meta {
  margin-top: 4px;
  overflow: hidden;
}

.m-model {
  display: inline-block;
  padding: 1px 5px;
  border-radius: 3px;
  background: #f2f5f9;
  color: #4e5969;
  font-size: 10.5px;
  font-family: Consolas, Monaco, monospace;
}

.m-url {
  display: block;
  margin-top: 3px;
  font-size: 11px;
  color: #9198a1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ops {
  margin-top: 7px;
  padding-top: 6px;
  border-top: 1px dashed #e8eaed;
  display: flex;
  gap: 4px;
}

.op {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 7px;
  border: none;
  border-radius: 4px;
  background: transparent;
  color: #5c6470;
  font-size: 11.5px;
  font-family: inherit;
  cursor: pointer;
  transition: background 0.14s ease, color 0.14s ease;
}

.op:hover {
  background: #eef1f5;
  color: #1f2329;
}

.op.danger:hover {
  background: #fef0ef;
  color: #d1453b;
}

/* ---------- 表单 ---------- */
.form {
  flex: 1;
  min-width: 0;
  padding-left: 2px;
}

.form-title {
  font-size: 13px;
  font-weight: 600;
  color: #1f2329;
  margin-bottom: 14px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f0f2f5;
}

/* 表单整体压缩：字号与控件高度约为原来的 2/3 */
:deep(.f-form .el-form-item) {
  margin-bottom: 13px;
}

:deep(.f-form .el-form-item__label) {
  padding-bottom: 4px;
  font-size: 11px;
  font-weight: 500;
  color: #5c6470;
  line-height: 1.4;
}

:deep(.f-form .el-input__wrapper) {
  border-radius: 6px;
  padding: 0 9px;
  min-height: 26px;
  box-shadow: 0 0 0 1px #e5e8ec inset;
}

:deep(.f-form .el-input__wrapper:hover) {
  box-shadow: 0 0 0 1px #c9d3de inset;
}

:deep(.f-form .el-input__wrapper.is-focus) {
  box-shadow: 0 0 0 1px #2b8bf5 inset;
}

:deep(.f-form .el-input__inner) {
  font-size: 11.5px;
  line-height: 24px;
}

:deep(.f-form .el-input__inner::placeholder) {
  color: #b6bbc2;
  font-size: 11px;
}

:deep(.f-form .el-input-number) {
  width: 96px;
}

:deep(.f-form .el-input-number .el-input__wrapper) {
  padding: 0 6px;
}

:deep(.f-form .el-input-number .el-input__inner) {
  text-align: left;
}

/* 开关同步缩小 */
:deep(.f-form .el-switch) {
  --el-switch-on-color: #2b8bf5;
  --el-switch-off-color: #c9cdd4;
  height: 18px;
}

:deep(.f-form .el-switch__core) {
  min-width: 34px;
  height: 18px;
  border-radius: 9px;
}

:deep(.f-form .el-switch__action) {
  width: 14px;
  height: 14px;
  margin: 2px;
}

.switch-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.hint {
  font-size: 11px;
  color: #9198a1;
}

.acts {
  display: flex;
  align-items: center;
  gap: 8px;
  padding-top: 2px;
}

.acts :deep(.el-button) {
  height: 27px;
  padding: 0 13px;
  border-radius: 6px;
  font-size: 12px;
  font-weight: 500;
}

.acts :deep(.el-button > span) {
  display: inline-flex;
  align-items: center;
}

.btn-txt {
  margin-left: 4px;
}

.test {
  font-size: 11.5px;
}

.test.ok {
  color: #17a34a;
}

.test.bad {
  color: #dc2626;
}

.tip {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  margin-top: 2px;
  padding: 9px 11px;
  border-radius: 6px;
  background: #f7f9fc;
  color: #7c8698;
  font-size: 11px;
  line-height: 1.7;
}

.tip :deep(svg) {
  margin-top: 2px;
  color: #9aa4b2;
}
</style>
