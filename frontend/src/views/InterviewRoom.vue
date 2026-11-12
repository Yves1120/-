<template>
  <div class="interview-room">
    <el-card v-if="session" class="session-header">
      <div class="header-content">
        <div>
          <h2>{{ session.positionName }} - 面试</h2>
          <el-tag :type="difficultyTagType" effect="dark">
            {{ difficultyLabel }}
          </el-tag>
        </div>
        <div v-if="session.sessionStatus === 'IN_PROGRESS'">
          <el-button type="danger" @click="finishInterview" :loading="finishLoading">
            {{ finishLoading ? '正在结束...' : '结束面试' }}
          </el-button>
        </div>
        <div v-else>
          <el-tag type="success">已完成</el-tag>
          <el-tag v-if="session.totalScore" :type="getScoreType(session.totalScore)" style="margin-left: 8px">
            {{ session.totalScore }} 分
          </el-tag>
        </div>
      </div>
    </el-card>

    <div v-if="session?.sessionStatus === 'IN_PROGRESS'" class="interview-content">
      <el-card class="question-card">
        <template #header>
          <div class="card-header">
            <span><el-icon><ChatDotRound /></el-icon> 面试官提问</span>
          </div>
        </template>
        <div class="question-content">
          <p v-loading="questionLoading">{{ question || '正在生成问题...' }}</p>
        </div>
      </el-card>

      <el-card class="answer-card" style="margin-top: 20px">
        <template #header>
          <div class="card-header">
            <span><el-icon><Edit /></el-icon> 你的回答</span>
          </div>
        </template>
        <el-input
          v-model="answer"
          type="textarea"
          :rows="8"
          :placeholder="answerPlaceholder"
          :disabled="submitting || finishLoading"
        />
        <div class="actions">
          <el-button size="large" @click="skipQuestion" :loading="submitting" :disabled="finishLoading">
            跳过此题
          </el-button>
          <el-button type="primary" size="large" @click="submitAnswer" :loading="submitting" :disabled="finishLoading">
            提交回答
          </el-button>
        </div>
      </el-card>

      <el-card v-if="lastRecord" class="feedback-card" style="margin-top: 20px">
        <template #header>
          <div class="card-header">
            <span><el-icon><DocumentChecked /></el-icon> {{ feedbackTitle }}</span>
            <el-tag v-if="lastRecord.score != null" :type="getScoreType(lastRecord.score)">{{ lastRecord.score }} 分</el-tag>
            <el-tag v-else type="info">技术解答</el-tag>
          </div>
        </template>
        <div class="feedback-content">
          <p><strong>{{ lastRecord.score != null ? '评价' : '解答' }}：</strong>{{ lastRecord.aiFeedback }}</p>
          <p v-if="lastRecord.referenceAnswer"><strong>参考答案：</strong>{{ lastRecord.referenceAnswer }}</p>
        </div>
      </el-card>
    </div>

    <div v-else-if="records.length > 0" class="result-content">
      <el-card class="summary-card" style="margin-bottom: 20px">
        <template #header>
          <span><el-icon><Trophy /></el-icon> 面试总结</span>
        </template>
        <p>{{ session?.summary || '面试已结束' }}</p>
        <p v-if="session?.suggestions" style="margin-top: 10px; color: #666">
          {{ session.suggestions }}
        </p>
      </el-card>

      <el-card>
        <template #header>
          <span>答题记录</span>
        </template>
        <div v-for="(record, index) in records" :key="record.id" class="record-item">
          <div class="record-header">
            <span class="q-title">第 {{ index + 1 }} 题</span>
            <el-tag v-if="record.score != null" :type="getScoreType(record.score)">{{ record.score }} 分</el-tag>
            <el-tag v-else type="info">技术提问</el-tag>
          </div>
          <div class="q-content">
            <p><strong>问题：</strong>{{ record.question }}</p>
            <p><strong>回答：</strong>{{ record.userAnswer }}</p>
            <p><strong>{{ record.score != null ? 'AI 评价' : 'AI 解答' }}：</strong>{{ record.aiFeedback }}</p>
            <p v-if="record.referenceAnswer"><strong>参考答案：</strong>{{ record.referenceAnswer }}</p>
          </div>
        </div>
      </el-card>
    </div>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { useRoute, useRouter, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { interviewApi } from '@/api'
import { getScoreType } from '@/utils/score'

const route = useRoute()
const router = useRouter()
const sessionId = route.params.id
const session = ref(null)
const records = ref([])
const question = ref('')
const answer = ref('')
const questionLoading = ref(false)
const submitting = ref(false)
const lastRecord = ref(null)
const interviewFinished = ref(false)
const finishLoading = ref(false)
const currentDifficulty = ref('MEDIUM')

const answerPlaceholder = '请输入你的回答...\n提示：如果不会可以点击「跳过此题」，也可以直接输入技术问题向AI请教'

const difficultyLabel = computed(() => {
  const map = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
  return map[currentDifficulty.value] || '中等'
})

const difficultyTagType = computed(() => {
  const map = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' }
  return map[currentDifficulty.value] || 'warning'
})

const feedbackTitle = computed(() => {
  if (!lastRecord.value) return 'AI 评价'
  if (lastRecord.value.score == null) return 'AI 解答'
  return 'AI 评价'
})

async function loadSession() {
  let sessionData = null
  let recordsData = []
  try {
    const sessionRes = await interviewApi.getSession(sessionId)
    sessionData = sessionRes.data
  } catch { /* ignore */ }
  try {
    const recordsRes = await interviewApi.getRecords(sessionId)
    recordsData = recordsRes.data || []
  } catch { /* ignore */ }
  session.value = sessionData
  records.value = recordsData

  if (session.value) {
    currentDifficulty.value = session.value.difficulty || 'MEDIUM'
  }

  if (session.value && session.value.sessionStatus === 'IN_PROGRESS' && records.value.length === 0) {
    loadQuestion()
  }
}

async function loadQuestion() {
  questionLoading.value = true
  try {
    const res = await interviewApi.getQuestion(sessionId)
    question.value = res.data
  } finally {
    questionLoading.value = false
  }
}

async function submitAnswer() {
  if (!answer.value.trim()) {
    ElMessage.warning('请输入回答')
    return
  }
  submitting.value = true
  try {
    const res = await interviewApi.submitAnswer(sessionId, answer.value)
    lastRecord.value = res.data
    answer.value = ''
    await refreshDifficulty()
    if (lastRecord.value.score != null) {
      await loadQuestion()
    }
  } finally {
    submitting.value = false
  }
}

async function skipQuestion() {
  submitting.value = true
  try {
    const res = await interviewApi.submitAnswer(sessionId, '我不会这道题')
    lastRecord.value = res.data
    answer.value = ''
    await refreshDifficulty()
    await loadQuestion()
  } finally {
    submitting.value = false
  }
}

async function refreshDifficulty() {
  try {
    const sessionRes = await interviewApi.getSession(sessionId)
    if (sessionRes.data && sessionRes.data.difficulty) {
      currentDifficulty.value = sessionRes.data.difficulty
    }
  } catch { /* ignore */ }
}

async function finishInterview() {
  try {
    await ElMessageBox.confirm('确定要结束面试吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
  } catch {
    return
  }

  finishLoading.value = true
  try {
    await interviewApi.finish(sessionId)
    interviewFinished.value = true
    ElMessage.success('面试已结束')
    router.push('/dashboard')
  } catch {
    ElMessage.error('结束面试失败')
  } finally {
    finishLoading.value = false
  }
}

onBeforeRouteLeave(async (to, from, next) => {
  if (session.value?.sessionStatus === 'IN_PROGRESS' && !interviewFinished.value) {
    try {
      await ElMessageBox.confirm('面试正在进行中，确定要离开吗？离开后可从面试历史中继续。', '离开面试', {
        confirmButtonText: '确定离开',
        cancelButtonText: '继续面试',
        type: 'warning'
      })
      next()
    } catch {
      next(false)
    }
  } else {
    next()
  }
})

onMounted(loadSession)
</script>

<style scoped>
.interview-room {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.header-content {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.header-content h2 {
  margin: 0;
  margin-bottom: 8px;
  color: #1e293b;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-header span {
  display: flex;
  align-items: center;
  gap: 6px;
  font-weight: 600;
  color: #1e293b;
}

.question-content {
  min-height: 80px;
  font-size: 16px;
  line-height: 1.7;
  color: #334155;
}

.actions {
  margin-top: 16px;
  text-align: right;
}

.record-item {
  border-bottom: 1px dashed #eef0f6;
  padding: 20px 0;
}

.record-item:last-child {
  border-bottom: none;
}

.record-header {
  display: flex;
  justify-content: space-between;
  margin-bottom: 12px;
}

.q-title {
  font-weight: 600;
  font-size: 16px;
  color: #1e293b;
}

.q-content p {
  margin: 8px 0;
  line-height: 1.7;
  color: #475569;
}
</style>
