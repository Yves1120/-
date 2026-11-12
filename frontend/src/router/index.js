import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/store'

const routes = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/Login.vue')
  },
  {
    path: '/',
    component: () => import('@/views/Layout.vue'),
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/Dashboard.vue')
      },
      {
        path: 'resume',
        name: 'Resume',
        component: () => import('@/views/Resume.vue')
      },
      {
        path: 'interview/start',
        name: 'StartInterview',
        component: () => import('@/views/StartInterview.vue')
      },
      {
        path: 'interview/:id',
        name: 'InterviewRoom',
        component: () => import('@/views/InterviewRoom.vue')
      },
      {
        path: 'agent-interview',
        name: 'AgentInterviewRoom',
        component: () => import('@/views/AgentInterviewRoom.vue')
      },
      {
        path: 'history',
        name: 'History',
        component: () => import('@/views/History.vue')
      },
      {
        path: 'history/:id',
        name: 'InterviewDetail',
        component: () => import('@/views/InterviewDetail.vue')
      },
      {
        // 管理员根路径重定向到管理概览，避免 /admin 死链
        path: 'admin',
        redirect: '/admin/dashboard',
        meta: { requiresAdmin: true }
      },
      {
        path: 'admin/dashboard',
        name: 'AdminDashboard',
        component: () => import('@/views/admin/AdminDashboard.vue'),
        meta: { requiresAdmin: true }
      },
      {
        path: 'admin/panel',
        name: 'AdminPanel',
        component: () => import('@/views/AdminPanel.vue'),
        meta: { requiresAdmin: true }
      },
      {
        path: 'profile',
        name: 'UserProfile',
        component: () => import('@/views/UserProfile.vue')
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'NotFound',
    component: () => import('@/views/NotFound.vue')
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to, from, next) => {
  const userStore = useUserStore()
  if (userStore.token) {
    try {
      // JWT payload 是 base64url 编码（- 和 _ 代替 + /，且无填充），atob 只接受标准 base64
      const b64 = userStore.token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
      const payload = JSON.parse(atob(b64 + '='.repeat((4 - (b64.length % 4)) % 4)))
      if (!payload.exp || payload.exp * 1000 <= Date.now()) userStore.logout()
    } catch {
      userStore.logout()
    }
  }
  if (to.path !== '/login' && !userStore.token) {
    next({ path: '/login', query: { redirect: to.fullPath } })
  } else if (to.path === '/login' && userStore.token) {
    // 已登录访问登录页时按角色回到各自首页
    next(userStore.userInfo?.role === 'ADMIN' ? '/admin/dashboard' : '/dashboard')
  } else if (to.meta?.requiresAdmin && userStore.userInfo?.role !== 'ADMIN') {
    next('/dashboard')
  } else {
    next()
  }
})

export default router
