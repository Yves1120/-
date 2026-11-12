<template>
  <div class="user-profile">
    <el-row :gutter="20" style="margin-bottom: 20px">
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #6366f1, #8b5cf6)">
              <el-icon :size="20" color="#fff"><Odometer /></el-icon>
            </div>
            <div>
              <div class="stat-value">{{ myInterviewCount }}</div>
              <div class="stat-label">面试次数</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #10b981, #14b8a6)">
              <el-icon :size="20" color="#fff"><Cpu /></el-icon>
            </div>
            <div>
              <div class="stat-value">{{ mySkillCount }}</div>
              <div class="stat-label">我的Skill</div>
            </div>
          </div>
        </el-card>
      </el-col>
      <el-col :span="8">
        <el-card shadow="hover">
          <div class="stat-card">
            <div class="stat-icon" style="background: linear-gradient(135deg, #f59e0b, #f97316)">
              <el-icon :size="20" color="#fff"><Reading /></el-icon>
            </div>
            <div>
              <div class="stat-value">{{ myKnowledgeCount }}</div>
              <div class="stat-label">知识贡献</div>
            </div>
          </div>
        </el-card>
      </el-col>
    </el-row>

    <el-tabs v-model="activeTab" class="profile-tabs">
      <el-tab-pane label="我的Skill" name="skill">
        <div class="tab-header">
          <el-button type="primary" @click="showSkillDialog()">创建Skill</el-button>
        </div>
        <el-table :data="skills" v-loading="skillLoading" style="margin-top: 12px">
          <el-table-column prop="name" label="名称" />
          <el-table-column prop="category" label="分类" width="100" />
          <el-table-column prop="version" label="版本" width="80" />
          <el-table-column prop="status" label="状态" width="100">
            <template #default="{ row }">
              <el-tag v-if="row.status === 'PUBLISHED'" type="success">已发布</el-tag>
              <el-tag v-else-if="row.status === 'DRAFT'" type="info">草稿</el-tag>
              <el-tag v-else-if="row.status === 'REVIEWING'" type="warning">审核中</el-tag>
              <el-tag v-else type="danger">已停用</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="updateTime" label="更新时间" width="160" />
          <el-table-column label="操作" width="250">
            <template #default="{ row }">
              <el-button size="small" @click="changeSkillStatus(row)">{{ getNextStatusLabel(row.status) }}</el-button>
              <el-button size="small" type="primary" @click="showSkillDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" @click="deleteSkill(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="我的知识" name="knowledge">
        <div class="tab-header">
          <el-button type="primary" @click="showKnowledgeDialog()">新建知识条目</el-button>
        </div>
        <el-table :data="knowledgeList" v-loading="knowledgeLoading" style="margin-top: 12px">
          <el-table-column prop="title" label="标题" />
          <el-table-column prop="category" label="分类" width="100" />
          <el-table-column prop="difficulty" label="难度" width="80" />
          <el-table-column prop="likeCount" label="点赞" width="80" />
          <el-table-column prop="viewCount" label="浏览" width="80" />
          <el-table-column prop="updateTime" label="更新时间" width="160" />
          <el-table-column label="操作" width="200">
            <template #default="{ row }">
              <el-button size="small" type="primary" @click="showKnowledgeDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" @click="deleteKnowledge(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="skillDialogVisible" :title="skillForm.id ? '编辑Skill' : '创建Skill'" width="600px" append-to-body destroy-on-close>
      <el-form :model="skillForm" label-width="80px">
        <el-form-item label="名称"><el-input v-model="skillForm.name" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="skillForm.category" /></el-form-item>
        <el-form-item label="标签"><el-input v-model="skillForm.tags" /></el-form-item>
        <el-form-item label="描述"><el-input v-model="skillForm.description" type="textarea" :rows="3" /></el-form-item>
        <el-form-item label="提示词"><el-input v-model="skillForm.promptTemplate" type="textarea" :rows="6" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="skillDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveSkill">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="knowledgeDialogVisible" :title="knowledgeForm.id ? '编辑知识' : '新建知识'" width="600px" append-to-body destroy-on-close>
      <el-form :model="knowledgeForm" label-width="80px">
        <el-form-item label="标题"><el-input v-model="knowledgeForm.title" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="knowledgeForm.category" /></el-form-item>
        <el-form-item label="岗位"><el-input v-model="knowledgeForm.position" /></el-form-item>
        <el-form-item label="难度">
          <el-select v-model="knowledgeForm.difficulty">
            <el-option label="简单" value="EASY" />
            <el-option label="中等" value="MEDIUM" />
            <el-option label="困难" value="HARD" />
          </el-select>
        </el-form-item>
        <el-form-item label="标签"><el-input v-model="knowledgeForm.tags" /></el-form-item>
        <el-form-item label="内容"><el-input v-model="knowledgeForm.content" type="textarea" :rows="8" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="knowledgeDialogVisible = false">取消</el-button>
        <el-button type="primary" @click="saveKnowledge">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, reactive, onMounted } from 'vue'
import axios from 'axios'
import { ElMessage } from 'element-plus'
import { Odometer, Cpu, Reading } from '@element-plus/icons-vue'

const activeTab = ref('skill')

const myInterviewCount = ref(0)
const mySkillCount = ref(0)
const myKnowledgeCount = ref(0)

const skills = ref([])
const skillLoading = ref(false)
const skillDialogVisible = ref(false)
const skillForm = reactive({ name: '', category: '', tags: '', description: '', promptTemplate: '' })

const knowledgeList = ref([])
const knowledgeLoading = ref(false)
const knowledgeDialogVisible = ref(false)
const knowledgeForm = reactive({ title: '', content: '', tags: '', category: '', position: '', difficulty: 'MEDIUM' })

async function loadMyInterviews() {
  // 仅取面试总次数（total），完整记录在「面试历史」页查看
  try {
    const res = await axios.get('/api/interview/sessions', { params: { page: 1, size: 1 } })
    myInterviewCount.value = res.data.data?.total || 0
  } catch {}
}

function getNextStatusLabel(status) {
  const map = { DRAFT: '提交审核', REVIEWING: '发布', PUBLISHED: '停用', DEPRECATED: '恢复草稿' }
  return map[status] || '操作'
}

function getNextStatus(status) {
  const map = { DRAFT: 'REVIEWING', REVIEWING: 'PUBLISHED', PUBLISHED: 'DEPRECATED', DEPRECATED: 'DRAFT' }
  return map[status] || 'DRAFT'
}

async function loadMySkills() {
  skillLoading.value = true
  try {
    const res = await axios.get('/api/skill/my', { params: { page: 1, size: 50 } })
    skills.value = res.data.data.records || []
    mySkillCount.value = res.data.data.total || 0
  } catch {} finally { skillLoading.value = false }
}

async function saveSkill() {
  try {
    if (skillForm.id) { await axios.put('/api/skill/update', skillForm) } else { await axios.post('/api/skill/create', skillForm) }
    ElMessage.success('Skill保存成功')
    skillDialogVisible.value = false
    resetSkillForm()
    loadMySkills()
  } catch { ElMessage.error('保存失败') }
}

async function changeSkillStatus(row) {
  try {
    await axios.put(`/api/skill/${row.id}/status?status=${getNextStatus(row.status)}`)
    ElMessage.success('状态变更成功')
    loadMySkills()
  } catch { ElMessage.error('状态变更失败') }
}

async function deleteSkill(row) {
  try {
    await axios.delete(`/api/skill/${row.id}`)
    ElMessage.success('删除成功')
    loadMySkills()
  } catch { ElMessage.error('删除失败') }
}

function showSkillDialog(row) {
  if (row) { Object.assign(skillForm, row) } else { resetSkillForm() }
  skillDialogVisible.value = true
}

function resetSkillForm() {
  skillForm.id = null; skillForm.name = ''; skillForm.category = ''; skillForm.tags = ''; skillForm.description = ''; skillForm.promptTemplate = ''
}

async function loadMyKnowledge() {
  knowledgeLoading.value = true
  try {
    const res = await axios.get('/api/knowledge/my', { params: { page: 1, size: 50 } })
    knowledgeList.value = res.data.data.records || []
    myKnowledgeCount.value = res.data.data.total || 0
  } catch {} finally { knowledgeLoading.value = false }
}

async function saveKnowledge() {
  try {
    if (knowledgeForm.id) { await axios.put('/api/knowledge/update', knowledgeForm) } else { await axios.post('/api/knowledge/create', knowledgeForm) }
    ElMessage.success('知识条目保存成功')
    knowledgeDialogVisible.value = false
    resetKnowledgeForm()
    loadMyKnowledge()
  } catch { ElMessage.error('保存失败') }
}

async function deleteKnowledge(row) {
  try {
    await axios.delete(`/api/knowledge/${row.id}`)
    ElMessage.success('删除成功')
    loadMyKnowledge()
  } catch { ElMessage.error('删除失败') }
}

function showKnowledgeDialog(row) {
  if (row) { Object.assign(knowledgeForm, row) } else { resetKnowledgeForm() }
  knowledgeDialogVisible.value = true
}

function resetKnowledgeForm() {
  knowledgeForm.id = null; knowledgeForm.title = ''; knowledgeForm.content = ''; knowledgeForm.tags = ''; knowledgeForm.category = ''; knowledgeForm.position = ''; knowledgeForm.difficulty = 'MEDIUM'
}

onMounted(() => {
  loadMySkills()
  loadMyKnowledge()
  loadMyInterviews()
})
</script>

<style scoped>
.user-profile {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.tab-header {
  display: flex;
  align-items: center;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 16px;
}

.stat-icon {
  width: 48px;
  height: 48px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: 0 6px 14px rgba(99, 102, 241, 0.2);
}

.stat-value {
  font-size: 28px;
  font-weight: 700;
  color: #1e293b;
}

.stat-label {
  font-size: 13px;
  color: #94a3b8;
  margin-top: 4px;
}

.profile-tabs :deep(.el-tabs__item) {
  font-size: 15px;
}

.profile-tabs :deep(.el-tabs__item.is-active) {
  font-weight: 600;
}
</style>
