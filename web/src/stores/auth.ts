import { defineStore } from 'pinia'
import { request } from '@/api/http'

interface LoginResult {
  token: string
  userId: number
  name: string
  role: string
}

export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: localStorage.getItem('token') ?? '',
    name: localStorage.getItem('name') ?? '',
    role: localStorage.getItem('role') ?? ''
  }),
  getters: {
    loggedIn: (state) => Boolean(state.token),
    // 演示项目约定：讲师与管理员都能进管理端
    isAdmin: (state) => state.role === 'TEACHER' || state.role === 'ADMIN'
  },
  actions: {
    async login(phone: string, password: string) {
      const result = await request<LoginResult>('/us/auth/login', {
        method: 'POST',
        body: JSON.stringify({ phone, password })
      })
      this.token = result.token
      this.name = result.name
      this.role = result.role
      localStorage.setItem('token', result.token)
      localStorage.setItem('name', result.name)
      localStorage.setItem('role', result.role)
    },
    logout() {
      this.token = ''
      this.name = ''
      this.role = ''
      localStorage.removeItem('token')
      localStorage.removeItem('name')
      localStorage.removeItem('role')
    },
    /** 登录信息里没有角色时（旧会话）回查一次，刷新后管理端入口才能稳定显示。 */
    async ensureRole() {
      if (this.role || !this.token) {
        return
      }
      try {
        const me = await request<{ name: string; role: string }>('/us/users/me')
        this.role = me.role
        this.name = me.name
        localStorage.setItem('role', me.role)
        localStorage.setItem('name', me.name)
      } catch {
        // Token 失效交给路由守卫处理，这里不打断页面渲染
      }
    }
  }
})