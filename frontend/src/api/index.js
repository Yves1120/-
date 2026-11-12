import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { useUserStore } from '@/store'

function requireLogin() {
  useUserStore().logout()
  if (router.currentRoute.value.path !== '/login') {
    router.push({ path: '/login', query: { redirect: router.currentRoute.value.fullPath } })
  }
}

// ====== SSE 流式解析（用于 Agent 流式对话） ======
function parseSseEvent(raw) {
  const lines = raw.split('\n')
  let eventName = 'message'
  let dataStr = ''
  for (const line of lines) {
    if (line.startsWith('event:')) eventName = line.slice(6).trim()
    else if (line.startsWith('data:')) dataStr += line.slice(5).trim()
  }
  if (!dataStr) return null
  try {
    const data = JSON.parse(dataStr)
    return {
      type: data.type || eventName,
      content: data.content ?? null,
      toolName: data.toolName ?? null,
      timestamp: data.timestamp ?? null
    }
  } catch {
    return { type: eventName, content: dataStr, toolName: null, timestamp: null }
  }
}
function createRequest(config = {}) {
  const instance = axios.create({
    baseURL: '/api',
    ...config
  })

  instance.interceptors.request.use(
    config => {
      const token = sessionStorage.getItem('token')
      if (token) {
        config.headers.Authorization = `Bearer ${token}`
      }
      return config
    },
    error => Promise.reject(error)
  )

  instance.interceptors.response.use(
    response => {
      const res = response.data
      if (res.code !== 200) {
        if (res.code === 401) requireLogin()
        else ElMessage.error(res.message || '请求失败')
        return Promise.reject(new Error(res.message || '请求失败'))
      }
      return res
    },
    error => {
      const config = error.config
      if (error.response && error.response.status === 401) {
        requireLogin()
        ElMessage.warning('登录已过期，请重新登录')
      } else if (error.response && error.response.status >= 500 && config?.method?.toLowerCase() === 'get' && !config.__retried) {
        // 仅重试只读请求，避免重复创建会话或重复结束面试
        config.__retried = true
        return new Promise(resolve => setTimeout(() => resolve(instance(config)), 500))
      } else {
        ElMessage.error(error.message || '网络错误')
      }
      return Promise.reject(error)
    }
  )

  return instance
}

const request = createRequest({ timeout: 15000 })
const aiRequest = createRequest({ timeout: 120000 })
const finishRequest = createRequest({ timeout: 120000 })

export default request

export const authApi = {
  login(data) {
    return request.post('/auth/login', data)
  },
  register(data) {
    return request.post('/auth/register', data)
  },
  getUserInfo() {
    return request.get('/auth/user/info')
  }
}

export const positionApi = {
  getList() {
    return request.get('/position/list')
  }
}

export const resumeApi = {
  upload(file) {
    const formData = new FormData()
    formData.append('file', file)
    return request.post('/resume/upload', formData)
  },
  getList() {
    return request.get('/resume/list')
  },
  analyze(id) {
    return request.post(`/resume/${id}/analyze`)
  },
  delete(id) {
    return request.delete(`/resume/${id}`)
  }
}

export const interviewApi = {
  start(data) {
    return aiRequest.post('/interview/start', data)
  },
  getQuestion(sessionId) {
    return request.get(`/interview/session/${sessionId}/question`)
  },
  submitAnswer(sessionId, answer) {
    return aiRequest.post(`/interview/session/${sessionId}/answer`, { answer })
  },
  finish(sessionId) {
    return aiRequest.post(`/interview/session/${sessionId}/finish`)
  },
  getSessions(page = 1, size = 10) {
    return request.get('/interview/sessions', { params: { page, size } })
  },
  getSession(id) {
    return request.get(`/interview/session/${id}`)
  },
  getRecords(sessionId) {
    return request.get(`/interview/session/${sessionId}/records`)
  },
  deleteSession(id) {
    return request.delete(`/interview/session/${id}`)
  },
  getStudyDays() {
    return request.get('/interview/study-days')
  }
}

export const agentAPI = {
  startInterview(data) {
    return aiRequest.post('/agent/interview/start', data)
  },
  chat(sessionId, message) {
    return aiRequest.post('/agent/interview/message', { sessionId, message })
  },
  /**
   * 流式对话：POST SSE，通过 onEvent 回调推送事件。
   * 事件 type: start/thinking/tool_call/tool_result/answer_chunk/done/error
   * 返回 Promise<void>，done/error 时 resolve。
   */
  async chatStream(sessionId, message, { onEvent, signal } = {}) {
    const token = sessionStorage.getItem('token')
    const res = await fetch('/api/agent/interview/message/stream', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        ...(token ? { Authorization: `Bearer ${token}` } : {})
      },
      body: JSON.stringify({ sessionId, message }),
      signal
    })
    if (!res.ok) {
      if (res.status === 401) {
        requireLogin()
      }
      const err = new Error(res.status === 503 ? 'AI面试服务当前繁忙，请稍后重试' : `HTTP ${res.status}`)
      err.status = res.status
      throw err
    }
    const reader = res.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let idx
      while ((idx = buffer.indexOf('\n\n')) !== -1) {
        const evt = parseSseEvent(buffer.slice(0, idx))
        if (evt && onEvent) onEvent(evt)
        buffer = buffer.slice(idx + 2)
      }
    }
    if (buffer.trim()) {
      const evt = parseSseEvent(buffer)
      if (evt && onEvent) onEvent(evt)
    }
  },
  submitCode(sessionId, code, language) {
    return aiRequest.post('/agent/interview/code', { sessionId, code, language })
  },
  getHistory(sessionId) {
    return aiRequest.get('/agent/interview/history', { params: { sessionId } })
  },
  finishInterview(sessionId) {
    return finishRequest.post('/agent/interview/finish', { sessionId })
  }
}

export const adminApi = {
  getSkills(page = 1, size = 50, status) {
    return request.get('/skill/list', { params: { page, size, status: status || undefined } })
  },
  createSkill(data) {
    return request.post('/skill/create', data)
  },
  updateSkill(data) {
    return request.put('/skill/update', data)
  },
  changeSkillStatus(id, status) {
    return request.put(`/skill/${id}/status`, null, { params: { status } })
  },
  deleteSkill(id) {
    return request.delete(`/skill/${id}`)
  },
  getKnowledge(page = 1, size = 50, keyword) {
    return request.get('/knowledge/list', { params: { page, size, keyword: keyword || undefined } })
  },
  createKnowledge(data) {
    return request.post('/knowledge/create', data)
  },
  updateKnowledge(data) {
    return request.put('/knowledge/update', data)
  },
  deleteKnowledge(id) {
    return request.delete(`/knowledge/${id}`)
  },
  getAuditLogs(page = 1, size = 50) {
    return request.get('/audit/logs', { params: { page, size } })
  },
  getCacheStats() {
    return request.get('/system/cache-stats')
  },
  getMemoryStats() {
    return request.get('/system/memory-stats')
  },
  getTokenStats() {
    return request.get('/system/token-stats')
  },
  getWikiStats() {
    return request.get('/knowledge/wiki/stats')
  },
  getWikiLogs(page = 1, size = 20) {
    return request.get('/knowledge/wiki/logs', { params: { page, size } })
  },
  rebuildWiki() {
    return aiRequest.post('/knowledge/wiki/rebuild')
  },
  // ===== 用户管理 =====
  getUsers(page = 1, size = 10, keyword, role, status) {
    return request.get('/admin/users', { params: { page, size, keyword: keyword || undefined, role: role || undefined, status: status ?? undefined } })
  },
  updateUserStatus(id, status) {
    return request.put(`/admin/users/${id}/status`, { status })
  },
  updateUserRole(id, role) {
    return request.put(`/admin/users/${id}/role`, { role })
  },
  resetUserPassword(id, password) {
    return request.post(`/admin/users/${id}/reset-password`, password ? { password } : {})
  },
  // ===== 在线用户 =====
  getOnlineUsers() {
    return request.get('/admin/online')
  },
  kickOnlineUser(userId) {
    return request.delete(`/admin/online/${userId}`)
  },
  // ===== 登录日志 =====
  getLoginLogs(page = 1, size = 20, username, result) {
    return request.get('/admin/login-logs', { params: { page, size, username: username || undefined, result: result || undefined } })
  }
}
