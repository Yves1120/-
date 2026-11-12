<template>
  <div class="interview-detail-page">
    <el-card v-loading="loading">
      <template #header>
        <div class="detail-header">
          <div class="header-left">
            <el-button @click="goBack" text>
              <el-icon><ArrowLeft /></el-icon> 返回历史
            </el-button>
            <span class="title">{{ sessionInfo.positionName }} - 面试复盘</span>
          </div>
          <div class="header-right" v-if="sessionInfo.id">
            <el-tag :type="difficultyTagType">{{ difficultyLabel }}</el-tag>
            <el-tag v-if="sessionInfo.totalScore != null" :type="getScoreType(sessionInfo.totalScore)">
              {{ sessionInfo.totalScore }} 分
            </el-tag>
            <el-tag type="success" v-if="sessionInfo.sessionStatus === 'COMPLETED'">已完成</el-tag>
          </div>
        </div>
      </template>

      <div v-if="sessionInfo.summary" class="summary-section">
        <h3>面试总结</h3>
        <div class="summary-content">{{ sessionInfo.summary }}</div>
      </div>

      <div class="chat-section">
        <h3>对话记录</h3>
        <el-empty v-if="!loading && messages.length === 0" description="暂无对话记录" />
        <div class="chat-list" v-else>
          <div
            v-for="(msg, index) in messages"
            :key="index"
            :class="['chat-item', msg.role === 'user' ? 'chat-user' : 'chat-ai']"
          >
            <div class="chat-avatar">
              <el-avatar :size="36" :style="{ background: msg.role === 'user' ? '#409eff' : '#67c23a' }">
                {{ msg.role === 'user' ? '我' : 'AI' }}
              </el-avatar>
            </div>
            <div class="chat-body">
              <div class="chat-name">{{ msg.role === 'user' ? '候选人' : '面试官' }}</div>
              <div class="chat-content">{{ msg.content }}</div>
            </div>
          </div>
        </div>
      </div>
    </el-card>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { interviewApi, agentAPI } from '@/api'
import { getScoreType } from '@/utils/score'
import { ArrowLeft } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const sessionId = route.params.id
const loading = ref(false)
const sessionInfo = ref({})
const messages = ref([])

const difficultyLabel = computed(() => {
  const map = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
  return map[sessionInfo.value.difficulty] || '中等'
})

const difficultyTagType = computed(() => {
  const map = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' }
  return map[sessionInfo.value.difficulty] || 'warning'
})

async function loadDetail() {
  loading.value = true
  try {
    const sessionRes = await interviewApi.getSession(sessionId)
    sessionInfo.value = sessionRes.data || {}

    try {
      const historyRes = await agentAPI.getHistory(sessionId)
      if (historyRes.code === 200 && historyRes.data) {
        messages.value = historyRes.data.messages || []
        if (historyRes.data.session && !sessionInfo.value.summary) {
          sessionInfo.value.summary = historyRes.data.session.summary
        }
      }
    } catch {
      messages.value = []
    }

    if (messages.value.length === 0) {
      try {
        const recordsRes = await interviewApi.getRecords(sessionId)
        const records = recordsRes.data || []
        const msgs = []
        for (const record of records) {
          if (record.userAnswer) {
            msgs.push({ role: 'user', content: record.userAnswer })
          }
          if (record.aiFeedback) {
            msgs.push({ role: 'assistant', content: record.aiFeedback })
          }
        }
        messages.value = msgs
      } catch {
      }
    }
  } finally {
    loading.value = false
  }
}

function goBack() {
  router.push('/history')
}

onMounted(loadDetail)
</script>

<style scoped>
.interview-detail-page {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.detail-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.header-left .title {
  font-size: 18px;
  font-weight: 600;
  color: #1e293b;
}

.header-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.summary-section {
  margin-bottom: 24px;
  padding: 18px;
  background: linear-gradient(135deg, #eef0fe, #f5f3ff);
  border-radius: 12px;
}

.summary-section h3 {
  margin: 0 0 12px 0;
  color: #6366f1;
  font-size: 15px;
}

.summary-content {
  white-space: pre-wrap;
  line-height: 1.8;
  color: #334155;
}

.chat-section h3 {
  margin: 0 0 16px 0;
  color: #1e293b;
  font-size: 15px;
}

.chat-list {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.chat-item {
  display: flex;
  gap: 12px;
  max-width: 85%;
}

.chat-user {
  flex-direction: row-reverse;
  align-self: flex-end;
}

.chat-ai {
  align-self: flex-start;
}

.chat-body {
  display: flex;
  flex-direction: column;
}

.chat-user .chat-body {
  align-items: flex-end;
}

.chat-ai .chat-body {
  align-items: flex-start;
}

.chat-name {
  font-size: 12px;
  color: #94a3b8;
  margin-bottom: 4px;
}

.chat-content {
  padding: 10px 14px;
  border-radius: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.chat-user .chat-content {
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  color: #fff;
  border-top-right-radius: 4px;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.25);
}

.chat-ai .chat-content {
  background: #fff;
  border: 1px solid #e8eaf1;
  color: #334155;
  border-top-left-radius: 4px;
}
</style>
