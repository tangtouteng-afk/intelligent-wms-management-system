import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { useUserStore } from '@/stores/user'

const service = axios.create({
  baseURL: '/api',
  timeout: 30000,
  withCredentials: true
})

let isHandlingUnauthorized = false

function handleUnauthorized(msg) {
  if (isHandlingUnauthorized) return
  isHandlingUnauthorized = true
  const userStore = useUserStore()
  const currentPath = router.currentRoute.value?.path
  if (currentPath !== '/login') {
    ElMessage.warning(msg || '登录状态已过期，请重新登录')
  }
  userStore.resetState()
  if (currentPath !== '/login') {
    router.replace({
      path: '/login',
      query: { redirect: router.currentRoute.value?.fullPath || '/' }
    })
  }
  setTimeout(() => {
    isHandlingUnauthorized = false
  }, 1000)
}

service.interceptors.request.use(
  config => {
    const userStore = useUserStore()
    if (userStore.token && !config.headers['X-Token']) {
      config.headers['X-Token'] = userStore.token
    }
    return config
  },
  error => Promise.reject(error)
)

service.interceptors.response.use(
  response => {
    const res = response.data
    const cfg = response.config || {}
    if (res && typeof res.code !== 'undefined' && res.code !== 200) {
      if (res.code === 401 && !cfg.silent) {
        handleUnauthorized(res.message)
      } else if (!cfg.silent) {
        ElMessage.error(res.message || '操作失败，请检查输入项')
      }
      return Promise.reject({ response: { status: res.code, data: res }, message: res.message || 'Request failed' })
    }
    return res
  },
  error => {
    const cfg = error?.config || {}
    const status = error?.response?.status
    if (status === 401 && !cfg.silent) {
      handleUnauthorized(error?.response?.data?.message)
      return Promise.reject(error)
    }
    if (!cfg.silent && !axios.isCancel(error)) {
      if (!error.response) {
        ElMessage.error('网络连接失败，请检查后端服务状态')
      } else {
        ElMessage.error(error.response.data?.message || `请求失败 (${status})`)
      }
    }
    return Promise.reject(error)
  }
)

export default service
