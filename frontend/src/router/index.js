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
        path: 'admin',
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
  if (to.path !== '/login' && !userStore.token) {
    next('/login')
  } else if (to.path === '/login' && userStore.token) {
    next('/')
  } else if (to.meta?.requiresAdmin && userStore.userInfo?.role !== 'ADMIN') {
    next('/dashboard')
  } else {
    next()
  }
})

export default router
