import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

const request = axios.create({
  baseURL: '/api',
  timeout: 60000
})

request.interceptors.request.use(
  config => {
    const token = sessionStorage.getItem('token')
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  error => Promise.reject(error)
)

request.interceptors.response.use(
  response => {
    const res = response.data
    if (res.code !== 200) {
      ElMessage.error(res.message || '请求失败')
      return Promise.reject(new Error(res.message || '请求失败'))
    }
    return res
  },
  error => {
    if (error.response && error.response.status === 401) {
      sessionStorage.removeItem('token')
      sessionStorage.removeItem('userInfo')
      ElMessage.warning('登录已过期，请重新登录')
      router.push('/login')
    } else {
      ElMessage.error(error.message || '网络错误')
    }
    return Promise.reject(error)
  }
)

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
    return request.post('/interview/start', data)
  },
  getQuestion(sessionId) {
    return request.get(`/interview/session/${sessionId}/question`)
  },
  submitAnswer(sessionId, answer) {
    return request.post(`/interview/session/${sessionId}/answer`, { answer })
  },
  finish(sessionId) {
    return request.post(`/interview/session/${sessionId}/finish`)
  },
  getSessions() {
    return request.get('/interview/sessions')
  },
  getSession(id) {
    return request.get(`/interview/session/${id}`)
  },
  getRecords(sessionId) {
    return request.get(`/interview/session/${sessionId}/records`)
  },
  deleteSession(id) {
    return request.delete(`/interview/session/${id}`)
  }
}

export const agentAPI = {
  startInterview(data) {
    return request.post('/agent/interview/start', data)
  },
  chat(sessionId, message) {
    return request.post('/agent/interview/message', { sessionId, message })
  },
  submitCode(sessionId, code, language) {
    return request.post('/agent/interview/code', { sessionId, code, language })
  },
  getHistory(sessionId) {
    return request.get('/agent/interview/history', { params: { sessionId } })
  },
  finishInterview(sessionId) {
    return request.post('/agent/interview/finish', { sessionId })
  }
}
