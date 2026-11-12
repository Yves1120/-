<template>
  <el-container class="layout-container">
    <el-aside width="200px">
      <div class="logo">
        <div class="logo-icon">
          <el-icon :size="18"><ChatDotRound /></el-icon>
        </div>
        <span>AI面试官</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        router
        class="side-menu"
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
          <span class="welcome">欢迎，{{ userStore.userInfo?.nickname || userStore.userInfo?.username }}<el-tag v-if="userStore.userInfo?.role === 'ADMIN'" type="danger" size="small" round effect="light" style="margin-left: 8px">管理员</el-tag><el-tag v-else type="info" size="small" round effect="light" style="margin-left: 8px">用户</el-tag></span>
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
  background-color: #fff;
  border-right: 1px solid #e8eaf1;
  display: flex;
  flex-direction: column;
}

.logo {
  height: 64px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 17px;
  font-weight: 700;
  color: #1e293b;
  gap: 10px;
  letter-spacing: 1px;
  flex-shrink: 0;
}

.logo-icon {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  box-shadow: 0 4px 10px rgba(99, 102, 241, 0.3);
}

.side-menu {
  border-right: none;
  flex: 1;
}

.side-menu :deep(.el-menu-item) {
  border-radius: 10px;
  margin: 2px 10px;
  height: 44px;
  color: #475569;
  transition: all 0.2s ease;
}

.side-menu :deep(.el-menu-item:hover) {
  background-color: #eef0fe;
  color: #6366f1;
}

.side-menu :deep(.el-menu-item.is-active) {
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  color: #fff;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.3);
}

.side-menu :deep(.el-sub-menu__title) {
  border-radius: 10px;
  margin: 2px 10px;
  height: 44px;
  color: #475569;
}

.side-menu :deep(.el-sub-menu__title:hover) {
  background-color: #eef0fe;
  color: #6366f1;
}

.side-menu :deep(.el-menu-item-group__title) {
  color: #94a3b8;
  font-size: 12px;
  padding: 12px 20px 4px;
}

.el-header {
  background-color: rgba(255, 255, 255, 0.85);
  backdrop-filter: blur(8px);
  display: flex;
  align-items: center;
  justify-content: flex-end;
  border-bottom: 1px solid #e8eaf1;
  height: 64px;
}

.header-content {
  display: flex;
  align-items: center;
  gap: 16px;
}

.welcome {
  color: #334155;
  font-weight: 500;
}

.el-main {
  background-color: #f6f7fb;
  padding: 0;
}
</style>
