<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { downloadTemplate, importEmployees, type ImportResult } from '@/api/archive'
import {
  listImportBatches,
  listImportRows,
  type ImportBatchVO,
  type ImportRowVO,
} from '@/api/archiveS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const rows = ref<ImportBatchVO[]>([])
const total = ref(0)
const query = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  bizType: '',
  status: null as number | null,
})

const statusMap: Record<number, { label: string; type: 'info' | 'success' | 'warning' | 'danger' }> = {
  0: { label: '处理中', type: 'info' },
  1: { label: '全部成功', type: 'success' },
  2: { label: '部分失败', type: 'warning' },
  3: { label: '导入失败', type: 'danger' },
}

const bizMap: Record<string, string> = {
  EMPLOYEE: '员工档案',
  CERTIFICATE: '员工证书',
  PERFORMANCE: '绩效数据',
}

const canImport = computed(() => auth.can('employee:import'))

const stats = computed(() => {
  const failed = rows.value.reduce((s, r) => s + (r.failedRows || 0), 0)
  const success = rows.value.reduce((s, r) => s + (r.successRows || 0), 0)
  const partial = rows.value.filter((r) => r.status === 2 || r.status === 3).length
  return [
    { label: '导入批次', value: total.value, unit: '批' },
    { label: '本页成功行', value: success, unit: '行' },
    { label: '本页失败行', value: failed, unit: '行', danger: failed > 0 },
    { label: '异常批次', value: partial, unit: '批', danger: partial > 0 },
  ]
})

async function fetchData() {
  loading.value = true
  try {
    const res = await listImportBatches({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword || undefined,
      bizType: query.bizType || undefined,
      status: query.status,
    })
    rows.value = res.records
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function search() {
  query.pageNo = 1
  fetchData()
}

function resetQuery() {
  query.keyword = ''
  query.bizType = ''
  query.status = null
  query.pageNo = 1
  fetchData()
}

// ---------- 上传 ----------
const uploadVisible = ref(false)
const uploading = ref(false)
const uploadResult = ref<ImportResult | null>(null)

function openUpload() {
  uploadResult.value = null
  uploadVisible.value = true
}

async function doUpload(options: UploadRequestOptions) {
  uploading.value = true
  try {
    uploadResult.value = await importEmployees(options.file as File)
    ElMessage.success(`导入完成：成功 ${uploadResult.value.success} 行，失败 ${uploadResult.value.failed} 行`)
    await fetchData()
  } finally {
    uploading.value = false
  }
}

// ---------- 失败行 ----------
const rowVisible = ref(false)
const failedRows = ref<ImportRowVO[]>([])
const currentBatch = ref<ImportBatchVO | null>(null)

async function openRows(batch: ImportBatchVO) {
  currentBatch.value = batch
  failedRows.value = await listImportRows(batch.id)
  rowVisible.value = true
}

onMounted(fetchData)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Import Center</div>
    <h2 class="page-title">导入导出中心</h2>
    <p class="page-sub">每次 Excel 导入自动留痕：批次号、成功/失败行数、失败原因可逐行追溯。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div :class="['stat-value', { danger: s.danger }]">
          {{ s.value }}<span class="unit">{{ s.unit }}</span>
        </div>
      </div>
    </div>

    <div class="toolbar">
      <div class="filters">
        <el-input
          v-model="query.keyword"
          placeholder="批次号 / 文件名"
          clearable
          style="width: 190px"
          @keyup.enter="search"
        />
        <el-select v-model="query.bizType" placeholder="全部业务" clearable style="width: 130px">
          <el-option v-for="(label, key) in bizMap" :key="key" :label="label" :value="key" />
        </el-select>
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 130px">
          <el-option v-for="(s, k) in statusMap" :key="k" :label="s.label" :value="Number(k)" />
        </el-select>
        <el-button type="primary" @click="search">查询</el-button>
        <el-button @click="resetQuery">重置</el-button>
      </div>
      <div class="actions">
        <el-button @click="downloadTemplate">下载模板</el-button>
        <el-button v-if="canImport" type="primary" @click="openUpload">上传员工档案</el-button>
      </div>
    </div>

    <el-table :data="rows" class="flat-table" style="width: 100%">
      <el-table-column label="批次 / 文件" min-width="230">
        <template #default="{ row }">
          <div class="cell-main">{{ row.batchNo }}</div>
          <div class="cell-sub">{{ row.fileName || '—' }}</div>
        </template>
      </el-table-column>
      <el-table-column label="业务" width="100">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ bizMap[row.bizType] || row.bizType }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="总行数 / 成功 / 失败" width="180">
        <template #default="{ row }">
          {{ row.totalRows }} / {{ row.successRows }} /
          <span :class="{ 'danger-text': row.failedRows > 0 }">{{ row.failedRows }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="110">
        <template #default="{ row }">
          <el-tag size="small" :type="statusMap[row.status]?.type || 'info'">
            {{ statusMap[row.status]?.label || '未知' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作人" width="110">
        <template #default="{ row }">{{ row.operatorName || '—' }}</template>
      </el-table-column>
      <el-table-column prop="createTime" label="导入时间" width="160" />
      <el-table-column label="操作" width="110" align="right">
        <template #default="{ row }">
          <el-button v-if="row.failedRows > 0" link type="danger" @click="openRows(row)">
            失败行 {{ row.failedRows }}
          </el-button>
          <span v-else class="cell-sub">无失败行</span>
        </template>
      </el-table-column>
      <template #empty>
        <div style="padding: 32px 0; color: var(--tp-sub)">暂无导入批次</div>
      </template>
    </el-table>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        background
        @size-change="search"
        @current-change="fetchData"
      />
    </div>

    <el-dialog v-model="uploadVisible" title="上传员工档案" width="560px">
      <el-upload
        drag
        :http-request="doUpload"
        :show-file-list="false"
        :disabled="uploading"
        accept=".xlsx,.xls"
      >
        <div class="upload-inner">
          <div class="upload-title">{{ uploading ? '正在导入…' : '将 Excel 拖到这里，或点击选择文件' }}</div>
          <div class="cell-sub">仅支持 xlsx 格式，导入结果自动写入批次与失败行</div>
        </div>
      </el-upload>
      <div v-if="uploadResult" class="upload-result">
        <div class="result-line">
          共 {{ uploadResult.total }} 行，成功 <b>{{ uploadResult.success }}</b> 行，失败
          <b :class="{ 'danger-text': uploadResult.failed > 0 }">{{ uploadResult.failed }}</b> 行
        </div>
        <div v-if="uploadResult.errors.length" class="error-list">
          <div v-for="e in uploadResult.errors.slice(0, 6)" :key="e.row" class="error-row">
            第 {{ e.row }} 行：{{ e.message }}
          </div>
        </div>
      </div>
      <template #footer>
        <el-button @click="uploadVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="rowVisible"
      :title="`失败行明细 · ${currentBatch?.batchNo || ''}`"
      width="760px"
    >
      <el-table :data="failedRows" class="flat-table" style="width: 100%" max-height="420">
        <el-table-column prop="rowNo" label="Excel 行号" width="100" />
        <el-table-column label="员工" width="160">
          <template #default="{ row }">
            <div class="cell-main">{{ row.employeeName || '—' }}</div>
            <div class="cell-sub">{{ row.employeeNo || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="errorMsg" label="失败原因" min-width="280" />
        <el-table-column prop="rawData" label="原始数据" min-width="200" />
      </el-table>
      <template #footer>
        <el-button @click="rowVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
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

.danger-text {
  color: #dc2626;
  font-weight: 600;
}

.upload-inner {
  padding: 18px 0;
}

.upload-title {
  font-size: 13px;
  font-weight: 500;
  margin-bottom: 6px;
}

.upload-result {
  margin-top: 14px;
  padding: 10px 12px;
  border-radius: 8px;
  background: #f8fafc;
}

.result-line {
  font-size: 13px;
}

.error-list {
  margin-top: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.error-row {
  font-size: 12px;
  color: #dc2626;
}

.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
