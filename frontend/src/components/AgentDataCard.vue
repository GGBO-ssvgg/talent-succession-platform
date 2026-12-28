<script setup lang="ts">
import { computed, ref } from 'vue'
import { fetchEmployeeView, type AgentEmployeeRow, type AgentView } from '@/api/agent'

const props = defineProps<{ view: AgentView }>()

const rows = ref<AgentEmployeeRow[]>([])
const total = ref(props.view.total)
const page = ref(1)
const loading = ref(false)
const error = ref('')

const pageSize = computed(() => props.view.pageSize || 20)
const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize.value)))

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await fetchEmployeeView(props.view, page.value)
    rows.value = data.records || []
    total.value = data.total
  } catch (e) {
    error.value = (e as Error).message || '明细加载失败'
  } finally {
    loading.value = false
  }
}

load()
</script>

<template>
  <div class="data-card">
    <div class="dc-head">
      <span class="dc-title">{{ view.title }}</span>
      <span class="dc-total">共 {{ total }} 人</span>
    </div>

    <div v-if="error" class="dc-tip">{{ error }}</div>
    <div v-else-if="loading && !rows.length" class="dc-tip">正在加载明细…</div>
    <div v-else-if="!rows.length" class="dc-tip">没有符合条件的数据</div>

    <table v-else class="dc-table">
      <thead>
        <tr>
          <th class="w-name">姓名</th>
          <th class="w-dept">部门</th>
          <th class="w-pos">岗位</th>
          <th class="w-num">年龄</th>
          <th class="w-num">工龄</th>
          <th class="w-perf">最近绩效</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="r in rows" :key="r.id">
          <td class="w-name">
            <span class="name">{{ r.name }}</span>
            <span class="sub">{{ r.employeeNo }}</span>
          </td>
          <td class="w-dept" :title="r.deptName">{{ r.deptName || '—' }}</td>
          <td class="w-pos" :title="r.positionName">{{ r.positionName || '—' }}</td>
          <td class="w-num">{{ r.age ?? '—' }}</td>
          <td class="w-num">{{ r.workYears ?? '—' }}</td>
          <td class="w-perf">
            <span v-if="r.latestPerf">{{ r.latestPerf.rating }} {{ r.latestPerf.score }}</span>
            <span v-else>—</span>
          </td>
        </tr>
      </tbody>
    </table>

    <div v-if="pages > 1" class="dc-foot">
      <button class="dc-btn" :disabled="page <= 1 || loading" @click="page--; load()">上一页</button>
      <span class="dc-page">{{ page }} / {{ pages }}</span>
      <button class="dc-btn" :disabled="page >= pages || loading" @click="page++; load()">下一页</button>
    </div>
  </div>
</template>

<style scoped>
.data-card {
  margin-top: 8px;
  width: 100%;
  max-width: 520px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  overflow: hidden;
}

.dc-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  border-bottom: 1px solid #f1f5f9;
  background: #f8fafc;
}

.dc-title {
  font-size: 12px;
  font-weight: 600;
  color: #1f2937;
}

.dc-total {
  font-size: 11px;
  color: #64748b;
}

.dc-tip {
  padding: 14px 10px;
  font-size: 12px;
  color: #94a3b8;
  text-align: center;
}

.dc-table {
  width: 100%;
  border-collapse: collapse;
  table-layout: fixed;
  font-size: 12px;
}

.dc-table th {
  padding: 6px 8px;
  text-align: left;
  font-weight: 500;
  color: #64748b;
  background: #fff;
  border-bottom: 1px solid #f1f5f9;
  white-space: nowrap;
}

.dc-table td {
  padding: 6px 8px;
  color: #334155;
  border-bottom: 1px solid #f8fafc;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dc-table tbody tr:last-child td {
  border-bottom: none;
}

.w-name { width: 24%; }
.w-dept { width: 22%; }
.w-pos { width: 24%; }
.w-num { width: 9%; }
.w-perf { width: 12%; }

.name {
  display: block;
  color: #1f2937;
}

.sub {
  display: block;
  font-size: 10px;
  color: #94a3b8;
}

.dc-foot {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  padding: 8px 10px;
  border-top: 1px solid #f1f5f9;
}

.dc-btn {
  padding: 2px 8px;
  font-size: 11px;
  color: #475569;
  background: #fff;
  border: 1px solid #e2e8f0;
  border-radius: 4px;
  cursor: pointer;
}

.dc-btn:disabled {
  color: #cbd5e1;
  cursor: not-allowed;
}

.dc-page {
  font-size: 11px;
  color: #64748b;
}
</style>
