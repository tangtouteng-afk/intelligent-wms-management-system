import { createApp } from 'vue'
import { createPinia } from 'pinia'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import {
  Box,
  ChatDotRound,
  Connection,
  Cpu,
  Document,
  Download,
  EditPen,
  Expand,
  Files,
  Fold,
  Goods,
  Grid,
  Guide,
  Odometer,
  OfficeBuilding,
  Promotion,
  Search,
  Share,
  ShoppingCart,
  Tickets,
  Upload,
  User,
  Van
} from '@element-plus/icons-vue'

import App from './App.vue'
import router from './router'
import './permission'
import './styles/index.scss'
import { useUserStore } from './stores/user'

const app = createApp(App)
const pinia = createPinia()

app.use(pinia)
app.use(router)

const usedIcons = {
  Box,
  ChatDotRound,
  Connection,
  Cpu,
  Document,
  Download,
  EditPen,
  Expand,
  Files,
  Fold,
  Goods,
  Grid,
  Guide,
  Odometer,
  OfficeBuilding,
  Promotion,
  Search,
  Share,
  ShoppingCart,
  Tickets,
  Upload,
  User,
  Van
}

for (const [key, component] of Object.entries(usedIcons)) {
  app.component(key, component)
}

// 统一按钮级权限指令 v-permission="'basic:material:create'"
function applyPermission(el, binding) {
  const userStore = useUserStore(pinia)
  if (!userStore.hasPermission(binding.value)) {
    el.parentNode && el.parentNode.removeChild(el)
  }
}

app.directive('permission', {
  mounted: applyPermission,
  updated: applyPermission
})

app.config.globalProperties.$hasPerm = perm => useUserStore(pinia).hasPermission(perm)

app.mount('#app')
