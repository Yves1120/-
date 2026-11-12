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
        <!-- ===== 管理员：管理后台 + 用户端 分组 ===== -->
        <template v-if="isAdmin">
          <el-menu-item-group class="menu-group" title="管理后台">
            <el-menu-item index="/admin/dashboard">
              <el-icon><DataBoard /></el-icon>
              <span>管理概览</span>
            </el-menu-item>
            <el-menu-item index="/admin/panel?tab=users">
              <el-icon><User /></el-icon>
              <span>用户管理</span>
            </el-menu-item>
            <el-sub-menu index="admin-content">
              <template #title>
                <el-icon><Files /></el-icon>
                <span>内容管理</span>
              </template>
              <el-menu-item index="/admin/panel?tab=knowledge">知识库管理</el-menu-item>
              <el-menu-item index="/admin/panel?tab=skill">Skill 管理</el-menu-item>
              <el-menu-item index="/admin/panel?tab=wiki">Wiki 知识图谱</el-menu-item>
            </el-sub-menu>
            <el-sub-menu index="admin-ops">
              <template #title>
                <el-icon><Monitor /></el-icon>
                <span>系统运维</span>
              </template>
              <el-menu-item index="/admin/panel?tab=monitor">系统监控</el-menu-item>
              <el-menu-item index="/admin/panel?tab=online">在线用户</el-menu-item>
            </el-sub-menu>
            <el-sub-menu index="admin-audit">
              <template #title>
                <el-icon><Lock /></el-icon>
                <span>安全审计</span>
              </template>
              <el-menu-item index="/admin/panel?tab=audit">审计日志</el-menu-item>
              <el-menu-item index="/admin/panel?tab=loginLogs">登录日志</el-menu-item>
            </el-sub-menu>
          </el-menu-item-group>
          <el-menu-item-group class="menu-group" title="用户端">
            <el-menu-item index="/dashboard">
              <el-icon><Odometer /></el-icon>
              <span>用户首页</span>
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
            <el-menu-item index="/profile">
              <el-icon><User /></el-icon>
              <span>个人中心</span>
            </el-menu-item>
          </el-menu-item-group>
        </template>

        <!-- ===== 普通用户菜单 ===== -->
        <template v-else>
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
          <el-menu-item index="/profile">
            <el-icon><User /></el-icon>
            <span>个人中心</span>
          </el-menu-item>
        </template>
      </el-menu>
    </el-aside>
    <el-container>
      <el-header>
        <div class="header-content">
          <span class="welcome">欢迎，{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}<el-tag v-if="userStore.userInfo?.role === 'ADMIN'" type="danger" size="small" style="margin-left: 8px">管理员</el-tag><el-tag v-else type="info" size="small" style="margin-left: 8px">用户</el-tag></span>
          <!-- 管理员在管理后台与用户端之间切换，不清登录态、不重新登录 -->
          <el-button v-if="isAdmin && !isInAdminArea" type="primary" plain @click="router.push('/admin/dashboard')">返回管理后台</el-button>
          <el-button v-else-if="isAdmin" type="primary" plain @click="router.push('/dashboard')">进入用户端</el-button>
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
import { ChatDotRound, Odometer, Document, VideoCamera, Clock, User, DataBoard, Files, Monitor, Lock } from '@element-plus/icons-vue'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const isAdmin = computed(() => userStore.userInfo?.role === 'ADMIN')
const isInAdminArea = computed(() => route.path.startsWith('/admin'))

// 菜单高亮按完整路径（含 ?tab= 查询参数）
const activeMenu = computed(() => route.fullPath)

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

/* 分组标题在深色侧边栏中的可读性 */
.menu-group :deep(.el-menu-item-group__title) {
  color: rgba(255, 255, 255, 0.45);
  font-size: 12px;
  padding: 10px 20px 4px;
}
</style>
