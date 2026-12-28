<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getSystemMonitor, type MonitorVO } from '@/api/analyticsS2'

const loading = ref(false)
const data = ref<MonitorVO | null>(null)
const lastRefresh = ref('')

const stats = computed(() => {
  const d = data.value
  const up = d?.services.filter((s) => s.status === 'UP').length ?? 0
  return [
    { label: '服务健康', value: `${up}/${d?.services.length ?? 0}`, unit: 'UP' },
    { label: '员工档案', value: d?.counts.employees ?? 0, unit: '人' },
    { label: '流失预警', value: d?.counts.warnings ?? 0, unit: '条' },
    { label: 'Agent 会话', value: d?.counts.agentSessions ?? 0, unit: '个' },
    { label: '工具调用', value: d?.counts.toolCalls ?? 0, unit: '次' },
    { label: '报表实例', value: d?.counts.reportInstances ?? 0, unit: '份' },
  ]
})

async function load() {
  loading.value = true
  try {
    data.value = await getSystemMonitor()
    lastRefresh.value = new Date().toLocaleString()
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-eyebrow">System Monitor</div>
    <h2 class="page-title">系统监控</h2>
    <p class="page-sub">三端健康、数据规模、Agent 调用质量与最近审计；用于答辩前巡检与故障定位。</p>

    <div class="toolbar">
      <span class="cell-sub">刷新时间：{{ lastRefresh }}</span>
      <el-button type="primary" @click="load">刷新监控</el-button>
    </div>

    <div class="stat-grid">
      <div v-for="s in stats" :key="s.label" class="stat-card">
        <div class="stat-label">{{ s.label }}</div>
        <div class="stat-value">{{ s.value }}<span class="unit">{{ s.unit }}</span></div>
      </div>
    </div>

    <div class="service-grid">
      <div v-for="s in data?.services || []" :key="s.name" :class="['service-card', { down: s.status === 'DOWN' }]">
        <div class="service-head">
          <span class="service-name">{{ s.name }}</span>
          <el-tag size="small" :type="s.status === 'UP' ? 'success' : 'danger'">{{ s.status }}</el-tag>
        </div>
        <div class="service-detail">{{ s.detail }}</div>
        <div class="service-latency">响应 {{ s.latencyMs }} ms</div>
      </div>
    </div>

    <div class="split">
      <div class="panel">
        <div class="panel-head">Agent 调用质量</div>
        <div v-if="data" class="agent-stats">
          <div class="agent-kpi"><span>总调用</span><b>{{ data.agentStats.totalCalls }}</b></div>
          <div class="agent-kpi"><span>成功率</span><b>{{ data.agentStats.successRate }}%</b></div>
          <div class="agent-kpi"><span>平均耗时</span><b>{{ data.agentStats.avgCostMs }} ms</b></div>
        </div>
        <div class="top-tools">
          <div v-for="t in data?.agentStats.topTools || []" :key="t.tool" class="tool-row">
            <span class="tool-name">{{ t.tool }}</span>
            <div class="tool-bar"><i :style="{ width: `${Math.min(100, t.count * 12)}%` }" /></div>
            <span class="tool-count">{{ t.count }}</span>
          </div>
        </div>
      </div>
      <div class="panel">
        <div class="panel-head">最近登录</div>
        <el-table :data="data?.recentLogins || []" class="flat-table" style="width: 100%" max-height="260">
          <el-table-column prop="username" label="账号" width="110" />
          <el-table-column label="结果" width="80">
            <template #default="{ row }">
              <el-tag size="small" :type="row.success === 1 ? 'success' : 'danger'">
                {{ row.success === 1 ? '成功' : '失败' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ip" label="IP" width="130" />
          <el-table-column prop="loginTime" label="时间" min-width="150" />
        </el-table>
      </div>
    </div>

    <div class="section-head">
      <div class="section-title">最近操作审计</div>
      <span class="cell-sub">最近 10 条</span>
    </div>
    <el-table :data="data?.recentOperations || []" class="flat-table" style="width: 100%">
      <el-table-column prop="userName" label="操作人" width="120" />
      <el-table-column prop="module" label="模块" width="100" />
      <el-table-column prop="operation" label="动作" width="100" />
      <el-table-column prop="targetType" label="对象" width="120" />
      <el-table-column label="结果" width="80">
        <template #default="{ row }">
          <el-tag size="small" :type="row.result === 'OK' ? 'success' : 'danger'">{{ row.result }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="costMs" label="耗时(ms)" width="100" />
      <el-table-column prop="createTime" label="时间" min-width="160" />
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无操作日志</div>
      </template>
    </el-table>

    <div class="section-head">
      <div class="section-title">最近报表</div>
      <span class="cell-sub">最近 8 份</span>
    </div>
    <el-table :data="data?.recentReports || []" class="flat-table" style="width: 100%">
      <el-table-column prop="templateName" label="报表" min-width="200" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag size="small" :type="row.status === 1 ? 'success' : row.status === 2 ? 'danger' : 'info'">
            {{ row.status === 1 ? '成功' : row.status === 2 ? '失败' : '生成中' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="costMs" label="耗时(ms)" width="100" />
      <el-table-column prop="generateTime" label="生成时间" width="180" />
      <template #empty>
        <div style="padding: 24px 0; color: var(--tp-sub)">暂无报表记录</div>
      </template>
    </el-table>
  </div>
</template>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}
.service-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 14px;
  margin: 18px 0;
}
.service-card {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  padding: 12px 14px;
  background: #fff;
}
.service-card.down {
  background: #fef2f2;
  border-color: #fecaca;
}
.service-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}
.service-name {
  font-size: 13px;
  font-weight: 600;
}
.service-detail {
  font-size: 11.5px;
  color: var(--tp-sub);
  line-height: 1.5;
  min-height: 34px;
}
.service-latency {
  font-size: 11px;
  color: var(--tp-sub);
  margin-top: 6px;
}
.split {
  display: grid;
  grid-template-columns: 1.2fr 1fr;
  gap: 16px;
  margin-bottom: 6px;
}
.panel {
  border: 1px solid var(--tp-border);
  border-radius: 10px;
  background: #fff;
  overflow: hidden;
}
.panel-head {
  padding: 10px 14px;
  font-size: 13px;
  font-weight: 600;
  border-bottom: 1px solid var(--tp-border);
}
.agent-stats {
  display: flex;
  gap: 20px;
  padding: 12px 14px 4px;
}
.agent-kpi {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 11.5px;
  color: var(--tp-sub);
}
.agent-kpi b {
  font-size: 18px;
  color: var(--tp-text);
}
.top-tools {
  padding: 8px 14px 14px;
}
.tool-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
}
.tool-name {
  width: 150px;
  font-size: 11.5px;
  color: var(--tp-sub);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.tool-bar {
  flex: 1;
  height: 8px;
  background: #eef2f7;
  border-radius: 4px;
  overflow: hidden;
}
.tool-bar i {
  display: block;
  height: 100%;
  background: #3b6ef5;
}
.tool-count {
  width: 40px;
  text-align: right;
  font-size: 11.5px;
}
.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin: 20px 0 8px;
}
.section-title {
  font-size: 13px;
  font-weight: 600;
}
.cell-sub {
  font-size: 11.5px;
  color: var(--tp-sub);
}
</style>
