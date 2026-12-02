<template>
  <el-container class="wms-layout">
    <el-aside :width="isCollapse ? '64px' : '220px'" class="wms-aside">
      <div class="wms-logo">{{ isCollapse ? 'WMS' : '仓储管理系统' }}</div>
      <el-menu
        :default-active="route.path"
        :collapse="isCollapse"
        :collapse-transition="false"
        router
        background-color="#1f2d3d"
        text-color="#bfcbd9"
        active-text-color="#409eff"
      >
        <el-menu-item index="/dashboard">
          <el-icon><Odometer /></el-icon>
          <template #title>工作台</template>
        </el-menu-item>

        <el-sub-menu v-for="group in userStore.menuRoutes" :key="group.path" :index="group.path">
          <template #title>
            <el-icon v-if="group.meta?.icon"><component :is="group.meta.icon" /></el-icon>
            <span>{{ group.meta?.title }}</span>
          </template>
          <el-menu-item
            v-for="child in group.children || []"
            :key="`${group.path}/${child.path}`"
            :index="`${group.path}/${child.path}`"
          >
            <el-icon v-if="child.meta?.icon"><component :is="child.meta.icon" /></el-icon>
            <template #title>{{ child.meta?.title }}</template>
          </el-menu-item>
        </el-sub-menu>
      </el-menu>
    </el-aside>

    <el-container>
      <el-header class="wms-header">
        <div class="header-left">
          <el-button text circle @click="isCollapse = !isCollapse">
            <el-icon :size="18"><component :is="isCollapse ? 'Expand' : 'Fold'" /></el-icon>
          </el-button>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item :to="{ path: '/dashboard' }">首页</el-breadcrumb-item>
            <el-breadcrumb-item v-for="item in breadcrumbs" :key="item.path">
              {{ item.meta?.title }}
            </el-breadcrumb-item>
          </el-breadcrumb>
        </div>

        <div class="header-user">
          <span class="user-name">{{ userStore.realName || userStore.username || '已登录用户' }}</span>
          <el-button type="info" plain size="small" @click="router.push('/face')">人脸管理</el-button>
          <el-button type="primary" plain size="small" @click="router.push('/profile')">个人中心</el-button>
          <el-button type="danger" plain size="small" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main class="wms-main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const isCollapse = ref(false)
const breadcrumbs = computed(() =>
  route.matched.filter(r => r.meta?.title && r.path !== '/dashboard')
)

async function handleLogout() {
  await userStore.logout()
  router.replace('/login')
}
</script>

<style scoped lang="scss">
.wms-layout {
  height: 100%;
}
.wms-aside {
  background-color: #1f2d3d;
  color: #fff;
  display: flex;
  flex-direction: column;
  transition: width 0.2s ease;
  overflow-x: hidden;
  .wms-logo {
    height: 56px;
    line-height: 56px;
    text-align: center;
    font-size: 16px;
    font-weight: 700;
    letter-spacing: 0.5px;
    white-space: nowrap;
    border-bottom: 1px solid rgba(255, 255, 255, 0.08);
  }
  .el-menu {
    border-right: none;
  }
}
.wms-header {
  height: 56px;
  background: #ffffff;
  border-bottom: 1px solid #e6ebf1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px;
  .header-left {
    display: flex;
    align-items: center;
    gap: 10px;
  }
  .header-user {
    display: flex;
    align-items: center;
    gap: 10px;
    .user-name {
      font-size: 14px;
      color: #4a5568;
    }
  }
}
.wms-main {
  background: #f4f6f9;
  padding: 20px;
}
</style>
