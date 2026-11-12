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
        <el-table-column label="操作" width="300">
          <template #default="{ row }">
            <el-button link type="primary" @click="viewSession(row)">复盘</el-button>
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
      <div class="pagination-wrap" v-if="total > pageSize">
        <el-pagination
          v-model:current-page="currentPage"
          :page-size="pageSize"
          :total="total"
          layout="total, prev, pager, next"
          @current-change="onPageChange"
        />
      </div>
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
const currentPage = ref(1)
const pageSize = ref(10)
const total = ref(0)

async function loadSessions() {
  loading.value = true
  try {
    const res = await interviewApi.getSessions(currentPage.value, pageSize.value)
    if (res.code === 200) {
      sessions.value = res.data.records || []
      total.value = res.data.total || 0
    } else {
      sessions.value = []
      total.value = 0
    }
  } finally {
    loading.value = false
  }
}

function onPageChange(page) {
  currentPage.value = page
  loadSessions()
}

function viewSession(row) {
  router.push(`/history/${row.id}`)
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
    if (sessions.value.length === 1 && currentPage.value > 1) {
      currentPage.value--
    }
    loadSessions()
  } catch {
  }
}

onMounted(loadSessions)
</script>

<style scoped>
.history-page {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.history-page :deep(.el-card__header) {
  font-size: 16px;
  font-weight: 600;
  color: #1e293b;
}

.history-page :deep(.el-card__header span) {
  position: relative;
  padding-left: 12px;
}

.history-page :deep(.el-card__header span)::before {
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

.history-page :deep(.el-tag) {
  border-radius: 999px;
}

.pagination-wrap {
  display: flex;
  justify-content: center;
  margin-top: 20px;
}
</style>
