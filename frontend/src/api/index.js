import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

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
        ElMessage.error(res.message || '请求失败')
        return Promise.reject(new Error(res.message || '请求失败'))
      }
      return res
    },
    error => {
      const config = error.config
      if (error.response && error.response.status === 401) {
        sessionStorage.removeItem('token')
        sessionStorage.removeItem('userInfo')
        ElMessage.warning('登录已过期，请重新登录')
        router.push('/login')
      } else if (error.response && error.response.status >= 500 && config && !config.__retried) {
        // 5xx服务器错误自动重试一次
        config.__retried = true
        return instance(config)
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
  }
}
