import { api } from './http'

export interface MetricVO {
  id: number
  metricCode: string
  metricName: string
  metricGroup: string
  unit: string
  formulaDesc: string
  sourceTables: string
  scopeType: number
  sortNo: number
  enabled: number
  latestValue: number | null
  latestPeriod: string | null
  latestCalcTime: string | null
  snapshotCount: number
  lineageCount: number
}

export interface MetricForm {
  metricCode: string
  metricName: string
  metricGroup: string
  unit?: string
  formulaDesc?: string
  sourceTables?: string
  scopeType: number
  sortNo: number
  enabled: number
}

export interface MetricSummary {
  total: number
  enabled: number
  withSnapshot: number
  lineageCount: number
  lastCalcTime: string | null
}

export interface MetricSnapshotVO {
  id: number
  period: string
  deptId: number
  metricValue: number
  calcTime: string
  sourceDesc: string
}

export interface MetricLineageVO {
  id: number
  seqNo: number
  sourceTable: string
  sourceField: string
  transformDesc: string
}

export interface MetricLineageItem {
  seqNo?: number
  sourceTable: string
  sourceField?: string
  transformDesc?: string
}

export const listMetrics = (params?: { keyword?: string; group?: string }) =>
  api.get<MetricVO[]>('/analytics/metrics', params as Record<string, unknown> | undefined)

export const getMetricSummary = () => api.get<MetricSummary>('/analytics/metrics/summary')

export const createMetric = (data: MetricForm) => api.post<number>('/analytics/metrics', data)

export const updateMetric = (id: number, data: MetricForm) =>
  api.put<number>(`/analytics/metrics/${id}`, data)

export const listMetricSnapshots = (id: number) =>
  api.get<MetricSnapshotVO[]>(`/analytics/metrics/${id}/snapshots`)

export const calculateMetricSnapshot = (id: number, period: string) =>
  api.post<MetricSnapshotVO>(`/analytics/metrics/${id}/snapshots`, { period })

export const listMetricLineage = (id: number) =>
  api.get<MetricLineageVO[]>(`/analytics/metrics/${id}/lineage`)

export const saveMetricLineage = (id: number, items: MetricLineageItem[]) =>
  api.put<void>(`/analytics/metrics/${id}/lineage`, { items })
