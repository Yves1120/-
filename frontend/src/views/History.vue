<template>
  <div class="history-page">
    <el-card>
      <template #header>
        <span>面试历史</span>
      </template>
      <el-table :data="sessions" v-loading="loading">
        <el-table-column prop="positionName" label="面试岗位" />
        <el-table-column prop="difficulty" label="难度" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.difficulty === 'EASY'" type="success">简单</el-tag>
            <el-tag v-else-if="row.difficulty === 'MEDIUM'" type="warning">中等</el-tag>
            <el-tag v-else type="danger">困难</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="sessionStatus" label="状态" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.sessionStatus === 'IN_PROGRESS'" type="primary">进行中</el-tag>
            <el-tag v-else-if="row.sessionStatus === 'COMPLETED'" type="success">已完成</el-tag>
            <el-tag v-else>已放弃</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="totalScore" label="评分" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.totalScore" :type="getScoreType(row.totalScore)">
              {{ row.totalScore }} 分
            </el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="开始时间" />
        <el-table-column label="操作" width="250">
          <template #default="{ row }">
            <el-button link @click="viewSession(row)">查看</el-button>
            <el-button
              v-if="row.sessionStatus === 'IN_PROGRESS'"
              link
              type="primary"
              @click="continueSession(row)"
            >
              继续
            </el-button>
            <el-button link type="danger" @click="deleteSession(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && sessions.length === 0" description="暂无面试记录" />
    </el-card>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { interviewApi } from '@/api'
import { getScoreType } from '@/utils/score'

const router = useRouter()
const loading = ref(false)
const sessions = ref([])

async function loadSessions() {
  loading.value = true
  try {
    const res = await interviewApi.getSessions()
    sessions.value = res.data || []
  } finally {
    loading.value = false
  }
}

function viewSession(row) {
  router.push(`/interview/${row.id}`)
}

function continueSession(row) {
  router.push({
    path: '/agent-interview',
    query: {
      positionId: row.positionId,
      positionName: row.positionName || '',
      difficulty: row.difficulty || 'MEDIUM',
      sessionId: row.id
    }
  })
}

async function deleteSession(row) {
  try {
    await ElMessageBox.confirm('确定要删除这条面试记录吗？删除后无法恢复。', '删除确认', {
      confirmButtonText: '确定删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await interviewApi.deleteSession(row.id)
    ElMessage.success('删除成功')
    loadSessions()
  } catch {
  }
}

onMounted(loadSessions)
</script>

<style scoped>
.history-page {
  padding: 20px;
}
</style>
