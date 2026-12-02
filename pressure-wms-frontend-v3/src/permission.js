import NProgress from 'nprogress'
import 'nprogress/nprogress.css'
import router, { asyncRoutes } from '@/router'
import { useUserStore } from '@/stores/user'
import { filterRoutesByPermission } from '@/utils/permissionFilter'

NProgress.configure({ showSpinner: false })

const whiteList = ['/login']

export { filterRoutesByPermission }

router.beforeEach(async (to, from, next) => {
  NProgress.start()
  const userStore = useUserStore()

  if (userStore.token) {
    if (to.path === '/login') {
      next({ path: '/' })
      NProgress.done()
      return
    }
    if (!userStore.routesLoaded) {
      try {
        await userStore.fetchUserInfo()
        const accessRoutes = filterRoutesByPermission(asyncRoutes, userStore)
        userStore.registerDynamicRoutes(accessRoutes, router)
        next({ ...to, replace: true })
      } catch (_) {
        userStore.resetState()
        next(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
        NProgress.done()
      }
      return
    }
    next()
  } else {
    if (whiteList.includes(to.path)) {
      next()
    } else {
      next(`/login?redirect=${encodeURIComponent(to.fullPath)}`)
      NProgress.done()
    }
  }
})

router.afterEach(() => {
  NProgress.done()
})
