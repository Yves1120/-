<template>
  <div class="admin-dashboard">
    <div class="page-header">
      <h2>管理概览</h2>
      <p>系统级运行数据总览，个人面试业务请进入用户端</p>
    </div>

    <!-- 加载失败/权限不足：显示错误与重试入口，不允许静默空白 -->
    <el-result
      v-if="loadError"
      :icon="loadError.status === 403 ? 'warning' : 'error'"
      :title="loadError.status === 403 ? '权限不足' : '数据加载失败'"
      :sub-title="loadError.message || '请稍后重试'"
    >
      <template #extra>
        <el-button type="primary" @click="loadAll">重试</el-button>
      </template>
    </el-result>

    <template v-else>
      <el-row :gutter="16" v-loading="loading">
        <!-- Wiki 知识图谱 -->
        <el-col :span="6" v-for="card in wikiCards" :key="card.label">
          <el-card shadow="hover" body-style="padding: 20px">
            <div class="stat-card">
              <el-icon :size="28" :color="card.color"><component :is="card.icon" /></el-icon>
              <div>
                <div class="stat-value">{{ card.value ?? 0 }}</div>
                <div class="stat-label">{{ card.label }}</div>
              </div>
            </div>
          </el-card>
        </el-col>
      </el-row>

      <el-row :gutter="16" style="margin-top: 16px" v-loading="loading">
        <!-- 缓存统计 -->
        <el-col :span="8">
          <el-card>
            <template #header>缓存统计</template>
            <div v-if="isEmpty(cacheStats) && !loading" class="empty-tip">暂无缓存数据</div>
            <template v-else>
              <p>条目数: {{ cacheStats.currentSize ?? 0 }}</p>
              <p>总请求: {{ cacheStats.totalGets ?? 0 }}</p>
              <p>命中率: {{ cacheStats.hitRate ?? '0%' }}</p>
            </template>
          </el-card>
        </el-col>
        <!-- 记忆统计 -->
        <el-col :span="8">
          <el-card>
            <template #header>记忆统计</template>
            <div v-if="isEmpty(memoryStats) && !loading" class="empty-tip">暂无会话记忆数据</div>
            <template v-else>
              <p>活跃会话: {{ memoryStats.activeSessions ?? 0 }}</p>
              <p>短记忆消息: {{ memoryStats.totalShortMessages ?? 0 }}</p>
              <p>长记忆消息: {{ memoryStats.totalLongMessages ?? 0 }}</p>
            </template>
          </el-card>
        </el-col>
        <!-- Token 统计（管理员视角 = 全站） -->
        <el-col :span="8">
          <el-card>
            <template #header>Token 统计（全站）</template>
            <div v-if="isEmpty(tokenStats) && !loading" class="empty-tip">暂无 Token 调用数据</div>
            <template v-else>
              <p>调用次数: {{ tokenStats.totalCalls ?? 0 }}</p>
              <p>总 Token: {{ tokenStats.totalTokens ?? 0 }}</p>
              <p>预估费用: {{ tokenStats.estimatedCost ?? '$0.0000' }}</p>
            </template>
          </el-card>
        </el-col>
      </el-row>

      <!-- 最近审计日志 -->
      <el-card style="margin-top: 16px">
        <template #header>
          <div class="audit-header">
            <span>最近审计日志</span>
            <el-button link type="primary" @click="router.push('/admin/panel?tab=audit')">查看全部</el-button>
          </div>
        </template>
        <el-empty v-if="!loading && recentAudit.length === 0" description="暂无审计记录" :image-size="60" />
        <el-table v-else :data="recentAudit" v-loading="loading" size="small">
          <el-table-column prop="username" label="用户" width="120" />
          <el-table-column prop="operation" label="操作" />
          <el-table-column prop="result" label="结果" width="100">
            <template #default="{ row }">
              <el-tag :type="row.result === 'SUCCESS' ? 'success' : 'danger'" size="small">{{ row.result }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="clientIp" label="IP" width="150" />
          <el-table-column prop="createTime" label="时间" width="170" />
        </el-table>
      </el-card>
    </template>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { Document, Connection, List, DataBoard } from '@element-plus/icons-vue'
import { adminApi } from '@/api'

const router = useRouter()

const loading = ref(false)
const loadError = ref(null)

const wikiStats = ref({})
const cacheStats = ref({})
const memoryStats = ref({})
const tokenStats = ref({})
const recentAudit = ref([])

const wikiCards = ref([])

function isEmpty(obj) {
  return !obj || Object.keys(obj).length === 0
}

async function loadAll() {
  loading.value = true
  loadError.value = null
  try {
    const [w, c, m, t, a] = await Promise.all([
      adminApi.getWikiStats(),
      adminApi.getCacheStats(),
      adminApi.getMemoryStats(),
      adminApi.getTokenStats(),
      adminApi.getAuditLogs(1, 10).catch(() => ({ data: { records: [] } }))
    ])
    wikiStats.value = w.data || {}
    cacheStats.value = c.data || {}
    memoryStats.value = m.data || {}
    tokenStats.value = t.data || {}
    recentAudit.value = a.data?.records || []

    wikiCards.value = [
      { label: 'Wiki 页面总数', value: wikiStats.value.totalPages, color: '#6366f1', icon: Document },
      { label: '知识链接数', value: wikiStats.value.totalLinks, color: '#10b981', icon: Connection },
      { label: '编译日志数', value: wikiStats.value.totalLogs, color: '#f59e0b', icon: List },
      { label: '页面类型数', value: Object.keys(wikiStats.value.pageTypeCounts || {}).length, color: '#8b5cf6', icon: DataBoard }
    ]
  } catch (err) {
    loadError.value = {
      status: err?.response?.status,
      message: err?.response?.data?.message || err?.message
    }
  } finally {
    loading.value = false
  }
}

onMounted(loadAll)
</script>

<style scoped>
.admin-dashboard {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.page-header {
  margin-bottom: 20px;
}

.page-header h2 {
  margin: 0 0 4px;
  color: #1e293b;
  position: relative;
  padding-left: 14px;
}

.page-header h2::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 5px;
  height: 22px;
  border-radius: 3px;
  background: linear-gradient(180deg, #6366f1, #8b5cf6);
}

.page-header p {
  margin: 0;
  color: #94a3b8;
  font-size: 13px;
}

.stat-card {
  display: flex;
  align-items: center;
  gap: 16px;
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

.audit-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.empty-tip {
  color: #94a3b8;
  font-size: 13px;
  text-align: center;
  padding: 12px 0;
}
</style>
