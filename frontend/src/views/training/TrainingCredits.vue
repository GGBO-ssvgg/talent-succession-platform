<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useEmployeePicker } from '@/composables/useEmployeePicker'
import {
  createCertification,
  grantCertification,
  listCertifications,
  listCreditSummaries,
  listCredits,
  listEmployeeCerts,
  updateCertification,
  type CertificationForm,
  type CertificationVO,
  type CreditRecordVO,
  type CreditSummaryVO,
  type EmployeeCertVO,
} from '@/api/trainingS2'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const loading = ref(false)
const tab = ref('certs')
const certifications = ref<CertificationVO[]>([])
const employeeCerts = ref<EmployeeCertVO[]>([])
const certTotal = ref(0)
const creditSummaries = ref<CreditSummaryVO[]>([])
const year = ref(new Date().getFullYear())
const { employees, employeeLoading, searchEmployees } = useEmployeePicker()
const canManage = computed(() => auth.can('cert:manage'))

const certQuery = reactive({
  pageNo: 1,
  pageSize: 10,
  keyword: '',
  certType: '',
  status: null as number | null,
})

const certTypeMap: Record<string, string> = { PRO: '专业', LANG: '语言', LEADERSHIP: '领导力' }
const certStatusMap: Record<number, { label: string; type: 'success' | 'info' | 'danger' }> = {
  1: { label: '有效', type: 'success' },
  2: { label: '已过期', type: 'danger' },
  3: { label: '待审核', type: 'info' },
}

const stats = computed(() => [
  { label: '认证项目', value: certifications.value.length, unit: '项' },
  { label: '持证员工', value: employeeCerts.value.length, unit: '人' },
  { label: '本页有效证书', value: employeeCerts.value.filter((e) => e.status === 1).length, unit: '张' },
  { label: '人均学分', value: creditSummaries.value.length ? (creditSummaries.value.reduce((s, c) => s + c.totalCredit, 0) / creditSummaries.value.length).toFixed(1) : 0, unit: '分' },
])

async function fetchCertifications() {
  certifications.value = await listCertifications()
}

async function fetchEmployeeCerts() {
  const res = await listEmployeeCerts({
    pageNo: certQuery.pageNo,
    pageSize: certQuery.pageSize,
    keyword: certQuery.keyword || undefined,
    certType: certQuery.certType || undefined,
    status: certQuery.status,
  })
  employeeCerts.value = res.records
  certTotal.value = res.total
}

async function fetchSummaries() {
  creditSummaries.value = await listCreditSummaries(year.value)
}

async function fetchAll() {
  loading.value = true
  try {
    await Promise.all([fetchCertifications(), fetchEmployeeCerts(), fetchSummaries()])
  } finally {
    loading.value = false
  }
}

function search() {
  certQuery.pageNo = 1
  fetchEmployeeCerts()
}

// ---------- 认证项目 ----------
const certVisible = ref(false)
const certForm = reactive<CertificationForm & { id: number | null }>({
  id: null,
  certCode: '',
  certName: '',
  certType: 'PRO',
  issuer: '',
  level: '',
  credit: 8,
  validMonths: 36,
  description: '',
  status: 1,
})

function openCert(row?: CertificationVO) {
  Object.assign(certForm, {
    id: row?.id ?? null,
    certCode: row?.certCode ?? '',
    certName: row?.certName ?? '',
    certType: row?.certType ?? 'PRO',
    issuer: row?.issuer ?? '',
    level: row?.level ?? '',
    credit: row?.credit ?? 8,
    validMonths: row?.validMonths ?? 36,
    description: row?.description ?? '',
    status: row?.status ?? 1,
  })
  certVisible.value = true
}

async function saveCertForm() {
  if (!certForm.certCode || !certForm.certName) {
    ElMessage.warning('请填写认证编码与名称')
    return
  }
  const payload: CertificationForm = {
    certCode: certForm.certCode,
    certName: certForm.certName,
    certType: certForm.certType,
    issuer: certForm.issuer,
    level: certForm.level,
    credit: certForm.credit,
    validMonths: certForm.validMonths,
    description: certForm.description,
    status: certForm.status,
  }
  if (certForm.id) await updateCertification(certForm.id, payload)
  else await createCertification(payload)
  ElMessage.success('认证项目已保存')
  certVisible.value = false
  await fetchCertifications()
}

// ---------- 授予认证 ----------
const grantVisible = ref(false)
const grantForm = reactive({
  employeeId: 0,
  certificationId: 0,
  certNo: '',
  issueDate: '',
  expireDate: '',
  remark: '',
})

function openGrant() {
  Object.assign(grantForm, {
    employeeId: 0,
    certificationId: certifications.value[0]?.id ?? 0,
    certNo: '',
    issueDate: '',
    expireDate: '',
    remark: '',
  })
  grantVisible.value = true
  searchEmployees('')
}

async function saveGrant() {
  if (!grantForm.employeeId || !grantForm.certificationId) {
    ElMessage.warning('请选择员工与认证项目')
    return
  }
  await grantCertification({
    employeeId: grantForm.employeeId,
    certificationId: grantForm.certificationId,
    certNo: grantForm.certNo || undefined,
    issueDate: grantForm.issueDate || undefined,
    expireDate: grantForm.expireDate || undefined,
    remark: grantForm.remark,
  })
  ElMessage.success('认证已登记，并自动写入学分')
  grantVisible.value = false
  await fetchAll()
}

// ---------- 学分明细 ----------
const recordVisible = ref(false)
const records = ref<CreditRecordVO[]>([])
const currentSummary = ref<CreditSummaryVO | null>(null)
const recordLoading = ref(false)

async function openRecords(row: CreditSummaryVO) {
  currentSummary.value = row
  recordVisible.value = true
  recordLoading.value = true
  try {
    const res = await listCredits({ employeeId: row.employeeId, year: year.value, pageNo: 1, pageSize: 100 })
    records.value = res.records
  } finally {
    recordLoading.value = false
  }
}

onMounted(fetchAll)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">Certification & Credit</div>
    <h2 class="page-title">认证与学分</h2>
    <p class="page-sub">认证项目、员工证书有效期、课程/认证学分账户；授予认证时自动写入学分流水。</p>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="toolbar">
      <el-tabs v-model="tab" class="tab-block" style="margin-bottom: 0">
        <el-tab-pane label="认证项目" name="certs" />
        <el-tab-pane label="员工认证" name="employee" />
        <el-tab-pane label="学分账户" name="summary" />
      </el-tabs>
      <div class="actions">
        <el-button v-if="canManage && tab === 'certs'" type="primary" @click="openCert()">新建认证</el-button>
        <el-button v-if="canManage && tab === 'employee'" type="primary" @click="openGrant">授予认证</el-button>
      </div>
    </div>

    <div v-if="tab === 'certs'">
      <el-table :data="certifications" class="flat-table" style="width: 100%">
        <el-table-column label="认证项目" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.certName }}</div>
            <div class="cell-sub">{{ row.certCode }} · {{ certTypeMap[row.certType] || row.certType }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="issuer" label="颁发机构" width="130" />
        <el-table-column prop="level" label="等级" width="90" />
        <el-table-column label="学分" width="80">
          <template #default="{ row }">{{ row.credit }}</template>
        </el-table-column>
        <el-table-column label="有效期" width="100">
          <template #default="{ row }">{{ row.validMonths === 0 ? '长期' : `${row.validMonths} 个月` }}</template>
        </el-table-column>
        <el-table-column label="持证人数" width="90">
          <template #default="{ row }">{{ row.holderCount }}</template>
        </el-table-column>
        <el-table-column v-if="canManage" label="操作" width="80" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openCert(row)">编辑</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <div v-else-if="tab === 'employee'">
      <div class="toolbar">
        <div class="filters">
          <el-input v-model="certQuery.keyword" placeholder="证书名称" clearable style="width: 180px" @keyup.enter="search" />
          <el-select v-model="certQuery.certType" placeholder="全部类型" clearable style="width: 120px" @change="search">
            <el-option v-for="(label, key) in certTypeMap" :key="key" :label="label" :value="key" />
          </el-select>
          <el-select v-model="certQuery.status" placeholder="全部状态" clearable style="width: 120px" @change="search">
            <el-option v-for="(s, k) in certStatusMap" :key="k" :label="s.label" :value="Number(k)" />
          </el-select>
          <el-button type="primary" @click="search">查询</el-button>
        </div>
      </div>
      <el-table :data="employeeCerts" class="flat-table" style="width: 100%">
        <el-table-column label="员工" min-width="150">
          <template #default="{ row }">
            <div class="cell-main">{{ row.employeeName }}</div>
            <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
          </template>
        </el-table-column>
        <el-table-column label="证书" min-width="200">
          <template #default="{ row }">
            <div class="cell-main">{{ row.certName }}</div>
            <div class="cell-sub">{{ row.certNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="90">
          <template #default="{ row }">{{ certTypeMap[row.certType] || row.certType }}</template>
        </el-table-column>
        <el-table-column label="有效期" width="180">
          <template #default="{ row }">{{ row.issueDate }} ~ {{ row.expireDate || '长期' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag size="small" :type="certStatusMap[row.status]?.type || 'info'">
              {{ certStatusMap[row.status]?.label || '未知' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="学分" width="80">
          <template #default="{ row }">{{ row.creditEarned }}</template>
        </el-table-column>
        <template #empty>
          <div style="padding: 32px 0; color: var(--tp-sub)">暂无员工认证</div>
        </template>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="certQuery.pageNo"
          v-model:page-size="certQuery.pageSize"
          :total="certTotal"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          background
          @size-change="search"
          @current-change="fetchEmployeeCerts"
        />
      </div>
    </div>

    <div v-else>
      <div class="toolbar">
        <div class="filters">
          <span class="tool-label">学年度</span>
          <el-select v-model="year" style="width: 120px" @change="fetchSummaries">
            <el-option v-for="y in [2024, 2025, 2026, 2027]" :key="y" :label="`${y} 年`" :value="y" />
          </el-select>
        </div>
      </div>
      <el-table :data="creditSummaries" class="flat-table" style="width: 100%">
        <el-table-column label="员工" min-width="150">
          <template #default="{ row }">
            <div class="cell-main">{{ row.employeeName }}</div>
            <div class="cell-sub">{{ row.employeeNo }} · {{ row.deptName }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="courseCredit" label="课程学分" width="100" />
        <el-table-column prop="certCredit" label="认证学分" width="100" />
        <el-table-column prop="mentorCredit" label="带教学分" width="100" />
        <el-table-column label="总学分" width="100">
          <template #default="{ row }"><b>{{ row.totalCredit }}</b></template>
        </el-table-column>
        <el-table-column prop="recordCount" label="流水条数" width="100" />
        <el-table-column label="操作" width="90" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openRecords(row)">明细</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <div style="padding: 32px 0; color: var(--tp-sub)">该年度暂无学分记录</div>
        </template>
      </el-table>
    </div>

    <el-dialog v-model="certVisible" :title="certForm.id ? '编辑认证项目' : '新建认证项目'" width="600px">
      <el-form label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="认证编码"><el-input v-model="certForm.certCode" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="认证名称"><el-input v-model="certForm.certName" /></el-form-item></el-col>
          <el-col :span="8">
            <el-form-item label="类型">
              <el-select v-model="certForm.certType" style="width: 100%">
                <el-option label="专业" value="PRO" />
                <el-option label="语言" value="LANG" />
                <el-option label="领导力" value="LEADERSHIP" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8"><el-form-item label="颁发机构"><el-input v-model="certForm.issuer" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="等级"><el-input v-model="certForm.level" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="学分"><el-input-number v-model="certForm.credit" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8"><el-form-item label="有效期（月，0 长期）"><el-input-number v-model="certForm.validMonths" :min="0" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="8">
            <el-form-item label="状态">
              <el-select v-model="certForm.status" style="width: 100%">
                <el-option label="启用" :value="1" />
                <el-option label="停用" :value="0" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="24"><el-form-item label="说明"><el-input v-model="certForm.description" type="textarea" :rows="2" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="certVisible = false">取消</el-button>
        <el-button type="primary" @click="saveCertForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="grantVisible" title="授予认证" width="520px">
      <el-form label-position="top">
        <el-form-item label="员工">
          <el-select v-model="grantForm.employeeId" filterable remote :remote-method="searchEmployees" :loading="employeeLoading" placeholder="输入姓名搜索" style="width: 100%">
            <el-option v-for="e in employees" :key="e.id" :label="`${e.name}（${e.employeeNo}）`" :value="e.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="认证项目">
          <el-select v-model="grantForm.certificationId" style="width: 100%">
            <el-option v-for="c in certifications" :key="c.id" :label="c.certName" :value="c.id" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="证书编号（可空自动生成）"><el-input v-model="grantForm.certNo" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="取得日期"><el-date-picker v-model="grantForm.issueDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="到期日期（可空按有效期计算）"><el-date-picker v-model="grantForm.expireDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="备注"><el-input v-model="grantForm.remark" /></el-form-item></el-col>
        </el-row>
      </el-form>
      <template #footer>
        <el-button @click="grantVisible = false">取消</el-button>
        <el-button type="primary" @click="saveGrant">授予</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="recordVisible" :title="`学分明细 · ${currentSummary?.employeeName || ''}`" width="720px">
      <el-table v-loading="recordLoading" :data="records" class="flat-table" style="width: 100%" max-height="420">
        <el-table-column label="来源" width="100">
          <template #default="{ row }">{{ row.sourceType }}</template>
        </el-table-column>
        <el-table-column prop="credit" label="学分" width="80" />
        <el-table-column prop="reason" label="事由" min-width="260" />
        <el-table-column prop="recordDate" label="记录日期" width="110" />
      </el-table>
      <template #footer>
        <el-button @click="recordVisible = false">关闭</el-button>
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
.tool-label {
  font-size: 12px;
  color: var(--tp-sub);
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
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 16px;
}
</style>
