<template>
  <div class="start-interview">
    <el-card>
      <template #header>
        <span>开始面试</span>
      </template>
      <el-form :model="form" label-width="100px" style="max-width: 500px; margin: 0 auto">
        <el-form-item label="面试岗位" required>
          <el-select v-model="form.positionId" placeholder="请选择岗位" style="width: 100%">
            <el-option
              v-for="pos in positions"
              :key="pos.id"
              :label="pos.name"
              :value="pos.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="难度">
          <el-radio-group v-model="form.difficulty">
            <el-radio value="EASY">简单</el-radio>
            <el-radio value="MEDIUM">中等</el-radio>
            <el-radio value="HARD">困难</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="关联简历">
          <el-select v-model="form.resumeId" placeholder="可选择已有简历（可选）" style="width: 100%" clearable>
            <el-option
              v-for="resume in resumes"
              :key="resume.id"
              :label="resume.fileName"
              :value="resume.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item>
          <el-button type="primary" size="large" @click="startInterview" :loading="loading">
            开始面试
          </el-button>
          <el-button type="success" size="large" @click="startAgentInterview" :loading="agentLoading">
            🤖 Agent智能面试
          </el-button>
        </el-form-item>
      </el-form>
    </el-card>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import { useRouter, useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { positionApi, resumeApi, interviewApi, agentAPI } from '@/api'

const router = useRouter()
const route = useRoute()
const loading = ref(false)
const agentLoading = ref(false)
const positions = ref([])
const resumes = ref([])
const form = reactive({
  positionId: null,
  difficulty: 'MEDIUM',
  resumeId: null
})

async function loadData() {
  try {
    let posData = []
    let resumeData = []
    try {
      const posRes = await positionApi.getList()
      posData = posRes.data || []
    } catch { /* ignore */ }
    try {
      const resumeRes = await resumeApi.getList()
      resumeData = resumeRes.data || []
    } catch { /* ignore */ }
    positions.value = posData
    resumes.value = resumeData
  } catch {
    ElMessage.error('加载数据失败')
  }
}

async function startInterview() {
  if (!form.positionId) {
    ElMessage.warning('请选择面试岗位')
    return
  }
  loading.value = true
  try {
    const res = await interviewApi.start(form)
    ElMessage.success('面试开始！')
    router.push(`/interview/${res.data.id}`)
  } finally {
    loading.value = false
  }
}

async function startAgentInterview() {
  if (!form.positionId) {
    ElMessage.warning('请选择面试岗位')
    return
  }
  agentLoading.value = true
  try {
    const selectedPos = positions.value.find(p => p.id === form.positionId)
    router.push({
      path: '/agent-interview',
      query: {
        positionId: form.positionId,
        positionName: selectedPos ? selectedPos.name : '',
        difficulty: form.difficulty,
        resumeId: form.resumeId || ''
      }
    })
  } finally {
    agentLoading.value = false
  }
}

onMounted(() => {
  loadData()
  if (route.query.mode === 'agent') {
    form.difficulty = 'MEDIUM'
  }
})
</script>

<style scoped>
.start-interview {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.start-interview :deep(.el-card) {
  max-width: 640px;
  margin: 24px auto;
}

.start-interview :deep(.el-card__header) {
  text-align: center;
  font-size: 17px;
  font-weight: 600;
  color: #1e293b;
  padding: 18px;
}

.start-interview :deep(.el-card__body) {
  padding: 32px 24px;
}

.start-interview :deep(.el-radio) {
  margin-right: 20px;
}
</style>
