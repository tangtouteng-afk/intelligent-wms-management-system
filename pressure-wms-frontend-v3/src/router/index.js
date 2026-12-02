import { createRouter, createWebHashHistory } from 'vue-router'
import Layout from '@/layout/Layout.vue'

export const constantRoutes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/LoginView.vue'),
    meta: { title: '登录', hidden: true }
  },
  {
    path: '/404',
    name: 'NotFound',
    component: () => import('@/views/error/NotFoundView.vue'),
    meta: { title: '页面不存在', hidden: true }
  },
  {
    path: '/',
    component: Layout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/DashboardView.vue'),
        meta: { title: '工作台', icon: 'Odometer' }
      },
      {
        path: 'profile',
        name: 'Profile',
        component: () => import('@/views/profile/ProfileView.vue'),
        meta: { title: '个人中心', hidden: true }
      },
      {
        path: 'face',
        name: 'FaceManage',
        component: () => import('@/views/face/FaceManageView.vue'),
        meta: { title: '人脸管理', hidden: true }
      }
    ]
  }
]

// 动态业务路由（按权限过滤后动态注册）
export const asyncRoutes = [
  {
    path: '/rag',
    component: Layout,
    redirect: '/rag/knowledge',
    name: 'RagModule',
    meta: { title: '智能知识库', icon: 'Cpu' },
    children: [
      {
        path: 'knowledge',
        name: 'RagKnowledge',
        component: () => import('@/views/rag/KnowledgeView.vue'),
        meta: { title: '私有知识库', icon: 'Document' }
      },
      {
        path: 'chat',
        name: 'RagChat',
        component: () => import('@/views/rag/ChatView.vue'),
        meta: { title: '智能问答', icon: 'ChatDotRound' }
      },
      {
        path: 'graph',
        name: 'RagGraph',
        component: () => import('@/views/rag/GraphView.vue'),
        meta: { title: '知识图谱', icon: 'Share' }
      },
      {
        path: 'workflow',
        name: 'RagWorkflow',
        component: () => import('@/views/rag/WorkflowView.vue'),
        meta: { title: '工作流编排', icon: 'Connection' }
      }
    ]
  },
  {
    path: '/basic-data',
    component: Layout,
    redirect: '/basic-data/user',
    name: 'BasicData',
    meta: { title: '基础数据', icon: 'Grid' },
    children: [
      {
        path: 'user',
        name: 'UserManage',
        component: () => import('@/views/basic-data/UserView.vue'),
        meta: { title: '用户管理', icon: 'User', permission: 'basic:user:list' }
      },
      {
        path: 'material',
        name: 'MaterialManage',
        component: () => import('@/views/basic-data/MaterialView.vue'),
        meta: { title: '物料管理', icon: 'Box', permission: 'basic:material:list' }
      },
      {
        path: 'warehouse',
        name: 'WarehouseManage',
        component: () => import('@/views/basic-data/WarehouseView.vue'),
        meta: { title: '仓库结构', icon: 'OfficeBuilding', permission: 'basic:warehouse:list' }
      }
    ]
  },
  {
    path: '/purchase',
    component: Layout,
    redirect: '/purchase/supplier',
    name: 'PurchaseModule',
    meta: { title: '采购入库', icon: 'ShoppingCart' },
    children: [
      {
        path: 'supplier',
        name: 'SupplierManage',
        component: () => import('@/views/purchase/SupplierView.vue'),
        meta: { title: '供应商管理', icon: 'Van', permission: 'purchase:supplier:list' }
      },
      {
        path: 'purchase-order',
        name: 'PurchaseOrderManage',
        component: () => import('@/views/purchase/PurchaseOrderView.vue'),
        meta: { title: '采购订单', icon: 'Tickets', permission: 'purchase:order:list' }
      },
      {
        path: 'inbound',
        name: 'InboundManage',
        component: () => import('@/views/purchase/InboundView.vue'),
        meta: { title: '入库管理', icon: 'Download', permission: 'purchase:inbound:list' }
      }
    ]
  },
  {
    path: '/inventory',
    component: Layout,
    redirect: '/inventory/stock-query',
    name: 'InventoryModule',
    meta: { title: '库存领料', icon: 'Files' },
    children: [
      {
        path: 'stock-query',
        name: 'StockQuery',
        component: () => import('@/views/inventory/StockQueryView.vue'),
        meta: { title: '库存查询', icon: 'Search', permission: 'inventory:stock:query' }
      },
      {
        path: 'count',
        name: 'InventoryCount',
        component: () => import('@/views/inventory/CountView.vue'),
        meta: { title: '库存盘点', icon: 'Tickets', permission: 'inventory:stock:query' }
      },
      {
        path: 'pick-application',
        name: 'PickApplication',
        component: () => import('@/views/inventory/PickApplicationView.vue'),
        meta: { title: '领料申请', icon: 'EditPen', permission: 'inventory:pick:list' }
      },
      {
        path: 'traceability',
        name: 'Traceability',
        component: () => import('@/views/inventory/TraceabilityView.vue'),
        meta: { title: '追溯管理', icon: 'Guide', permission: 'inventory:trace:query' }
      }
    ]
  },
  {
    path: '/outbound',
    component: Layout,
    redirect: '/outbound/outbound',
    name: 'OutboundModule',
    meta: { title: '出库成品', icon: 'Promotion' },
    children: [
      {
        path: 'outbound',
        name: 'OutboundManage',
        component: () => import('@/views/outbound/OutboundView.vue'),
        meta: { title: '出库管理', icon: 'Upload', permission: 'outbound:manage:list' }
      },
      {
        path: 'finished-product',
        name: 'FinishedProduct',
        component: () => import('@/views/outbound/FinishedProductView.vue'),
        meta: { title: '成品管理', icon: 'Goods', permission: 'outbound:product:list' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'Fallback404',
    redirect: '/404',
    meta: { hidden: true }
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  scrollBehavior: () => ({ top: 0 }),
  routes: constantRoutes
})

export default router
