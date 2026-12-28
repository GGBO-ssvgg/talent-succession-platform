import { defineStore } from 'pinia'
import { api } from '@/api/http'

export interface UserProfile {
  id: number
  username: string
  realName: string
  employeeId: number | null
  deptId: number
  dataScope: number
  roles: string[]
  permissions: string[]
}

interface LoginResponse {
  tokenName: string
  tokenValue: string
  user: UserProfile
}

const TOKEN_KEY = 'satoken'

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    user: null as UserProfile | null,
  }),
  getters: {
    isLogin: (s) => Boolean(s.token),
    scopeLabel: (s) => {
      const map: Record<number, string> = { 1: '全部数据', 2: '本部门数据', 3: '仅本人数据' }
      return s.user ? map[s.user.dataScope] || '未知范围' : ''
    },
    can: (s) => (perm: string) => Boolean(s.user?.permissions?.includes(perm)),
    canAny: (s) => (perms: string[]) =>
      perms.length === 0 || perms.some((p) => s.user?.permissions?.includes(p)),
  },
  actions: {
    async login(username: string, password: string) {
      const res = await api.post<LoginResponse>('/auth/login', { username, password })
      this.token = res.tokenValue
      this.user = res.user
      localStorage.setItem(TOKEN_KEY, res.tokenValue)
      return res.user
    },
    async fetchMe() {
      this.user = await api.get<UserProfile>('/auth/me')
      return this.user
    },
    async logout() {
      try {
        await api.post('/auth/logout')
      } finally {
        this.token = ''
        this.user = null
        localStorage.removeItem(TOKEN_KEY)
      }
    },
  },
})
