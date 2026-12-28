import axios, { type AxiosInstance, type AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'

// 扩展 axios 请求配置：silent 用于抑制全局错误提示（辅助/可选接口）
declare module 'axios' {
  export interface AxiosRequestConfig {
    silent?: boolean
  }
}

export interface R<T = unknown> {
  code: number
  msg: string
  data: T
  traceId?: string
}

const http: AxiosInstance = axios.create({
  baseURL: '/api/v1',
  timeout: 30000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('satoken')
  if (token) {
    config.headers.satoken = token
  }
  return config
})

// 约定：拦截器把 { code, msg, data } 拆包成 data，调用方只拿业务数据
// 请求 config 支持 silent: true 来抑制全局错误 toast（用于辅助/可选接口）
http.interceptors.response.use(
  ((resp: AxiosResponse) => {
    const body = resp.data as R
    const silent = (resp.config as any)?.silent
    if (body.code === 0) return body.data
    if (body.code === 1401) {
      localStorage.removeItem('satoken')
      ElMessage.error('登录已过期，请重新登录')
      if (!location.pathname.startsWith('/login')) {
        location.href = '/login'
      }
      return Promise.reject(body)
    }
    if (!silent) ElMessage.error(body.msg || '请求失败')
    return Promise.reject(body)
  }) as unknown as (r: AxiosResponse) => AxiosResponse,
  (err) => {
    const silent = (err.config as any)?.silent
    if (!silent) {
      const msg = err.response?.data?.msg || err.message || '网络异常'
      ElMessage.error(msg)
    }
    return Promise.reject(err)
  },
)

export const api = {
  get: <T>(url: string, params?: Record<string, unknown>, opts?: { silent?: boolean }) =>
    http.get<unknown, T>(url, { params, ...opts }),
  post: <T>(url: string, data?: unknown, opts?: { silent?: boolean }) =>
    http.post<unknown, T>(url, data, opts),
  put: <T>(url: string, data?: unknown, opts?: { silent?: boolean }) =>
    http.put<unknown, T>(url, data, opts),
  del: <T>(url: string, params?: Record<string, unknown>, opts?: { silent?: boolean }) =>
    http.delete<unknown, T>(url, { params, ...opts }),
}

// 文件下载走独立实例：不经过"拆包"拦截器，直接拿 Blob
const fileClient = axios.create({ baseURL: '/api/v1', timeout: 60000 })
fileClient.interceptors.request.use((config) => {
  const token = localStorage.getItem('satoken')
  if (token) {
    config.headers.satoken = token
  }
  return config
})

export async function download(
  url: string,
  params?: Record<string, unknown>,
  fallbackName = 'download.xlsx',
  onProgress?: (percent: number) => void,
) {
  const resp = await fileClient.get<Blob>(url, {
    params,
    responseType: 'blob',
    onDownloadProgress: (event) => {
      if (onProgress && event.total) {
        onProgress(Math.min(100, Math.round((event.loaded * 100) / event.total)))
      }
    },
  })
  const disposition = (resp.headers['content-disposition'] as string) || ''
  const matched = /filename\*=utf-8''([^;]+)/i.exec(disposition)
  const name = matched ? decodeURIComponent(matched[1]) : fallbackName

  const blob = new Blob([resp.data as BlobPart])
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = name
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  URL.revokeObjectURL(link.href)
}

export default http
