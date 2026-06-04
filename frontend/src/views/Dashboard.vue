<template>
  <div class="dashboard">
    <el-row :gutter="20">
      <el-col :span="6">
        <el-card class="stat-card" shadow="hover">
          <el-statistic title="面试次数" :value="stats.interviewCount">
            <template #suffix>次</template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card" shadow="hover">
          <el-statistic title="平均分" :value="stats.avgScore" :precision="1">
            <template #suffix>分</template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card" shadow="hover">
          <el-statistic title="简历数" :value="stats.resumeCount">
            <template #suffix>份</template>
          </el-statistic>
        </el-card>
      </el-col>
      <el-col :span="6">
        <el-card class="stat-card" shadow="hover">
          <el-statistic title="学习天数" :value="stats.studyDays">
            <template #suffix>天</template>
          </el-statistic>
        </el-card>
      </el-col>
    </el-row>

    <el-card class="welcome-card" style="margin-top: 20px">
      <h2>欢迎使用 AI 智能面试官！</h2>
      <p>让 AI 帮你准备面试，提升面试成功率</p>
      <div class="actions">
        <el-button type="primary" size="large" @click="$router.push('/interview/start')">
          <el-icon><VideoCamera /></el-icon>
          开始面试
        </el-button>
        <el-button size="large" @click="$router.push('/resume')">
          <el-icon><Document /></el-icon>
          管理简历
        </el-button>
      </div>
    </el-card>

    <el-card style="margin-top: 20px">
      <template #header>
        <div class="card-header">
          <span>最近面试</span>
        </div>
      </template>
      <el-table :data="recentSessions" v-loading="loading">
        <el-table-column prop="positionName" label="面试岗位" />
        <el-table-column prop="difficulty" label="难度">
          <template #default="{ row }">
            <el-tag v-if="row.difficulty === 'EASY'" type="success">简单</el-tag>
            <el-tag v-else-if="row.difficulty === 'MEDIUM'" type="warning">中等</el-tag>
            <el-tag v-else type="danger">困难</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="totalScore" label="评分">
          <template #default="{ row }">
            <el-tag v-if="row.totalScore" :type="getScoreType(row.totalScore)">
              {{ row.totalScore }} 分
            </el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="时间" />
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link @click="$router.push(`/interview/${row.id}`)">查看</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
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
  padding: 20px;
}

.stat-card {
  text-align: center;
}

.welcome-card {
  text-align: center;
  padding: 40px;
}

.welcome-card h2 {
  margin-bottom: 10px;
  color: #333;
}

.welcome-card p {
  margin-bottom: 30px;
  color: #666;
}

.actions {
  display: flex;
  gap: 16px;
  justify-content: center;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
