<template>
  <div class="dashboard ic-page">
    <el-row :gutter="20">
      <el-col :span="6" v-for="(item, idx) in statItems" :key="idx" v-motion :initial="{ opacity: 0, y: 20 }" :enter="{ opacity: 1, y: 0, transition: { duration: 400, delay: idx * 80 } }">
        <el-card class="stat-card" shadow="hover">
          <div class="stat-icon" :style="{ background: item.bg }">
            <el-icon :size="22" color="#fff"><component :is="item.icon" /></el-icon>
          </div>
          <div class="stat-info">
            <el-statistic :title="item.title" :value="item.value" :precision="item.precision">
              <template #suffix>{{ item.suffix }}</template>
            </el-statistic>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="welcome-card">
      <div class="welcome-body">
        <h2>欢迎使用 AI 智能面试官！</h2>
        <p>让 AI 帮你准备面试，提升面试成功率</p>
        <div class="actions">
          <el-button type="primary" size="large" round @click="$router.push('/interview/start')">
            <el-icon style="margin-right: 6px"><VideoCamera /></el-icon>
            开始面试
          </el-button>
          <el-button size="large" round @click="$router.push('/resume')">
            <el-icon style="margin-right: 6px"><Document /></el-icon>
            管理简历
          </el-button>
        </div>
      </div>
    </el-card>

    <el-card class="recent-card">
      <template #header>
        <div class="card-header">
          <span class="card-title">最近面试</span>
        </div>
      </template>
      <el-table :data="recentSessions" v-loading="loading">
        <el-table-column prop="positionName" label="面试岗位" />
        <el-table-column prop="difficulty" label="难度">
          <template #default="{ row }">
            <el-tag v-if="row.difficulty === 'EASY'" type="success" round effect="light">简单</el-tag>
            <el-tag v-else-if="row.difficulty === 'MEDIUM'" type="warning" round effect="light">中等</el-tag>
            <el-tag v-else type="danger" round effect="light">困难</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="totalScore" label="评分">
          <template #default="{ row }">
            <el-tag v-if="row.totalScore" :type="getScoreType(row.totalScore)" round effect="light">
              {{ row.totalScore }} 分
            </el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="时间" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" @click="$router.push(`/interview/${row.id}`)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { VideoCamera, Document, ChatLineSquare, Trophy, FolderOpened, Calendar } from '@element-plus/icons-vue'
import { interviewApi, resumeApi } from '@/api'
import { getScoreType } from '@/utils/score'

const loading = ref(false)
const stats = ref({
  interviewCount: 0,
  avgScore: 0,
  resumeCount: 0,
  studyDays: 0
})
const recentSessions = ref([])

// 统计卡片配置（图标 + 渐变背景）
const statItems = computed(() => [
  { title: '面试次数', value: stats.value.interviewCount, suffix: '次', icon: ChatLineSquare, bg: 'linear-gradient(135deg, #6366f1, #8b5cf6)' },
  { title: '平均分', value: stats.value.avgScore, suffix: '分', precision: 1, icon: Trophy, bg: 'linear-gradient(135deg, #f59e0b, #f97316)' },
  { title: '简历数', value: stats.value.resumeCount, suffix: '份', icon: FolderOpened, bg: 'linear-gradient(135deg, #10b981, #14b8a6)' },
  { title: '学习天数', value: stats.value.studyDays, suffix: '天', icon: Calendar, bg: 'linear-gradient(135deg, #3b82f6, #06b6d4)' }
])

async function loadData() {
  loading.value = true
  try {
    let sessionsData = []
    let resumesData = []
    let sessionsTotal = 0
    try {
      const sessionsRes = await interviewApi.getSessions(1, 1000)
      const sessionsPage = sessionsRes.data || {}
      sessionsData = sessionsPage.records || []
      sessionsTotal = sessionsPage.total || 0
    } catch { /* ignore */ }
    try {
      const resumesRes = await resumeApi.getList()
      resumesData = resumesRes.data || []
    } catch { /* ignore */ }

    recentSessions.value = sessionsData.slice(0, 5)
    stats.value.interviewCount = sessionsTotal
    stats.value.resumeCount = resumesData.length

    const finishedSessions = sessionsData.filter(s => s.totalScore)
    if (finishedSessions.length > 0) {
      const total = finishedSessions.reduce((sum, s) => sum + s.totalScore, 0)
      stats.value.avgScore = total / finishedSessions.length
    }

    try {
      const studyDaysRes = await interviewApi.getStudyDays()
      stats.value.studyDays = studyDaysRes.data || 0
    } catch { /* ignore */ }
  } finally {
    loading.value = false
  }
}

onMounted(loadData)
</script>

<style scoped>
.dashboard {
  padding: 24px;
}

.stat-card {
  text-align: left;
  border-radius: 16px;
}

.stat-card :deep(.el-card__body) {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 20px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 6px 14px rgba(99, 102, 241, 0.2);
}

.stat-card :deep(.el-statistic__head) {
  color: #94a3b8;
  font-size: 13px;
}

.welcome-card {
  margin-top: 20px;
  border: none;
  background: linear-gradient(120deg, #6366f1 0%, #8b5cf6 55%, #a78bfa 100%);
  border-radius: 16px;
  overflow: hidden;
}

.welcome-card :deep(.el-card__body) {
  padding: 44px 40px;
}

.welcome-body {
  text-align: center;
}

.welcome-card h2 {
  margin-bottom: 10px;
  color: #fff;
  font-size: 26px;
  letter-spacing: 1px;
}

.welcome-card p {
  margin-bottom: 30px;
  color: rgba(255, 255, 255, 0.85);
  font-size: 15px;
}

.actions {
  display: flex;
  gap: 16px;
  justify-content: center;
}

.actions .el-button--primary {
  background: #fff;
  color: #6366f1;
  border-color: #fff;
  box-shadow: 0 6px 18px rgba(0, 0, 0, 0.15);
}

.actions .el-button--primary:hover {
  background: #f5f6ff;
  color: #4f52d1;
}

.actions .el-button:not(.el-button--primary) {
  background: rgba(255, 255, 255, 0.14);
  color: #fff;
  border-color: rgba(255, 255, 255, 0.4);
  backdrop-filter: blur(4px);
}

.actions .el-button:not(.el-button--primary):hover {
  background: rgba(255, 255, 255, 0.24);
  border-color: rgba(255, 255, 255, 0.6);
  color: #fff;
}

.recent-card {
  margin-top: 20px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-title {
  font-size: 16px;
  color: #1e293b;
  position: relative;
  padding-left: 12px;
}

.card-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 16px;
  border-radius: 2px;
  background: linear-gradient(180deg, #6366f1, #8b5cf6);
}
</style>
