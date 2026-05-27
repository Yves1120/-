<template>
  <div class="admin-panel">
    <el-tabs v-model="activeTab" type="border-card">
      <el-tab-pane label="Skill管理" name="skill">
        <div class="tab-header">
          <el-button type="primary" @click="showSkillDialog()">创建Skill</el-button>
          <el-select v-model="skillFilter.status" placeholder="状态筛选" style="width: 120px; margin-left: 12px" clearable @change="loadSkills">
            <el-option label="草稿" value="DRAFT" />
            <el-option label="审核中" value="REVIEWING" />
            <el-option label="已发布" value="PUBLISHED" />
            <el-option label="已停用" value="DEPRECATED" />
          </el-select>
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
          <el-table-column label="操作" width="300">
            <template #default="{ row }">
              <el-button size="small" @click="changeSkillStatus(row)">{{ getNextStatusLabel(row.status) }}</el-button>
              <el-button size="small" type="primary" @click="showSkillDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" @click="deleteSkill(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="知识库" name="knowledge">
        <div class="tab-header">
          <el-button type="primary" @click="showKnowledgeDialog()">新建知识条目</el-button>
          <el-input v-model="knowledgeKeyword" placeholder="搜索知识..." style="width: 200px; margin-left: 12px" clearable @input="loadKnowledge" />
        </div>
        <el-table :data="knowledgeList" v-loading="knowledgeLoading" style="margin-top: 12px">
          <el-table-column prop="title" label="标题" />
          <el-table-column prop="authorName" label="作者" width="100" />
          <el-table-column prop="category" label="分类" width="100" />
          <el-table-column prop="likeCount" label="点赞" width="80" />
          <el-table-column label="操作" width="200">
            <template #default="{ row }">
              <el-button size="small" @click="viewKnowledge(row)">查看</el-button>
              <el-button size="small" type="primary" @click="showKnowledgeDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" @click="deleteKnowledge(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="审计日志" name="audit">
        <el-table :data="auditLogs" v-loading="auditLoading">
          <el-table-column prop="username" label="用户" width="100" />
          <el-table-column prop="operation" label="操作" />
          <el-table-column prop="result" label="结果" width="80">
            <template #default="{ row }">
              <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'">{{ row.result }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="clientIp" label="IP" width="140" />
          <el-table-column prop="createTime" label="时间" width="160" />
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="系统监控" name="monitor">
        <el-row :gutter="20">
          <el-col :span="8">
            <el-card>
              <template #header>缓存统计</template>
              <div v-loading="statsLoading">
                <p>总请求: {{ cacheStats.totalGets }}</p>
                <p>命中: {{ cacheStats.hitGets }}</p>
                <p>命中率: {{ cacheStats.hitRate }}</p>
                <p>条目数: {{ cacheStats.currentSize }}</p>
              </div>
            </el-card>
          </el-col>
          <el-col :span="8">
            <el-card>
              <template #header>记忆统计</template>
              <div v-loading="statsLoading">
                <p>活跃会话: {{ memoryStats.activeSessions }}</p>
                <p>短记忆消息: {{ memoryStats.totalShortMessages }}</p>
                <p>长记忆消息: {{ memoryStats.totalLongMessages }}</p>
              </div>
            </el-card>
          </el-col>
          <el-col :span="8">
            <el-card>
              <template #header>Token统计</template>
              <div v-loading="statsLoading">
                <p>调用次数: {{ tokenStats.totalCalls }}</p>
                <p>总Token: {{ tokenStats.totalTokens }}</p>
                <p>缓存命中: {{ tokenStats.cacheHitRate }}</p>
                <p>预估费用: {{ tokenStats.estimatedCost }}</p>
              </div>
            </el-card>
          </el-col>
        </el-row>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="skillDialogVisible" :title="skillForm.id ? '编辑Skill' : '创建Skill'" width="600px">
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

    <el-dialog v-model="knowledgeDialogVisible" :title="knowledgeForm.id ? '编辑知识' : '新建知识'" width="600px">
      <el-form :model="knowledgeForm" label-width="80px">
        <el-form-item label="标题"><el-input v-model="knowledgeForm.title" /></el-form-item>
        <el-form-item label="分类"><el-input v-model="knowledgeForm.category" /></el-form-item>
        <el-form-item label="岗位"><el-input v-model="knowledgeForm.position" /></el-form-item>
        <el-form-item label="难度"><el-select v-model="knowledgeForm.difficulty"><el-option label="简单" value="easy" /><el-option label="中等" value="medium" /><el-option label="困难" value="hard" /></el-select></el-form-item>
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

const activeTab = ref('skill')

const skills = ref([])
const skillLoading = ref(false)
const skillFilter = reactive({ status: '' })
const skillDialogVisible = ref(false)
const skillForm = reactive({ name: '', category: '', tags: '', description: '', promptTemplate: '' })

const knowledgeList = ref([])
const knowledgeLoading = ref(false)
const knowledgeKeyword = ref('')
const knowledgeDialogVisible = ref(false)
const knowledgeForm = reactive({ title: '', content: '', tags: '', category: '', position: '', difficulty: 'medium' })

const auditLogs = ref([])
const auditLoading = ref(false)

const cacheStats = ref({})
const memoryStats = ref({})
const tokenStats = ref({})
const statsLoading = ref(false)

function getNextStatusLabel(status) {
  const map = { DRAFT: '提交审核', REVIEWING: '发布', PUBLISHED: '停用', DEPRECATED: '恢复草稿' }
  return map[status] || '操作'
}

function getNextStatus(status) {
  const map = { DRAFT: 'REVIEWING', REVIEWING: 'PUBLISHED', PUBLISHED: 'DEPRECATED', DEPRECATED: 'DRAFT' }
  return map[status] || 'DRAFT'
}

async function loadSkills() {
  skillLoading.value = true
  try { const res = await axios.get('/api/skill/list', { params: { page: 1, size: 50, status: skillFilter.status || undefined } }); skills.value = res.data.data.records || [] } catch {} finally { skillLoading.value = false }
}

async function saveSkill() {
  try {
    if (skillForm.id) { await axios.put('/api/skill/update', skillForm) } else { await axios.post('/api/skill/create', skillForm) }
    ElMessage.success('Skill保存成功')
    skillDialogVisible.value = false
    resetSkillForm()
    loadSkills()
  } catch { ElMessage.error('保存失败') }
}

async function changeSkillStatus(row) {
  try {
    await axios.put(`/api/skill/${row.id}/status?status=${getNextStatus(row.status)}`)
    ElMessage.success('状态变更成功')
    loadSkills()
  } catch { ElMessage.error('状态变更失败') }
}

async function deleteSkill(row) {
  try {
    await axios.delete(`/api/skill/${row.id}`)
    ElMessage.success('删除成功')
    loadSkills()
  } catch { ElMessage.error('删除失败') }
}

function showSkillDialog(row) {
  if (row) { Object.assign(skillForm, row) } else { resetSkillForm() }
  skillDialogVisible.value = true
}

function resetSkillForm() { skillForm.id = null; skillForm.name = ''; skillForm.category = ''; skillForm.tags = ''; skillForm.description = ''; skillForm.promptTemplate = '' }

async function loadKnowledge() {
  knowledgeLoading.value = true
  try {
    const res = await axios.get('/api/knowledge/list', { params: { page: 1, size: 50, keyword: knowledgeKeyword.value } })
    knowledgeList.value = res.data.data.records || []
  } catch {} finally { knowledgeLoading.value = false }
}

async function saveKnowledge() {
  try {
    if (knowledgeForm.id) { await axios.put('/api/knowledge/update', knowledgeForm) } else { await axios.post('/api/knowledge/create', knowledgeForm) }
    ElMessage.success('知识条目保存成功')
    knowledgeDialogVisible.value = false
    resetKnowledgeForm()
    loadKnowledge()
  } catch { ElMessage.error('保存失败') }
}

async function deleteKnowledge(row) {
  try { await axios.delete(`/api/knowledge/${row.id}`); ElMessage.success('删除成功'); loadKnowledge() } catch { ElMessage.error('删除失败') }
}

function showKnowledgeDialog(row) {
  if (row) { Object.assign(knowledgeForm, row) } else { resetKnowledgeForm() }
  knowledgeDialogVisible.value = true
}

function resetKnowledgeForm() { knowledgeForm.id = null; knowledgeForm.title = ''; knowledgeForm.content = ''; knowledgeForm.tags = ''; knowledgeForm.category = ''; knowledgeForm.position = ''; knowledgeForm.difficulty = 'medium' }

async function loadAudit() {
  auditLoading.value = true
  try { const res = await axios.get('/api/audit/logs', { params: { page: 1, size: 50 } }); auditLogs.value = res.data.data.records || [] } catch {} finally { auditLoading.value = false }
}

async function loadStats() {
  statsLoading.value = true
  try {
    const [c, m, t] = await Promise.all([
      axios.get('/api/system/cache-stats'),
      axios.get('/api/system/memory-stats'),
      axios.get('/api/system/token-stats')
    ])
    cacheStats.value = c.data.data
    memoryStats.value = m.data.data
    tokenStats.value = t.data.data
  } catch {} finally { statsLoading.value = false }
}

function viewKnowledge(row) { ElMessage.info('标题: ' + row.title + '\n内容: ' + (row.content || '').substring(0, 200) + '...') }

onMounted(() => {
  loadSkills()
  loadKnowledge()
  loadAudit()
  loadStats()
})
</script>

<style scoped>
.admin-panel { padding: 20px; }
.tab-header { display: flex; align-items: center; }
</style>
