<template>
  <div class="agent-interview-room">
    <div class="chat-area">
      <div class="chat-header">
        <div class="header-left">
          <div class="ai-avatar">
            <el-icon :size="16"><ChatDotRound /></el-icon>
          </div>
          <span class="header-title">AI 智能面试官</span>
        </div>
        <el-tag v-if="sessionId" :type="interviewFinished ? 'info' : 'success'" size="small" round effect="light">{{ interviewFinished ? '面试已结束' : '会话进行中' }}</el-tag>
      </div>

      <el-scrollbar ref="scrollbarRef" class="chat-messages">
        <div class="messages-container">
          <div
            v-for="(msg, index) in messages"
            :key="index"
            :class="['message-row', msg.role === 'user' ? 'message-right' : 'message-left']"
          >
            <div v-if="msg.role === 'ai'" class="row-avatar ai-avatar">
              <el-icon :size="14"><ChatDotRound /></el-icon>
            </div>
            <div :class="['message-bubble', msg.role === 'user' ? 'bubble-user' : 'bubble-ai']">
              <div v-if="msg.role === 'user'" class="bubble-label">我</div>
              <div v-if="msg.status" class="thinking-bar">
                <el-icon class="is-loading" style="margin-right: 6px"><Loading /></el-icon>
                <span>{{ msg.status }}</span>
              </div>
              <div v-if="msg.tools && msg.tools.length" class="tool-events">
                <div v-for="(t, ti) in msg.tools" :key="ti" class="tool-event">
                  <span class="tool-tag">{{ t.name }}</span>
                  <span class="tool-brief" v-if="t.args">{{ t.args }}</span>
                </div>
              </div>
              <div v-if="msg.content" class="bubble-content" style="white-space: pre-wrap">{{ msg.content }}</div>
              <div v-if="msg.codeResult" class="code-result">
                <div class="code-result-title">代码运行结果</div>
                <pre>{{ msg.codeResult }}</pre>
              </div>
            </div>
          </div>
          <div v-if="loading" class="message-row message-left">
            <div class="row-avatar ai-avatar">
              <el-icon :size="14"><ChatDotRound /></el-icon>
            </div>
            <div class="message-bubble bubble-ai">
              <div class="typing-indicator">
                <span></span><span></span><span></span>
              </div>
            </div>
          </div>
          <div v-if="finishLoading" class="message-row message-left">
            <div class="row-avatar ai-avatar">
              <el-icon :size="14"><ChatDotRound /></el-icon>
            </div>
            <div class="message-bubble bubble-ai">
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
          :disabled="responding || loading || !sessionId || finishLoading || interviewFinished || !canContinue"
          clearable
          size="large"
        />
        <el-button
          type="primary"
          @click="sendMessage"
          :disabled="!inputMessage.trim() || responding || loading || !sessionId || finishLoading || interviewFinished || !canContinue"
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
          <span v-if="difficultyChanged" class="difficulty-change-hint">已调整</span>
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
          :disabled="!codeContent.trim() || !sessionId || interviewFinished || !canContinue"
          style="width: 100%"
          size="large"
        >
          提交代码
        </el-button>
      </el-card>

      <el-button
        type="danger"
        @click="finishInterview"
        :disabled="!sessionId || finishLoading || responding || codeSubmitting || interviewFinished"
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
      append-to-body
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
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRouter, useRoute, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Loading, ChatDotRound } from '@element-plus/icons-vue'
import { agentAPI } from '../api'

const router = useRouter()
const route = useRoute()

const positionId = route.query.positionId
const positionName = route.query.positionName || ''
const difficulty = ref(route.query.difficulty || 'MEDIUM')
const existingSessionId = route.query.sessionId || ''
const resumeId = route.query.resumeId || ''

const sessionId = ref('')
const interviewFinished = ref(false)
const canContinue = ref(true)
const streamAbort = ref(null)
const finishLoading = ref(false)
const messages = ref([])
const inputMessage = ref('')
const loading = ref(false)
const responding = ref(false)
const scrollbarRef = ref(null)

const codeLanguage = ref('Java')
const codeContent = ref('')
const codeSubmitting = ref(false)

const questionCount = ref(0)

const summaryVisible = ref(false)
const summaryData = ref({})

const difficultyChanged = ref(false)
const difficultyTimer = ref(null)

const difficultyLabel = computed(() => {
  const map = { EASY: '简单', MEDIUM: '中等', HARD: '困难' }
  return map[difficulty.value] || '中等'
})

const difficultyTagType = computed(() => {
  const map = { EASY: 'success', MEDIUM: 'warning', HARD: 'danger' }
  return map[difficulty.value] || 'warning'
})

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
    loading.value = true
    sessionId.value = existingSessionId
    try {
      const res = await agentAPI.getHistory(existingSessionId)
      const history = res.data?.messages || []
      if (!Array.isArray(history) || !res.data?.session) throw new Error('会话历史格式错误')
      interviewFinished.value = res.data.session.sessionStatus !== 'IN_PROGRESS'
      canContinue.value = res.data.canContinue !== false
      if (!interviewFinished.value && !canContinue.value) ElMessage.warning('对话缓存已过期，历史记录仍在，可结束面试生成报告')
      if (history.length === 0 && interviewFinished.value) {
        ElMessage.info('该面试已结束，可在历史记录查看报告')
      }
      for (const entry of history) {
        if (entry.role === 'user') {
          messages.value.push({ role: 'user', content: entry.content })
        } else if (entry.role === 'assistant') {
          messages.value.push({ role: 'ai', content: entry.content })
        }
      }
      questionCount.value = messages.value.filter(m => m.role === 'user').length
      scrollToBottom()
    } catch (err) {
      ElMessage.error(err?.message || '恢复会话失败，请重新尝试')
      sessionId.value = ''
    } finally {
      loading.value = false
    }
    return
  }

  loading.value = true
  try {
    const res = await agentAPI.startInterview({
      positionId,
      positionName,
      difficulty: difficulty.value,
      resumeId: resumeId || undefined
    })
    const sessionData = res.data.session || res.data
    sessionId.value = sessionData.id || sessionData.sessionId
    await router.replace({ query: { ...route.query, sessionId: sessionId.value } })
    const firstQuestion = res.data.firstQuestion || res.data.question
    if (firstQuestion) {
      messages.value.push({
        role: 'ai',
        content: firstQuestion
      })
    }
    scrollToBottom()
  } catch (err) {
    const errorMsg = err?.response?.data?.message || err?.message || '启动面试失败'
    ElMessage.error(errorMsg)
  } finally {
    loading.value = false
  }
}

async function sendMessage() {
  const text = inputMessage.value.trim()
  if (!text || responding.value || loading.value || !sessionId.value || interviewFinished.value || !canContinue.value) return

  messages.value.push({ role: 'user', content: text })
  inputMessage.value = ''
  questionCount.value++
  scrollToBottom()

  // 创建一个流式 AI 气泡，通过 SSE 事件逐步更新（思考状态 / 工具调用 / 答案分块）
  messages.value.push({ role: 'ai', content: '', status: '正在准备...', tools: [] })
  const aiMsg = messages.value[messages.value.length - 1]

  responding.value = true
  const abortController = new AbortController()
  streamAbort.value = abortController
  try {
    await agentAPI.chatStream(sessionId.value, text, {
      signal: abortController.signal,
      onEvent: (evt) => {
        switch (evt.type) {
          case 'start':
          case 'thinking':
            aiMsg.status = '正在思考...'
            break
          case 'tool_call': {
            const argBrief = evt.content && evt.content.length > 60 ? evt.content.slice(0, 60) + '...' : (evt.content || '')
            aiMsg.status = '正在调用工具：' + (evt.toolName || '')
            aiMsg.tools.push({ name: evt.toolName || '', args: argBrief, result: '' })
            scrollToBottom()
            break
          }
          case 'tool_result': {
            const last = aiMsg.tools[aiMsg.tools.length - 1]
            if (last) last.result = evt.content || ''
            aiMsg.status = '正在分析检索结果...'
            break
          }
          case 'answer_chunk':
            aiMsg.status = aiMsg.content ? '正在回答...' : '正在组织回答...'
            aiMsg.content += (evt.content || '')
            scrollToBottom()
            break
          case 'done':
            aiMsg.status = null
            break
          case 'error':
            aiMsg.status = null
            aiMsg.content = evt.content || 'AI服务异常，请稍后重试'
            break
        }
      }
    })

    // 完成后基于完整回答做难度变化检测
    const aiReply = aiMsg.content
    const oldDifficulty = difficulty.value
    const newDifficulty = detectDifficultyChange(aiReply, oldDifficulty)
    if (newDifficulty !== oldDifficulty) {
      difficulty.value = newDifficulty
      difficultyChanged.value = true
      clearTimeout(difficultyTimer.value)
      difficultyTimer.value = setTimeout(() => { difficultyChanged.value = false }, 3000)
    }
  } catch (err) {
    if (err?.name === 'AbortError') {
      // 离开页面时主动中断流，不提示错误；服务端仍会保存本轮问答
      return
    }
    if (err?.status === 401) {
      ElMessage.warning('登录已过期，请重新登录')
      return
    }
    const errorMsg = err?.message || '网络错误'
    ElMessage.error(errorMsg)
    if (!aiMsg.content) {
      aiMsg.content = errorMsg
    }
    aiMsg.status = null
  } finally {
    responding.value = false
    aiMsg.status = null
    streamAbort.value = null
    scrollToBottom()
  }
}

function abortStream() {
  if (streamAbort.value) {
    streamAbort.value.abort()
    streamAbort.value = null
  }
}

async function submitCode() {
  const code = codeContent.value.trim()
  if (!code || codeSubmitting.value || !sessionId.value || interviewFinished.value || !canContinue.value) return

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
  } catch (err) {
    const errorMsg = err?.response?.data?.message || err?.message || '网络错误'
    ElMessage.error(errorMsg)
    messages.value.push({ role: 'ai', content: errorMsg })
  } finally {
    codeSubmitting.value = false
    scrollToBottom()
  }
}

async function finishInterview() {
  if (!sessionId.value || interviewFinished.value || finishLoading.value || responding.value || codeSubmitting.value) return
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
  } catch (err) {
    const errorMsg = err?.response?.data?.message || err?.message || '结束面试失败'
    ElMessage.error(errorMsg)
  } finally {
    finishLoading.value = false
  }
}

function goToHistory() {
  summaryVisible.value = false
  router.push('/dashboard')
}

function detectDifficultyChange(aiReply, currentDifficulty) {
  if (!aiReply) return currentDifficulty
  const replyLower = aiReply.toLowerCase()
  const difficultyKeywords = {
    EASY: ['难度调整为简单', '调整为简单', '降低到简单', '降为简单', '难度：简单', '难度已调整为简单'],
    MEDIUM: ['难度调整为中等', '调整为中等', '降低到中等', '升到中等', '难度：中等', '难度已调整为中等'],
    HARD: ['难度调整为困难', '调整为困难', '升到困难', '升为困难', '难度：困难', '难度已调整为困难']
  }
  for (const [level, keywords] of Object.entries(difficultyKeywords)) {
    for (const keyword of keywords) {
      if (replyLower.includes(keyword)) {
        return level
      }
    }
  }
  return currentDifficulty
}

function getScoreClass(score) {
  if (score == null) return ''
  if (score >= 80) return 'score-high'
  if (score >= 60) return 'score-mid'
  return 'score-low'
}

onBeforeRouteLeave(async (to, from, next) => {
  if (to.path === '/login') {
    abortStream()
    next()
    return
  }
  if (sessionId.value && !interviewFinished.value) {
    try {
      await ElMessageBox.confirm('面试正在进行中，确定要离开吗？离开后将自动结束本次面试。', '离开面试', {
        confirmButtonText: '确定离开',
        cancelButtonText: '继续面试',
        type: 'warning'
      })
      abortStream()
      try {
        await agentAPI.finishInterview(sessionId.value)
        interviewFinished.value = true
      } catch (err) {
        ElMessage.error(err?.message || '结束面试失败，请稍后重试')
        next(false)
        return
      }
      next()
    } catch {
      next(false)
    }
  } else {
    next()
  }
})

onMounted(startSession)
onBeforeUnmount(() => {
  if (difficultyTimer.value) clearTimeout(difficultyTimer.value)
  abortStream()
})
</script>

<style scoped>
.agent-interview-room {
  display: flex;
  height: calc(100vh - 120px);
  gap: 16px;
  padding: 16px;
}

.chat-area {
  flex: 7;
  display: flex;
  flex-direction: column;
  background: #fff;
  border-radius: 16px;
  overflow: hidden;
  border: 1px solid #e8eaf1;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.06);
}

.chat-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 14px 24px;
  background: rgba(255, 255, 255, 0.9);
  border-bottom: 1px solid #eef0f6;
}

.header-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

.ai-avatar {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  box-shadow: 0 4px 10px rgba(99, 102, 241, 0.28);
  flex-shrink: 0;
}

.row-avatar.ai-avatar {
  width: 32px;
  height: 32px;
  align-self: flex-end;
  margin-right: 10px;
}

.header-title {
  font-size: 17px;
  font-weight: 600;
  color: #1e293b;
}

.chat-messages {
  flex: 1;
  overflow: hidden;
  background: #f8f9fd;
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
  line-height: 1.65;
  word-break: break-word;
  font-size: 14px;
}

.bubble-ai {
  background: #fff;
  color: #1e293b;
  border: 1px solid #e8eaf1;
  border-bottom-left-radius: 4px;
  box-shadow: 0 1px 3px rgba(15, 23, 42, 0.05);
}

.bubble-user {
  background: linear-gradient(135deg, #6366f1, #8b5cf6);
  color: #fff;
  border-bottom-right-radius: 4px;
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.25);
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
  background: #1e293b;
  color: #e2e8f0;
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
  background: #1e293b;
  border-radius: 8px;
}

.code-result-title {
  font-size: 12px;
  color: #7dd3fc;
  margin-bottom: 8px;
  font-weight: 600;
}

.code-result pre {
  color: #86efac;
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
  background: #8b93f8;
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
  color: #6366f1;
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
  background: #fff;
  border-top: 1px solid #eef0f6;
}

.chat-input-area :deep(.el-input__wrapper) {
  background: #f8f9fd;
  border-radius: 10px;
}

.info-panel {
  flex: 3;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.info-card {
  border-radius: 16px;
}

.info-card :deep(.el-card__header) {
  padding: 14px 18px;
}

.info-card :deep(.el-card__body) {
  padding: 16px 18px;
}

.info-card-title {
  color: #1e293b;
  font-weight: 600;
  font-size: 15px;
  position: relative;
  padding-left: 12px;
}

.info-card-title::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 15px;
  border-radius: 2px;
  background: linear-gradient(180deg, #6366f1, #8b5cf6);
}

.info-item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px dashed #eef0f6;
}

.info-item:last-child {
  border-bottom: none;
}

.info-label {
  color: #94a3b8;
  font-size: 13px;
}

.info-value {
  color: #1e293b;
  font-size: 14px;
  font-weight: 500;
}

.question-count {
  color: #6366f1;
  font-size: 18px;
  font-weight: 700;
}

.difficulty-change-hint {
  color: #6366f1;
  font-size: 12px;
  margin-left: 8px;
  animation: fadeHint 3s ease forwards;
}

@keyframes fadeHint {
  0% { opacity: 1; }
  70% { opacity: 1; }
  100% { opacity: 0; }
}

.code-card :deep(.el-textarea__inner) {
  background: #1e293b;
  border: none;
  color: #e2e8f0;
  font-family: 'Consolas', 'Monaco', monospace;
  font-size: 13px;
  border-radius: 10px;
}

.code-card :deep(.el-textarea__inner::placeholder) {
  color: #64748b;
}

.code-card :deep(.el-textarea__inner:focus) {
  box-shadow: 0 0 0 2px rgba(99, 102, 241, 0.35);
}

.summary-content {
  padding: 8px 0;
}

.summary-score {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 16px;
  background: linear-gradient(135deg, #eef0fe, #f5f3ff);
  border-radius: 12px;
  margin-bottom: 16px;
}

.score-label {
  font-size: 16px;
  font-weight: 600;
  color: #1e293b;
}

.score-value {
  font-size: 28px;
  font-weight: 700;
}

.score-high {
  color: #10b981;
}

.score-mid {
  color: #f59e0b;
}

.score-low {
  color: #ef4444;
}

.summary-section {
  margin-bottom: 12px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: #1e293b;
  margin-bottom: 8px;
}

.summary-section p {
  color: #64748b;
  line-height: 1.6;
  font-size: 14px;
}

.thinking-bar {
  display: flex;
  align-items: center;
  color: #6366f1;
  font-size: 13px;
  margin-bottom: 8px;
}

.tool-events {
  margin-bottom: 8px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.tool-event {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  background: rgba(99, 102, 241, 0.08);
  padding: 3px 8px;
  border-radius: 6px;
}

.tool-tag {
  color: #6366f1;
  font-weight: 600;
  flex-shrink: 0;
}

.tool-brief {
  color: #94a3b8;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
