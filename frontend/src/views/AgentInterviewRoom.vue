<template>
  <div class="agent-interview-room">
    <div class="chat-area">
      <div class="chat-header">
        <span class="header-title">AI 智能面试官</span>
        <el-tag v-if="sessionId" type="info" size="small">会话进行中</el-tag>
      </div>

      <el-scrollbar ref="scrollbarRef" class="chat-messages">
        <div class="messages-container">
          <div
            v-for="(msg, index) in messages"
            :key="index"
            :class="['message-row', msg.role === 'user' ? 'message-right' : 'message-left']"
          >
            <div :class="['message-bubble', msg.role === 'user' ? 'bubble-user' : 'bubble-ai']">
              <div v-if="msg.role === 'ai'" class="bubble-label">面试官</div>
              <div v-if="msg.role === 'user'" class="bubble-label">我</div>
              <div class="bubble-content" v-html="formatMessage(msg.content)"></div>
              <div v-if="msg.codeResult" class="code-result">
                <div class="code-result-title">代码运行结果</div>
                <pre>{{ msg.codeResult }}</pre>
              </div>
            </div>
          </div>
          <div v-if="loading" class="message-row message-left">
            <div class="message-bubble bubble-ai">
              <div class="bubble-label">面试官</div>
              <div class="typing-indicator">
                <span></span><span></span><span></span>
              </div>
            </div>
          </div>
          <div v-if="finishLoading" class="message-row message-left">
            <div class="message-bubble bubble-ai">
              <div class="bubble-label">面试官</div>
              <div class="finish-tip">
                <el-icon class="is-loading" style="margin-right: 6px"><Loading /></el-icon>
                正在生成面试总结，请稍候...
              </div>
            </div>
          </div>
        </div>
      </el-scrollbar>

      <div class="chat-input-area">
        <el-input
          v-model="inputMessage"
          placeholder="输入你的回答..."
          @keyup.enter="sendMessage"
          :disabled="loading || !sessionId || finishLoading"
          clearable
          size="large"
        />
        <el-button
          type="primary"
          @click="sendMessage"
          :disabled="!inputMessage.trim() || loading || !sessionId || finishLoading"
          size="large"
        >
          发送
        </el-button>
      </div>
    </div>

    <div class="info-panel">
      <el-card class="info-card" shadow="hover">
        <template #header>
          <span class="info-card-title">面试信息</span>
        </template>
        <div class="info-item">
          <span class="info-label">面试岗位</span>
          <span class="info-value">{{ positionName || '-' }}</span>
        </div>
        <div class="info-item">
          <span class="info-label">难度等级</span>
          <el-tag
            :type="difficultyTagType"
            size="large"
            effect="dark"
          >
            {{ difficultyLabel }}
          </el-tag>
        </div>
        <div class="info-item">
          <span class="info-label">已回答问题</span>
          <span class="info-value question-count">{{ questionCount }} 题</span>
        </div>
      </el-card>

      <el-card class="info-card code-card" shadow="hover">
        <template #header>
          <span class="info-card-title">代码提交</span>
        </template>
        <el-select
          v-model="codeLanguage"
          placeholder="选择语言"
          style="width: 100%; margin-bottom: 12px"
          size="large"
        >
          <el-option label="Java" value="Java" />
          <el-option label="Python" value="Python" />
          <el-option label="JavaScript" value="JavaScript" />
          <el-option label="C++" value="C++" />
        </el-select>
        <el-input
          v-model="codeContent"
          type="textarea"
          :rows="8"
          placeholder="在此粘贴代码..."
          style="margin-bottom: 12px"
        />
        <el-button
          type="success"
          @click="submitCode"
          :loading="codeSubmitting"
          :disabled="!codeContent.trim() || !sessionId"
          style="width: 100%"
          size="large"
        >
          提交代码
        </el-button>
      </el-card>

      <el-button
        type="danger"
        @click="finishInterview"
        :disabled="!sessionId || finishLoading"
        :loading="finishLoading"
        size="large"
        style="width: 100%"
        plain
      >
        {{ finishLoading ? '正在生成总结...' : '结束面试' }}
      </el-button>
    </div>

    <el-dialog
      v-model="summaryVisible"
      title="面试总结"
      width="500px"
      :close-on-click-modal="false"
      @close="goToHistory"
    >
      <div class="summary-content">
        <div class="summary-score">
          <span class="score-label">综合评分</span>
          <span :class="['score-value', getScoreClass(summaryData.totalScore)]">
            {{ summaryData.totalScore ?? '-' }} 分
          </span>
        </div>
        <div v-if="summaryData.summary" class="summary-section">
          <div class="section-title">面试总结</div>
          <p>{{ summaryData.summary }}</p>
        </div>
        <div v-if="summaryData.suggestions" class="summary-section">
          <div class="section-title">改进建议</div>
          <p>{{ summaryData.suggestions }}</p>
        </div>
      </div>
      <template #footer>
        <el-button type="primary" @click="goToHistory">返回首页</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick } from 'vue'
import { useRouter, useRoute, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Loading } from '@element-plus/icons-vue'
import { agentAPI } from '../api'

const router = useRouter()
const route = useRoute()

const positionId = route.query.positionId
const positionName = route.query.positionName || ''
const difficulty = ref(route.query.difficulty || 'MEDIUM')
const existingSessionId = route.query.sessionId || ''

const sessionId = ref('')
const interviewFinished = ref(false)
const finishLoading = ref(false)
const messages = ref([])
const inputMessage = ref('')
const loading = ref(false)
const scrollbarRef = ref(null)

const codeLanguage = ref('Java')
const codeContent = ref('')
const codeSubmitting = ref(false)

const questionCount = ref(0)

const summaryVisible = ref(false)
const summaryData = ref({})

const difficultyLabel = computed(() => {
  const map = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
  return map[difficulty.value] || '中等'
})

const difficultyTagType = computed(() => {
  const map = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' }
  return map[difficulty.value] || 'warning'
})

function escapeHtml(text) {
  if (!text) return ''
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#039;')
}

function formatMessage(content) {
  if (!content) return ''
  return escapeHtml(content).replace(/\n/g, '<br/>')
}

function scrollToBottom() {
  nextTick(() => {
    if (scrollbarRef.value) {
      const container = scrollbarRef.value.wrapRef
      if (container) {
        container.scrollTop = container.scrollHeight
      }
    }
  })
}

async function startSession() {
  if (existingSessionId) {
    sessionId.value = existingSessionId
    try {
      const res = await agentAPI.getHistory(existingSessionId)
      const history = res.data || []
      for (const entry of history) {
        if (entry.role === 'user') {
          messages.value.push({ role: 'user', content: entry.content })
        } else if (entry.role === 'assistant') {
          messages.value.push({ role: 'ai', content: entry.content })
        }
      }
      questionCount.value = messages.value.filter(m => m.role === 'user').length
      scrollToBottom()
    } catch {
      ElMessage.error('恢复会话失败，请重新开始面试')
      sessionId.value = ''
    }
    return
  }

  loading.value = true
  try {
    const res = await agentAPI.startInterview({
      positionId,
      positionName,
      difficulty: difficulty.value
    })
    const sessionData = res.data.session || res.data
    sessionId.value = sessionData.id || sessionData.sessionId
    const firstQuestion = res.data.firstQuestion || res.data.question
    if (firstQuestion) {
      messages.value.push({
        role: 'ai',
        content: firstQuestion
      })
    }
    scrollToBottom()
  } catch {
    ElMessage.error('启动面试失败，请重试')
  } finally {
    loading.value = false
  }
}

async function sendMessage() {
  const text = inputMessage.value.trim()
  if (!text || loading.value || !sessionId.value) return

  messages.value.push({ role: 'user', content: text })
  inputMessage.value = ''
  questionCount.value++
  scrollToBottom()

  loading.value = true
  try {
    const res = await agentAPI.chat(sessionId.value, text)
    const aiReply = typeof res.data === 'string' ? res.data : (res.data.reply || res.data.message || res.data.content || res.data)
    messages.value.push({
      role: 'ai',
      content: aiReply
    })
    if (res.data.difficulty) {
      difficulty.value = res.data.difficulty
    }
  } catch {
    ElMessage.error('发送失败，请重试')
    messages.value.push({ role: 'ai', content: '抱歉，出现了异常，请重新回答。' })
  } finally {
    loading.value = false
    scrollToBottom()
  }
}

async function submitCode() {
  const code = codeContent.value.trim()
  if (!code || codeSubmitting.value || !sessionId.value) return

  messages.value.push({
    role: 'user',
    content: `[提交代码 - ${codeLanguage.value}]\n\`\`\`\n${code}\n\`\`\``
  })
  questionCount.value++
  codeSubmitting.value = true
  scrollToBottom()

  try {
    const res = await agentAPI.submitCode(sessionId.value, code, codeLanguage.value)
    const aiReply = typeof res.data === 'string' ? res.data : (res.data.reply || res.data.message || res.data.content || res.data)
    messages.value.push({
      role: 'ai',
      content: aiReply,
      codeResult: (typeof res.data === 'object') ? (res.data.result || res.data.output || null) : null
    })
    codeContent.value = ''
  } catch {
    ElMessage.error('代码提交失败')
    messages.value.push({ role: 'ai', content: '代码提交出现异常，请重试。' })
  } finally {
    codeSubmitting.value = false
    scrollToBottom()
  }
}

async function finishInterview() {
  try {
    await ElMessageBox.confirm('确定要结束本次面试吗？结束后将无法继续对话。', '结束面试', {
      confirmButtonText: '确定结束',
      cancelButtonText: '继续面试',
      type: 'warning'
    })
  } catch {
    return
  }

  finishLoading.value = true
  scrollToBottom()
  try {
    const res = await agentAPI.finishInterview(sessionId.value)
    summaryData.value = res.data || {}
    interviewFinished.value = true
    summaryVisible.value = true
  } catch {
    ElMessage.error('结束面试失败')
  } finally {
    finishLoading.value = false
  }
}

function goToHistory() {
  summaryVisible.value = false
  router.push('/dashboard')
}

function getScoreClass(score) {
  if (score == null) return ''
  if (score >= 80) return 'score-high'
  if (score >= 60) return 'score-mid'
  return 'score-low'
}

onBeforeRouteLeave(async (to, from, next) => {
  if (sessionId.value && !interviewFinished.value) {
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

onMounted(startSession)
</script>

<style scoped>
.agent-interview-room {
  display: flex;
  height: calc(100vh - 120px);
  gap: 16px;
  padding: 0;
}

.chat-area {
  flex: 7;
  display: flex;
  flex-direction: column;
  background: #1a1a2e;
  border-radius: 12px;
  overflow: hidden;
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 24px;
  background: #16213e;
  border-bottom: 1px solid #0f3460;
}

.header-title {
  font-size: 18px;
  font-weight: 600;
  color: #e0e0e0;
}

.chat-messages {
  flex: 1;
  overflow: hidden;
}

.messages-container {
  padding: 20px 24px;
  min-height: 100%;
}

.message-row {
  display: flex;
  margin-bottom: 20px;
  animation: fadeIn 0.3s ease;
}

@keyframes fadeIn {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.message-left {
  justify-content: flex-start;
}

.message-right {
  justify-content: flex-end;
}

.message-bubble {
  max-width: 70%;
  padding: 14px 18px;
  border-radius: 16px;
  position: relative;
  line-height: 1.6;
  word-break: break-word;
}

.bubble-ai {
  background: #0f3460;
  color: #e0e0e0;
  border-bottom-left-radius: 4px;
}

.bubble-user {
  background: #1b5e20;
  color: #e8f5e9;
  border-bottom-right-radius: 4px;
}

.bubble-label {
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 6px;
  opacity: 0.7;
}

.bubble-content {
  font-size: 14px;
}

.bubble-content :deep(pre) {
  background: #0a0a1a;
  padding: 12px;
  border-radius: 8px;
  overflow-x: auto;
  margin: 8px 0;
  font-size: 13px;
}

.bubble-content :deep(code) {
  font-family: 'Consolas', 'Monaco', monospace;
}

.code-result {
  margin-top: 12px;
  padding: 12px;
  background: #0a0a1a;
  border-radius: 8px;
  border: 1px solid #333;
}

.code-result-title {
  font-size: 12px;
  color: #4fc3f7;
  margin-bottom: 8px;
  font-weight: 600;
}

.code-result pre {
  color: #a5d6a7;
  font-size: 13px;
  white-space: pre-wrap;
  word-break: break-all;
  margin: 0;
  font-family: 'Consolas', 'Monaco', monospace;
}

.typing-indicator {
  display: flex;
  gap: 6px;
  padding: 4px 0;
}

.typing-indicator span {
  width: 8px;
  height: 8px;
  background: #4fc3f7;
  border-radius: 50%;
  animation: typing 1.4s infinite ease-in-out;
}

.typing-indicator span:nth-child(2) {
  animation-delay: 0.2s;
}

.typing-indicator span:nth-child(3) {
  animation-delay: 0.4s;
}

.finish-tip {
  display: flex;
  align-items: center;
  color: #4fc3f7;
  font-size: 14px;
}

@keyframes typing {
  0%, 60%, 100% {
    transform: translateY(0);
    opacity: 0.4;
  }
  30% {
    transform: translateY(-8px);
    opacity: 1;
  }
}

.chat-input-area {
  display: flex;
  gap: 12px;
  padding: 16px 24px;
  background: #16213e;
  border-top: 1px solid #0f3460;
}

.chat-input-area :deep(.el-input__wrapper) {
  background: #1a1a2e;
  border: 1px solid #0f3460;
  box-shadow: none;
  border-radius: 8px;
}

.chat-input-area :deep(.el-input__inner) {
  color: #e0e0e0;
}

.chat-input-area :deep(.el-input__inner::placeholder) {
  color: #666;
}

.info-panel {
  flex: 3;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.info-card {
  background: #1a1a2e;
  border: 1px solid #0f3460;
  border-radius: 12px;
}

.info-card :deep(.el-card__header) {
  background: #16213e;
  border-bottom: 1px solid #0f3460;
  padding: 12px 16px;
}

.info-card :deep(.el-card__body) {
  padding: 16px;
}

.info-card-title {
  color: #e0e0e0;
  font-weight: 600;
  font-size: 15px;
}

.info-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid #0f3460;
}

.info-item:last-child {
  border-bottom: none;
}

.info-label {
  color: #999;
  font-size: 13px;
}

.info-value {
  color: #e0e0e0;
  font-size: 14px;
  font-weight: 500;
}

.question-count {
  color: #4fc3f7;
  font-size: 18px;
  font-weight: 700;
}

.code-card :deep(.el-textarea__inner) {
  background: #0a0a1a;
  border: 1px solid #0f3460;
  color: #e0e0e0;
  font-family: 'Consolas', 'Monaco', monospace;
  font-size: 13px;
  border-radius: 8px;
}

.code-card :deep(.el-textarea__inner::placeholder) {
  color: #555;
}

.code-card :deep(.el-textarea__inner:focus) {
  border-color: #4fc3f7;
}

.code-card :deep(.el-select .el-input__wrapper) {
  background: #1a1a2e;
  border: 1px solid #0f3460;
  box-shadow: none;
}

.code-card :deep(.el-select .el-input__inner) {
  color: #e0e0e0;
}

.summary-content {
  padding: 8px 0;
}

.summary-score {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px;
  background: #f5f7fa;
  border-radius: 8px;
  margin-bottom: 16px;
}

.score-label {
  font-size: 16px;
  font-weight: 600;
  color: #333;
}

.score-value {
  font-size: 28px;
  font-weight: 700;
}

.score-high {
  color: #67c23a;
}

.score-mid {
  color: #e6a23c;
}

.score-low {
  color: #f56c6c;
}

.summary-section {
  margin-bottom: 12px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: #333;
  margin-bottom: 8px;
}

.summary-section p {
  color: #666;
  line-height: 1.6;
  font-size: 14px;
}
</style>
