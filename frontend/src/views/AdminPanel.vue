<template>
  <div class="admin-panel">
    <el-tabs v-model="activeTab" class="admin-tabs">
      <!-- ===== 知识库管理 ===== -->
      <el-tab-pane label="知识库管理" name="knowledge">
        <div class="tab-header">
          <el-button type="primary" @click="showKnowledgeDialog()">新建知识条目</el-button>
          <el-button type="warning" :icon="Refresh" @click="rebuildWiki" :loading="rebuilding">重建Wiki</el-button>
          <el-input v-model="knowledgeKeyword" placeholder="搜索知识..." style="width: 200px; margin-left: 12px" clearable @input="loadKnowledge" />
        </div>
        <el-table :data="knowledgeList" v-loading="knowledgeLoading" style="margin-top: 12px">
          <el-table-column prop="title" label="标题" />
          <el-table-column prop="authorName" label="作者" width="100" />
          <el-table-column prop="category" label="分类" width="100" />
          <el-table-column prop="position" label="岗位" width="120" />
          <el-table-column prop="difficulty" label="难度" width="80" />
          <el-table-column prop="likeCount" label="点赞" width="80" />
          <el-table-column label="操作" width="200">
            <template #default="{ row }">
              <el-button size="small" type="primary" @click="showKnowledgeDialog(row)">编辑</el-button>
              <el-button size="small" type="danger" @click="deleteKnowledge(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ===== Skill管理 ===== -->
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

      <!-- ===== Wiki知识图谱 ===== -->
      <el-tab-pane label="Wiki知识图谱" name="wiki">
        <el-row :gutter="16" style="margin-bottom: 20px">
          <el-col :span="6">
            <el-card shadow="hover" body-style="padding: 20px">
              <div class="wiki-stat">
                <el-icon :size="28" color="#409eff"><Document /></el-icon>
                <div>
                  <div class="stat-value">{{ wikiStats.totalPages || 0 }}</div>
                  <div class="stat-label">Wiki页面总数</div>
                </div>
              </div>
            </el-card>
          </el-col>
          <el-col :span="6">
            <el-card shadow="hover" body-style="padding: 20px">
              <div class="wiki-stat">
                <el-icon :size="28" color="#67c23a"><Connection /></el-icon>
                <div>
                  <div class="stat-value">{{ wikiStats.totalLinks || 0 }}</div>
                  <div class="stat-label">知识链接数</div>
                </div>
              </div>
            </el-card>
          </el-col>
          <el-col :span="6">
            <el-card shadow="hover" body-style="padding: 20px">
              <div class="wiki-stat">
                <el-icon :size="28" color="#e6a23c"><List /></el-icon>
                <div>
                  <div class="stat-value">{{ wikiStats.totalLogs || 0 }}</div>
                  <div class="stat-label">编译日志数</div>
                </div>
              </div>
            </el-card>
          </el-col>
          <el-col :span="6">
            <el-card shadow="hover" body-style="padding: 20px">
              <div class="wiki-stat">
                <el-icon :size="28" color="#f56c6c"><Histogram /></el-icon>
                <div>
                  <div class="stat-value">{{ wikiSuccessRate }}%</div>
                  <div class="stat-label">编译成功率</div>
                </div>
              </div>
            </el-card>
          </el-col>
        </el-row>

        <el-card style="margin-bottom: 20px">
          <template #header>页面类型分布</template>
          <el-row :gutter="16">
            <el-col :span="6" v-for="item in pageTypeList" :key="item.type">
              <div class="type-stat">
                <el-tag :type="item.tagType" size="large">{{ item.label }}</el-tag>
                <span class="type-count">{{ item.count }} 页</span>
              </div>
            </el-col>
          </el-row>
        </el-card>

        <div style="margin-bottom: 20px">
          <el-button type="primary" size="large" :icon="Refresh" @click="rebuildWiki" :loading="rebuilding">
            重建全部Wiki知识图谱
          </el-button>
        </div>

        <el-card>
          <template #header>编译日志</template>
          <el-table :data="wikiLogs" v-loading="wikiLogLoading">
            <el-table-column prop="operation" label="操作" width="100" />
            <el-table-column prop="targetType" label="目标类型" width="100" />
            <el-table-column prop="targetId" label="目标ID" width="80" />
            <el-table-column prop="detail" label="详情" />
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag v-if="row.status === 'SUCCESS'" type="success">成功</el-tag>
                <el-tag v-else-if="row.status === 'SKIPPED'" type="info">跳过</el-tag>
                <el-tag v-else type="danger">失败</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="createTime" label="时间" width="180" />
          </el-table>
        </el-card>
      </el-tab-pane>

      <!-- ===== 审计日志 ===== -->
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

      <!-- ===== 系统监控 ===== -->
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
      <!-- ===== 用户管理 ===== -->
      <el-tab-pane label="用户管理" name="users">
        <div class="tab-header">
          <el-input v-model="userFilter.keyword" placeholder="搜索用户名/昵称/邮箱" style="width: 220px" clearable @input="loadUsers" />
          <el-select v-model="userFilter.role" placeholder="角色" style="width: 120px; margin-left: 12px" clearable @change="loadUsers">
            <el-option label="普通用户" value="USER" />
            <el-option label="管理员" value="ADMIN" />
          </el-select>
          <el-select v-model="userFilter.status" placeholder="状态" style="width: 120px; margin-left: 12px" clearable @change="loadUsers">
            <el-option label="启用" :value="1" />
            <el-option label="禁用" :value="0" />
          </el-select>
        </div>
        <el-table :data="users" v-loading="usersLoading" style="margin-top: 12px">
          <el-table-column prop="id" label="ID" width="60" />
          <el-table-column prop="username" label="用户名" width="140" />
          <el-table-column prop="nickname" label="昵称" width="120" />
          <el-table-column prop="email" label="邮箱" />
          <el-table-column label="角色" width="100">
            <template #default="{ row }">
              <el-tag :type="row.role === 'ADMIN' ? 'danger' : 'info'">{{ row.role === 'ADMIN' ? '管理员' : '用户' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="interviewCount" label="面试次数" width="90" />
          <el-table-column label="在线" width="90">
            <template #default="{ row }">
              <el-tag v-if="row.online" type="success">在线</el-tag>
              <el-tag v-else type="info">离线</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="注册时间" width="160" />
          <el-table-column label="操作" width="260">
            <template #default="{ row }">
              <el-button size="small" :type="row.status === 1 ? 'warning' : 'success'" @click="toggleUserStatus(row)">{{ row.status === 1 ? '禁用' : '启用' }}</el-button>
              <el-button size="small" @click="toggleUserRole(row)">{{ row.role === 'ADMIN' ? '设为用户' : '设为管理员' }}</el-button>
              <el-button size="small" type="primary" @click="resetPassword(row)">重置密码</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination style="margin-top: 12px; justify-content: flex-end" layout="total, prev, pager, next" :total="usersTotal" :page-size="userFilter.size" v-model:current-page="userFilter.page" @current-change="loadUsers" />
      </el-tab-pane>

      <!-- ===== 在线用户 ===== -->
      <el-tab-pane label="在线用户" name="online">
        <div class="tab-header">
          <el-button :icon="Refresh" @click="loadOnline" :loading="onlineLoading">刷新</el-button>
          <span style="margin-left: 12px; color: #909399; font-size: 13px">30 分钟内有活动即视为在线</span>
        </div>
        <el-table :data="onlineUsers" v-loading="onlineLoading" style="margin-top: 12px">
          <el-table-column prop="userId" label="用户ID" width="90" />
          <el-table-column prop="username" label="用户名" width="140" />
          <el-table-column prop="nickname" label="昵称" width="140" />
          <el-table-column prop="ip" label="IP" width="150" />
          <el-table-column label="登录时间" width="180">
            <template #default="{ row }">{{ formatTime(row.loginTime) }}</template>
          </el-table-column>
          <el-table-column label="最后活跃" width="180">
            <template #default="{ row }">{{ formatTime(row.lastActiveTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="140">
            <template #default="{ row }">
              <el-button size="small" type="danger" @click="kickUser(row)">强制下线</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ===== 登录日志 ===== -->
      <el-tab-pane label="登录日志" name="loginLogs">
        <div class="tab-header">
          <el-input v-model="loginLogFilter.username" placeholder="按用户名筛选" style="width: 200px" clearable @input="loadLoginLogs" />
          <el-select v-model="loginLogFilter.result" placeholder="结果" style="width: 120px; margin-left: 12px" clearable @change="loadLoginLogs">
            <el-option label="成功" value="SUCCESS" />
            <el-option label="失败" value="FAILURE" />
          </el-select>
        </div>
        <el-table :data="loginLogs" v-loading="loginLogLoading" style="margin-top: 12px">
          <el-table-column prop="username" label="用户名" width="140" />
          <el-table-column label="结果" width="90">
            <template #default="{ row }">
              <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'">{{ row.result === 'SUCCESS' ? '成功' : '失败' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="message" label="说明" />
          <el-table-column prop="ip" label="IP" width="140" />
          <el-table-column prop="userAgent" label="设备" width="220" show-overflow-tooltip />
          <el-table-column prop="createTime" label="时间" width="180" />
        </el-table>
        <el-pagination style="margin-top: 12px; justify-content: flex-end" layout="total, prev, pager, next" :total="loginLogTotal" :page-size="loginLogFilter.size" v-model:current-page="loginLogFilter.page" @current-change="loadLoginLogs" />
      </el-tab-pane>
    </el-tabs>

    <!-- ===== Skill Dialog ===== -->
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

    <!-- ===== Knowledge Dialog ===== -->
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
import { ref, reactive, onMounted, computed, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { Document, Connection, List, Histogram, Refresh } from '@element-plus/icons-vue'
import { adminApi } from '../api'

const route = useRoute()
const router = useRouter()

// 支持 /admin/panel?tab=knowledge 直达对应管理页（由分组菜单触发）
const TAB_KEYS = ['knowledge', 'skill', 'wiki', 'audit', 'monitor', 'users', 'online', 'loginLogs']
const activeTab = ref(TAB_KEYS.includes(route.query.tab) ? route.query.tab : 'knowledge')
watch(() => route.query.tab, (t) => {
  if (TAB_KEYS.includes(t)) activeTab.value = t
})
watch(activeTab, (t) => {
  if (route.query.tab !== t) router.replace({ query: { ...route.query, tab: t } })
})

// ===== Skill =====
const skills = ref([])
const skillLoading = ref(false)
const skillFilter = reactive({ status: '' })
const skillDialogVisible = ref(false)
const skillForm = reactive({ name: '', category: '', tags: '', description: '', promptTemplate: '' })

// ===== Knowledge =====
const knowledgeList = ref([])
const knowledgeLoading = ref(false)
const knowledgeKeyword = ref('')
const knowledgeDialogVisible = ref(false)
const knowledgeForm = reactive({ title: '', content: '', tags: '', category: '', position: '', difficulty: 'medium' })

// ===== Wiki =====
const wikiStats = ref({})
const wikiLogs = ref([])
const wikiLogLoading = ref(false)
const rebuilding = ref(false)

// ===== Audit =====
const auditLogs = ref([])
const auditLoading = ref(false)

// ===== System Stats =====
const cacheStats = ref({})
const memoryStats = ref({})
const tokenStats = ref({})
const statsLoading = ref(false)

// ===== 用户管理 =====
const users = ref([])
const usersLoading = ref(false)
const usersTotal = ref(0)
const userFilter = reactive({ page: 1, size: 10, keyword: '', role: '', status: null })

// ===== 在线用户 =====
const onlineUsers = ref([])
const onlineLoading = ref(false)

// ===== 登录日志 =====
const loginLogs = ref([])
const loginLogLoading = ref(false)
const loginLogTotal = ref(0)
const loginLogFilter = reactive({ page: 1, size: 20, username: '', result: '' })

// 新增管理页签按需加载（每次切入刷新；immediate 保证 F5/直达时初始 Tab 也有数据）
watch(activeTab, (t) => {
  if (t === 'users') loadUsers()
  else if (t === 'online') loadOnline()
  else if (t === 'loginLogs') loadLoginLogs()
}, { immediate: true })

const pageTypeList = computed(() => {
  const counts = wikiStats.value.pageTypeCounts || {}
  return [
    { type: 'CONCEPT', label: '知识点', count: counts.CONCEPT || 0, tagType: 'primary' },
    { type: 'QUESTION', label: '面试题', count: counts.QUESTION || 0, tagType: 'success' },
    { type: 'SUMMARY', label: '摘要', count: counts.SUMMARY || 0, tagType: 'warning' },
    { type: 'INDEX', label: '目录', count: counts.INDEX || 0, tagType: 'info' }
  ]
})

const wikiSuccessRate = computed(() => {
  const total = wikiStats.value.totalLogs || 0
  if (total === 0) return 0
  const logs = wikiLogs.value
  const success = logs.filter(l => l.status === 'SUCCESS').length
  return Math.round((success / Math.max(logs.length, 1)) * 100)
})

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
  try { const res = await adminApi.getSkills(1, 50, skillFilter.status || undefined); skills.value = res.data.records || [] } catch {} finally { skillLoading.value = false }
}

async function saveSkill() {
  try {
    if (skillForm.id) { await adminApi.updateSkill(skillForm) } else { await adminApi.createSkill(skillForm) }
    ElMessage.success('Skill保存成功')
    skillDialogVisible.value = false
    resetSkillForm()
    loadSkills()
  } catch { ElMessage.error('保存失败') }
}

async function changeSkillStatus(row) {
  try {
    await adminApi.changeSkillStatus(row.id, getNextStatus(row.status))
    ElMessage.success('状态变更成功')
    loadSkills()
  } catch { ElMessage.error('状态变更失败') }
}

async function deleteSkill(row) {
  // 高风险操作：删除 Skill 必须二次确认并说明影响范围
  try {
    await ElMessageBox.confirm(
      `将永久删除 Skill「${row.name}」（版本 ${row.version}），依赖该 Skill 的功能将不可用，删除后不可恢复。是否继续？`,
      '确认删除 Skill',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  try {
    await adminApi.deleteSkill(row.id)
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
    const res = await adminApi.getKnowledge(1, 50, knowledgeKeyword.value)
    knowledgeList.value = res.data.records || []
  } catch {} finally { knowledgeLoading.value = false }
}

async function saveKnowledge() {
  try {
    if (knowledgeForm.id) { await adminApi.updateKnowledge(knowledgeForm) } else { await adminApi.createKnowledge(knowledgeForm) }
    ElMessage.success('知识条目保存成功，Wiki正在后台编译')
    knowledgeDialogVisible.value = false
    resetKnowledgeForm()
    loadKnowledge()
  } catch { ElMessage.error('保存失败') }
}

async function deleteKnowledge(row) {
  // 高风险操作：删除知识必须二次确认并说明影响范围（含 Wiki 页面）
  try {
    await ElMessageBox.confirm(
      `将永久删除知识条目「${row.title}」，其关联的 Wiki 页面将一并失效，删除后不可恢复。是否继续？`,
      '确认删除知识',
      { confirmButtonText: '确认删除', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  try { await adminApi.deleteKnowledge(row.id); ElMessage.success('删除成功'); loadKnowledge() } catch { ElMessage.error('删除失败') }
}

function showKnowledgeDialog(row) {
  if (row) { Object.assign(knowledgeForm, row) } else { resetKnowledgeForm() }
  knowledgeDialogVisible.value = true
}

function resetKnowledgeForm() { knowledgeForm.id = null; knowledgeForm.title = ''; knowledgeForm.content = ''; knowledgeForm.tags = ''; knowledgeForm.category = ''; knowledgeForm.position = ''; knowledgeForm.difficulty = 'medium' }

async function loadWikiStats() {
  try {
    const res = await adminApi.getWikiStats()
    wikiStats.value = res.data || {}
  } catch {}
}

async function loadWikiLogs() {
  wikiLogLoading.value = true
  try {
    const res = await adminApi.getWikiLogs(1, 20)
    wikiLogs.value = res.data.records || []
  } catch {} finally { wikiLogLoading.value = false }
}

async function rebuildWiki() {
  try {
    await ElMessageBox.confirm(
      '将重新编译所有知识文章为Wiki页面，可能需要几分钟。是否继续？',
      '确认重建Wiki',
      { confirmButtonText: '确定', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  rebuilding.value = true
  try {
    const res = await adminApi.rebuildWiki()
    ElMessage.success(res.data || 'Wiki重建完成')
    loadWikiStats()
    loadWikiLogs()
  } catch { ElMessage.error('Wiki重建失败') } finally { rebuilding.value = false }
}

async function loadAudit() {
  auditLoading.value = true
  try { const res = await adminApi.getAuditLogs(1, 50); auditLogs.value = res.data.records || [] } catch {} finally { auditLoading.value = false }
}

async function loadStats() {
  statsLoading.value = true
  try {
    const [c, m, t] = await Promise.all([adminApi.getCacheStats(), adminApi.getMemoryStats(), adminApi.getTokenStats()])
    cacheStats.value = c.data
    memoryStats.value = m.data
    tokenStats.value = t.data
  } catch {} finally { statsLoading.value = false }
}

// ===== 用户管理 =====
async function loadUsers() {
  usersLoading.value = true
  try {
    const res = await adminApi.getUsers(userFilter.page, userFilter.size, userFilter.keyword, userFilter.role, userFilter.status)
    users.value = res.data.records || []
    usersTotal.value = res.data.total || 0
  } catch { ElMessage.error('用户列表加载失败') } finally { usersLoading.value = false }
}

async function toggleUserStatus(row) {
  const disabling = row.status === 1
  try {
    if (disabling) {
      await ElMessageBox.confirm(
        `禁用后用户「${row.username}」将立即被强制下线且无法登录。是否继续？`,
        '确认禁用用户',
        { confirmButtonText: '确认禁用', cancelButtonText: '取消', type: 'warning' }
      )
    }
    await adminApi.updateUserStatus(row.id, disabling ? 0 : 1)
    ElMessage.success(disabling ? '已禁用并强制下线' : '已启用')
    loadUsers()
  } catch (e) {
    if (e !== 'cancel' && e?.message !== 'cancel') ElMessage.error(e?.response?.data?.message || '操作失败')
  }
}

async function toggleUserRole(row) {
  const toAdmin = row.role !== 'ADMIN'
  try {
    await ElMessageBox.confirm(
      `将把用户「${row.username}」${toAdmin ? '提升为管理员（将获得全部管理权限）' : '降级为普通用户（将失去管理权限）'}。是否继续？`,
      '确认变更角色',
      { confirmButtonText: '确认', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  try {
    await adminApi.updateUserRole(row.id, toAdmin ? 'ADMIN' : 'USER')
    ElMessage.success('角色已更新')
    loadUsers()
  } catch { ElMessage.error('角色变更失败') }
}

async function resetPassword(row) {
  try {
    const { value } = await ElMessageBox.prompt(
      `为用户「${row.username}」设置新密码（留空则自动生成随机密码，重置后该用户将被强制下线）：`,
      '重置密码',
      { confirmButtonText: '确认重置', cancelButtonText: '取消', inputPlaceholder: '留空自动生成，至少6位', inputType: 'text' }
    )
    const res = await adminApi.resetUserPassword(row.id, value || undefined)
    if (res.data.generated) {
      ElMessageBox.alert(`随机新密码：${res.data.password}（仅本次显示，请立即告知用户）`, '重置成功', { confirmButtonText: '已记录' })
    } else {
      ElMessage.success('密码已重置')
    }
  } catch (e) {
    if (e !== 'cancel' && e?.message !== 'cancel') ElMessage.error(e?.response?.data?.message || '重置失败')
  }
}

// ===== 在线用户 =====
async function loadOnline() {
  onlineLoading.value = true
  try {
    const res = await adminApi.getOnlineUsers()
    onlineUsers.value = res.data || []
  } catch { ElMessage.error('在线用户加载失败') } finally { onlineLoading.value = false }
}

async function kickUser(row) {
  try {
    await ElMessageBox.confirm(
      `将强制用户「${row.username}」下线，其下一次请求将被拒绝，需要重新登录。是否继续？`,
      '确认强制下线',
      { confirmButtonText: '确认下线', cancelButtonText: '取消', type: 'warning' }
    )
  } catch { return }
  try {
    await adminApi.kickOnlineUser(row.userId)
    ElMessage.success('已强制下线')
    loadOnline()
  } catch { ElMessage.error('操作失败') }
}

// ===== 登录日志 =====
async function loadLoginLogs() {
  loginLogLoading.value = true
  try {
    const res = await adminApi.getLoginLogs(loginLogFilter.page, loginLogFilter.size, loginLogFilter.username, loginLogFilter.result)
    loginLogs.value = res.data.records || []
    loginLogTotal.value = res.data.total || 0
  } catch { ElMessage.error('登录日志加载失败') } finally { loginLogLoading.value = false }
}

function formatTime(ts) {
  if (!ts) return '-'
  const d = new Date(Number(ts))
  const p = (n) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

onMounted(() => {
  loadKnowledge()
  loadSkills()
  loadWikiStats()
  loadWikiLogs()
  loadAudit()
  loadStats()
})
</script>

<style scoped>
.admin-panel {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}
.tab-header { display: flex; align-items: center; }
.wiki-stat { display: flex; align-items: center; gap: 16px; }
.stat-value { font-size: 28px; font-weight: 700; color: #1e293b; }
.stat-label { font-size: 13px; color: #94a3b8; margin-top: 4px; }
.type-stat { display: flex; align-items: center; gap: 12px; }
.type-count { font-size: 18px; font-weight: 700; color: #1e293b; }

/* 管理面板标签页轻量化 */
.admin-panel :deep(.el-tabs__item) {
  font-size: 15px;
}
.admin-panel :deep(.el-tabs__item.is-active) {
  font-weight: 600;
}
</style>