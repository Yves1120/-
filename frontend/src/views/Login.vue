<template>
  <div class="login-container">
    <!-- 背景装饰光斑 -->
    <div class="bg-blob blob-1"></div>
    <div class="bg-blob blob-2"></div>
    <div class="bg-blob blob-3"></div>

    <el-card class="login-card" v-motion :initial="{ opacity: 0, y: 24 }" :enter="{ opacity: 1, y: 0, transition: { duration: 500, ease: 'easeOut' } }">
      <template #header>
        <div class="card-header">
          <div class="brand-icon">
            <el-icon :size="28"><ChatDotRound /></el-icon>
          </div>
          <h1>AI 智能面试官</h1>
          <p>让 AI 帮你准备每一次面试</p>
        </div>
      </template>
      <el-tabs v-model="activeTab" stretch>
        <el-tab-pane label="登录" name="login">
          <el-form :model="loginForm" label-position="top" class="login-form">
            <el-form-item label="用户名">
              <el-input v-model="loginForm.username" placeholder="请输入用户名" size="large" :prefix-icon="User" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="loginForm.password" type="password" placeholder="请输入密码" size="large" show-password :prefix-icon="Lock" @keyup.enter="handleLogin" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="handleLogin" :loading="loginLoading" size="large" class="submit-btn">
                登 录
              </el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
        <el-tab-pane label="注册" name="register">
          <el-form :model="registerForm" label-position="top" class="login-form">
            <el-form-item label="用户名">
              <el-input v-model="registerForm.username" placeholder="请输入用户名" size="large" :prefix-icon="User" />
            </el-form-item>
            <el-form-item label="密码">
              <el-input v-model="registerForm.password" type="password" placeholder="请输入密码" size="large" show-password :prefix-icon="Lock" />
            </el-form-item>
            <el-form-item label="邮箱">
              <el-input v-model="registerForm.email" type="email" placeholder="请输入邮箱" size="large" :prefix-icon="Message" />
            </el-form-item>
            <el-form-item label="昵称">
              <el-input v-model="registerForm.nickname" placeholder="请输入昵称" size="large" :prefix-icon="Postcard" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" @click="handleRegister" :loading="registerLoading" size="large" class="submit-btn">
                注 册
              </el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>
      </el-tabs>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { User, Lock, Message, Postcard, ChatDotRound } from '@element-plus/icons-vue'
import { authApi } from '@/api'
import { useUserStore } from '@/store'

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()

const activeTab = ref('login')
const loginLoading = ref(false)
const registerLoading = ref(false)
const loginForm = reactive({
  username: '',
  password: ''
})
const registerForm = reactive({
  username: '',
  password: '',
  email: '',
  nickname: ''
})

// 校验登录前跳转地址：只允许站内路径，普通用户不允许跳管理页
function safeRedirectTarget(redirect, role) {
  if (typeof redirect !== 'string' || !redirect.startsWith('/') || redirect.startsWith('//')) return null
  if (role === 'ADMIN') return redirect
  const isAdminPath = redirect === '/admin' || redirect.startsWith('/admin/')
  return isAdminPath ? null : redirect
}

async function handleLogin() {
  if (!loginForm.username || !loginForm.password) {
    ElMessage.warning('请填写完整信息')
    return
  }
  loginLoading.value = true
  try {
    const res = await authApi.login(loginForm)
    userStore.setToken(res.data.token)
    userStore.setUserInfo(res.data)
    ElMessage.success('登录成功')
    // 身份由后端返回的 role 决定：USER -> /dashboard，ADMIN -> /admin/dashboard
    const role = res.data.role
    const target = safeRedirectTarget(route.query.redirect, role) || (role === 'ADMIN' ? '/admin/dashboard' : '/dashboard')
    router.replace(target)
  } finally {
    loginLoading.value = false
  }
}

async function handleRegister() {
  if (!registerForm.username || !registerForm.password) {
    ElMessage.warning('请填写完整信息')
    return
  }
  registerLoading.value = true
  try {
    await authApi.register(registerForm)
    ElMessage.success('注册成功，请登录')
    activeTab.value = 'login'
  } finally {
    registerLoading.value = false
  }
}
</script>

<style scoped>
.login-container {
  display: flex;
  justify-content: center;
  align-items: center;
  min-height: 100vh;
  position: relative;
  overflow: hidden;
  background: linear-gradient(160deg, #eef2ff 0%, #f8fafc 45%, #eff6ff 100%);
}

/* 背景装饰光斑 */
.bg-blob {
  position: absolute;
  border-radius: 50%;
  filter: blur(80px);
  opacity: 0.5;
  pointer-events: none;
}

.blob-1 {
  width: 420px;
  height: 420px;
  background: #c7d2fe;
  top: -120px;
  left: -100px;
  animation: float 9s ease-in-out infinite;
}

.blob-2 {
  width: 360px;
  height: 360px;
  background: #bfdbfe;
  bottom: -100px;
  right: -80px;
  animation: float 11s ease-in-out infinite reverse;
}

.blob-3 {
  width: 260px;
  height: 260px;
  background: #ddd6fe;
  bottom: 120px;
  left: 15%;
  animation: float 13s ease-in-out infinite;
}

@keyframes float {
  0%, 100% { transform: translateY(0) scale(1); }
  50% { transform: translateY(-24px) scale(1.05); }
}

.login-card {
  width: 440px;
  border-radius: 20px;
  border: none;
  box-shadow: 0 20px 60px rgba(99, 102, 241, 0.14) !important;
  backdrop-filter: blur(8px);
  position: relative;
  z-index: 1;
}

.card-header {
  text-align: center;
}

.brand-icon {
  width: 56px;
  height: 56px;
  margin: 0 auto 12px;
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  box-shadow: 0 8px 20px rgba(99, 102, 241, 0.35);
}

.card-header h1 {
  margin-bottom: 6px;
  font-size: 22px;
  color: #1e293b;
  letter-spacing: 1px;
}

.card-header p {
  color: #94a3b8;
  font-size: 14px;
}

.login-form {
  padding-top: 4px;
}

.submit-btn {
  width: 100%;
  letter-spacing: 6px;
  border-radius: 10px;
}
</style>
