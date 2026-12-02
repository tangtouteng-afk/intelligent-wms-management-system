<template>
  <div class="dashboard-wrap">
    <!-- 顶部个人欢迎卡片 -->
    <div class="welcome-banner">
      <div class="welcome-left">
        <div class="greeting-box">
          <span class="greeting-text">{{ greetingTip }}，</span>
          <span class="username-text">{{ userStore.realName || userStore.username || '用户' }}</span>
        </div>
        <div class="welcome-sub">欢迎回到压力仪表仓储管理系统，祝您今天工作顺利。</div>
        <div class="welcome-pills">
          <span class="pill">👤 账号：<strong>{{ userStore.username || '-' }}</strong></span>
          <span class="pill">🛡️ 角色：<strong>{{ roleText }}</strong></span>
          <span class="pill">🕒 登录时间：<strong>{{ pageOpenTime }}</strong></span>
          <span class="pill">🌤️ <strong>本地仓区 · 适宜作业 22°C</strong></span>
        </div>
      </div>
      <div class="welcome-right">
        <div class="badge-title">WMS</div>
        <div class="badge-sub">全链路仓储管理 · 实时在线</div>
      </div>
    </div>

    <!-- 4 张业务统计卡片 -->
    <el-row :gutter="16" class="summary-row">
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card stat-purchase">
          <div class="stat-icon">📋</div>
          <div class="stat-number">{{ stats.totalOrders }}</div>
          <div class="stat-label">采购订单</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card stat-inbound">
          <div class="stat-icon">📥</div>
          <div class="stat-number">{{ stats.totalInbounds }}</div>
          <div class="stat-label">入库单</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card stat-outbound">
          <div class="stat-icon">📤</div>
          <div class="stat-number">{{ stats.totalOutbounds }}</div>
          <div class="stat-label">出库单</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="6">
        <el-card shadow="hover" class="stat-card stat-material">
          <div class="stat-icon">📦</div>
          <div class="stat-number">{{ stats.totalMaterials }}</div>
          <div class="stat-label">物料种类</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 快捷入口 -->
    <el-card shadow="hover" class="quick-card">
      <template #header><span>🚀 快捷入口</span></template>
      <div class="quick-grid">
        <el-button v-permission="'purchase:inbound:create'" class="quick-btn" @click="router.push('/purchase/inbound')">
          <span class="quick-icon" style="background: #e3f3f1; color: #116d65;">📦</span>
          <span>入库管理</span>
        </el-button>
        <el-button v-permission="'outbound:manage:create'" class="quick-btn" @click="router.push('/outbound/outbound')">
          <span class="quick-icon" style="background: #e8f5ee; color: #246247;">📤</span>
          <span>出库管理</span>
        </el-button>
        <el-button v-permission="'inventory:pick:list'" class="quick-btn" @click="router.push('/inventory/pick-application')">
          <span class="quick-icon" style="background: #fff3e3; color: #795015;">📋</span>
          <span>领料申请</span>
        </el-button>
        <el-button v-permission="'purchase:order:list'" class="quick-btn" @click="router.push('/purchase/purchase-order')">
          <span class="quick-icon" style="background: #fceced; color: #9a303a;">📄</span>
          <span>采购订单</span>
        </el-button>
        <el-button class="quick-btn" @click="router.push('/inventory/stock-query')">
          <span class="quick-icon" style="background: #e9eff6; color: #405973;">🔍</span>
          <span>库存查询</span>
        </el-button>
        <el-button class="quick-btn" @click="router.push('/rag/chat')">
          <span class="quick-icon" style="background: #eef2ff; color: #3730a3;">🤖</span>
          <span>智能问答</span>
        </el-button>
      </div>
    </el-card>

    <!-- 待办事项 -->
    <el-card shadow="hover" class="todo-card">
      <template #header>
        <div class="todo-head">
          <span>📌 待办事项</span>
          <el-tag :type="todoTotal > 0 ? 'warning' : 'success'" size="small">
            {{ todoTotal > 0 ? `共 ${todoTotal} 项待处理` : '暂无待办' }}
          </el-tag>
        </div>
      </template>
      <div v-if="todoList.length === 0" class="todo-empty">🎉 暂无待办，继续保持！</div>
      <div v-else class="todo-list">
        <div v-for="item in todoList" :key="item.path" class="todo-item" @click="router.push(item.path)">
          <el-tag :type="item.type" size="small">{{ item.badge }}</el-tag>
          <span class="todo-text">{{ item.text }}</span>
          <span class="todo-count">{{ item.count }} 项 →</span>
        </div>
      </div>
    </el-card>

    <!-- 双图表区域 -->
    <el-row :gutter="16" class="chart-row">
      <el-col :xs="24" :md="14">
        <el-card shadow="hover">
          <template #header><span>📈 近 7 天入库趋势</span></template>
          <div ref="inboundChartRef" class="chart-box" />
        </el-card>
      </el-col>
      <el-col :xs="24" :md="10">
        <el-card shadow="hover">
          <template #header><span>📊 物料类别分布</span></template>
          <div ref="categoryChartRef" class="chart-box" />
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import echarts from '@/utils/echarts'
import { getDashboardStatsApi } from '@/api/dashboard'
import { getPurchaseOrderPageApi, getInboundPageApi } from '@/api/purchase'
import { getPickApplicationPageApi } from '@/api/inventory'
import { useUserStore } from '@/stores/user'

const router = useRouter()
const userStore = useUserStore()

const pageOpenTime = ref(new Date().toLocaleString())
const greetingTip = computed(() => {
  const hour = new Date().getHours()
  if (hour >= 6 && hour < 12) return '早上好'
  if (hour >= 12 && hour < 18) return '下午好'
  if (hour >= 18 && hour < 24) return '晚上好'
  return '夜深了'
})

const roleMap = {
  admin: '系统管理员',
  warehouse_admin: '仓库管理员',
  storekeeper: '仓库管理员',
  purchaser: '采购员',
  qc_inspector: '质检员',
  employee: '普通员工'
}
const roleText = computed(() => {
  const roles = userStore.roles || []
  return roles.length ? roles.map(r => roleMap[r] || r).join('、') : '已登录用户'
})

const stats = reactive({
  totalOrders: 0,
  totalInbounds: 0,
  totalOutbounds: 0,
  totalMaterials: 0
})

const todoList = ref([])
const todoTotal = computed(() => todoList.value.reduce((sum, i) => sum + i.count, 0))

async function loadTodos() {
  const items = []
  const tasks = []
  if (userStore.hasPermission('purchase:order:list')) {
    tasks.push(
      getPurchaseOrderPageApi({ pageNum: 1, pageSize: 1, status: 'PENDING' })
        .then(res => {
          const c = res.data?.total || 0
          if (c > 0) items.push({ badge: '采购', type: 'warning', text: '待审批采购订单', count: c, path: '/purchase/purchase-order' })
        })
        .catch(() => {})
    )
  }
  if (userStore.hasPermission('inventory:pick:list')) {
    tasks.push(
      getPickApplicationPageApi({ pageNum: 1, pageSize: 1, status: 'PENDING' })
        .then(res => {
          const c = res.data?.total || 0
          if (c > 0) items.push({ badge: '领料', type: 'danger', text: '待审批领料申请', count: c, path: '/inventory/pick-application' })
        })
        .catch(() => {})
    )
  }
  if (userStore.hasPermission('purchase:inbound:list')) {
    tasks.push(
      getInboundPageApi({ pageNum: 1, pageSize: 1, status: 'PENDING_QC' })
        .then(res => {
          const c = res.data?.total || 0
          if (c > 0) items.push({ badge: '质检', type: 'primary', text: '待质检入库单', count: c, path: '/purchase/inbound' })
        })
        .catch(() => {})
    )
  }
  await Promise.all(tasks)
  todoList.value = items
}

const inboundChartRef = ref(null)
const categoryChartRef = ref(null)
let inboundChart = null
let categoryChart = null
let timer = null

function renderCharts(trend = [], categories = []) {
  if (inboundChartRef.value) {
    if (!inboundChart) inboundChart = echarts.init(inboundChartRef.value)
    inboundChart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 40, right: 20, top: 20, bottom: 30 },
      xAxis: { type: 'category', data: trend.map(i => i.date) },
      yAxis: { type: 'value', minInterval: 1 },
      series: [
        {
          name: '入库单数',
          type: 'line',
          smooth: true,
          areaStyle: { color: 'rgba(44, 74, 99, 0.14)' },
          lineStyle: { color: '#2c4a63', width: 2.5 },
          itemStyle: { color: '#2c4a63' },
          data: trend.map(i => i.count)
        }
      ]
    })
  }

  if (categoryChartRef.value) {
    if (!categoryChart) categoryChart = echarts.init(categoryChartRef.value)
    categoryChart.setOption({
      tooltip: { trigger: 'item' },
      legend: { bottom: 0, type: 'scroll' },
      series: [
        {
          name: '物料类别',
          type: 'pie',
          radius: ['42%', '68%'],
          center: ['50%', '45%'],
          data: categories.map(c => ({ name: c.name || c.category || '未分类', value: c.value ?? c.count ?? 0 }))
        }
      ]
    })
  }
}

async function loadStats() {
  if (document.hidden) return
  try {
    const res = await getDashboardStatsApi()
    const d = res.data || {}
    stats.totalOrders = d.totalOrders ?? 0
    stats.totalInbounds = d.totalInbounds ?? 0
    stats.totalOutbounds = d.totalOutbounds ?? 0
    stats.totalMaterials = d.totalMaterials ?? 0
    renderCharts(d.inboundTrend || [], d.categoryDistribution || [])
  } catch (_) {
    // 忽略轮询瞬时错误
  }
}

function handleResize() {
  inboundChart && inboundChart.resize()
  categoryChart && categoryChart.resize()
}

onMounted(() => {
  loadStats()
  loadTodos()
  timer = window.setInterval(loadStats, 10000)
  document.addEventListener('visibilitychange', loadStats)
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.clearInterval(timer)
  document.removeEventListener('visibilitychange', loadStats)
  window.removeEventListener('resize', handleResize)
  inboundChart && inboundChart.dispose()
  categoryChart && categoryChart.dispose()
})
</script>

<style scoped lang="scss">
.dashboard-wrap {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.welcome-banner {
  background: linear-gradient(125deg, #1a2f44 0%, #2c4a63 58%, #3c6585 100%);
  border-radius: 12px;
  padding: 26px 30px;
  color: #ffffff;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 20px;
  box-shadow: 0 8px 24px rgba(26, 47, 68, 0.16);
  position: relative;
  overflow: hidden;
  &::after {
    content: '';
    position: absolute;
    right: -40px;
    top: -40px;
    width: 220px;
    height: 220px;
    border-radius: 50%;
    background: radial-gradient(circle, rgba(185, 149, 98, 0.28) 0%, rgba(185, 149, 98, 0) 70%);
    pointer-events: none;
  }
  .greeting-box {
    font-size: 26px;
    font-weight: 700;
    letter-spacing: 0.5px;
    margin-bottom: 8px;
    .username-text {
      color: #f4d39c;
    }
  }
  .welcome-sub {
    font-size: 14px;
    color: rgba(255, 255, 255, 0.82);
    margin-bottom: 16px;
  }
  .welcome-pills {
    display: flex;
    flex-wrap: wrap;
    gap: 10px;
    .pill {
      background: rgba(255, 255, 255, 0.12);
      border: 1px solid rgba(255, 255, 255, 0.18);
      border-radius: 999px;
      padding: 5px 14px;
      font-size: 13px;
      color: rgba(255, 255, 255, 0.92);
      strong {
        color: #ffffff;
        font-weight: 600;
      }
    }
  }
  .welcome-right {
    text-align: right;
    flex-shrink: 0;
    z-index: 1;
    .badge-title {
      font-size: 28px;
      font-weight: 800;
      letter-spacing: 2px;
      color: rgba(255, 255, 255, 0.92);
    }
    .badge-sub {
      margin-top: 4px;
      font-size: 12px;
      color: #f4d39c;
      letter-spacing: 1px;
    }
  }
}
.stat-card {
  text-align: center;
  border-top: 3px solid #2c4a63;
  .stat-icon {
    font-size: 26px;
    margin-bottom: 6px;
  }
  .stat-number {
    font-size: 28px;
    font-weight: 700;
    color: #1f3548;
  }
  .stat-label {
    margin-top: 4px;
    font-size: 13px;
    color: #6b778c;
  }
}
.stat-purchase { border-top-color: #2c4a63; }
.stat-inbound { border-top-color: #116d65; }
.stat-outbound { border-top-color: #246247; }
.stat-material { border-top-color: #b99562; }

.quick-grid {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}
.quick-btn {
  height: auto;
  padding: 10px 16px;
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
.quick-icon {
  width: 28px;
  height: 28px;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.todo-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
.todo-empty {
  font-size: 13px;
  color: #6b778c;
}
.todo-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.todo-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 12px;
  border-radius: 6px;
  background: #f8fafc;
  cursor: pointer;
  &:hover {
    background: #eef4fa;
  }
  .todo-text {
    flex: 1;
    font-size: 14px;
    color: #1f2d3d;
  }
  .todo-count {
    font-size: 13px;
    font-weight: 600;
    color: #2c4a63;
  }
}
.chart-box {
  height: 300px;
  width: 100%;
}
</style>
