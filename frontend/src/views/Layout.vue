<template>
  <el-container class="layout-container">
    <el-aside width="200px">
      <div class="logo">
        <el-icon><ChatDotRound /></el-icon>
        <span>AI面试官</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        router
        background-color="#001529"
        text-color="#fff"
        active-text-color="#409eff"
      >
        <el-menu-item index="/dashboard">
          <el-icon><Odometer /></el-icon>
          <span>首页</span>
        </el-menu-item>
        <el-menu-item index="/resume">
          <el-icon><Document /></el-icon>
          <span>简历管理</span>
        </el-menu-item>
        <el-menu-item index="/interview/start">
          <el-icon><VideoCamera /></el-icon>
          <span>开始面试</span>
        </el-menu-item>
        <el-menu-item index="/history">
          <el-icon><Clock /></el-icon>
          <span>面试历史</span>
        </el-menu-item>

        <el-menu-item v-if="userStore.userInfo?.role === 'ADMIN'" index="/admin">
          <el-icon><Setting /></el-icon>
          <span>管理面板</span>
        </el-menu-item>
        <el-menu-item v-else index="/profile">
          <el-icon><User /></el-icon>
          <span>个人中心</span>
        </el-menu-item>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header>
        <div class="header-content">
          <span class="welcome">欢迎，{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}<el-tag v-if="userStore.userInfo?.role === 'ADMIN'" type="danger" size="small" style="margin-left: 8px">管理员</el-tag><el-tag v-else type="info" size="small" style="margin-left: 8px">用户</el-tag></span>
          <el-button type="danger" @click="handleLogout">退出登录</el-button>
        </div>
      </el-header>
      <el-main>
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup>
import { computed } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { useUserStore } from '@/store'
import { ChatDotRound, Odometer, Document, VideoCamera, Clock, Setting, User } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const activeMenu = computed(() => route.path)

function handleLogout() {
  userStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.layout-container {
  height: 100vh;
}

.el-aside {
  background-color: #001529;
  color: #fff;
}

.logo {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 18px;
  font-weight: bold;
  color: #fff;
  gap: 8px;
}

.el-header {
  background-color: #fff;
  display: flex;
  align-items: center;
  justify-content: flex-end;
  border-bottom: 1px solid #eee;
}

.header-content {
  display: flex;
  align-items: center;
  gap: 16px;
}

.welcome {
  color: #333;
}

.el-main {
  background-color: #f5f7fa;
}
</style>
