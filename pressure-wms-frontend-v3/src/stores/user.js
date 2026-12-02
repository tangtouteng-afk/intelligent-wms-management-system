import { defineStore } from 'pinia'
import { loginApi, getUserInfoApi, logoutApi } from '@/api/auth'

const TOKEN_KEY = 'wms_v3_token'

export const useUserStore = defineStore('user', {
  state: () => ({
    token: localStorage.getItem(TOKEN_KEY) || '',
    userId: null,
    username: '',
    realName: '',
    roles: [],
    permissions: [],
    routesLoaded: false,
    menuRoutes: [],
    routeRemovers: []
  }),

  actions: {
    registerDynamicRoutes(accessRoutes, router) {
      this.clearDynamicRoutes()
      const removers = []
      for (const route of accessRoutes) {
        const remove = router.addRoute(route)
        if (typeof remove === 'function') {
          removers.push(remove)
        }
      }
      this.routeRemovers = removers
      this.menuRoutes = accessRoutes.filter(r => !r.meta?.hidden)
      this.routesLoaded = true
    },

    clearDynamicRoutes() {
      for (const remove of this.routeRemovers) {
        try {
          remove()
        } catch (_) {
          // ignore already removed route
        }
      }
      this.routeRemovers = []
      this.menuRoutes = []
      this.routesLoaded = false
    },
    async login(credentials) {
      const res = await loginApi(credentials)
      const data = res.data || {}
      this.token = data.token || ''
      this.userId = data.userId ?? null
      this.username = data.username || credentials.username
      this.realName = data.realName || this.username
      if (this.token) {
        localStorage.setItem(TOKEN_KEY, this.token)
      }
      return data
    },

    async fetchUserInfo() {
      const res = await getUserInfoApi()
      const data = res.data || {}
      this.userId = data.userId ?? this.userId
      this.username = data.username || this.username
      this.realName = data.realName || data.username || ''
      this.roles = Array.isArray(data.roles) ? data.roles : []
      this.permissions = Array.isArray(data.permissions) ? data.permissions : []
      return data
    },

    async logout() {
      try {
        await logoutApi()
      } catch (_) {
        // 即使会话过期也保证清理本地状态
      } finally {
        this.resetState()
      }
    },

    resetState() {
      this.clearDynamicRoutes()
      this.token = ''
      this.userId = null
      this.username = ''
      this.realName = ''
      this.roles = []
      this.permissions = []
      localStorage.removeItem(TOKEN_KEY)
    },

    hasPermission(perm) {
      if (!perm) return true
      if (this.roles.includes('admin')) return true
      if (Array.isArray(perm)) {
        return perm.some(p => this.permissions.includes(p))
      }
      return this.permissions.includes(perm)
    }
  }
})
