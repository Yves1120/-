<template>
  <div class="resume-page">
    <el-card>
      <template #header>
        <div class="card-header">
          <span>简历管理</span>
          <el-button type="primary" @click="showUpload = true">
            <el-icon><Upload /></el-icon>
            上传简历
          </el-button>
        </div>
      </template>
      <el-table :data="resumes" v-loading="loading">
        <el-table-column prop="fileName" label="文件名" />
        <el-table-column prop="fileType" label="类型" width="100" />
        <el-table-column prop="fileSize" label="大小" width="120">
          <template #default="{ row }">
            {{ formatSize(row.fileSize) }}
          </template>
        </el-table-column>
        <el-table-column prop="score" label="评分" width="100">
          <template #default="{ row }">
            <el-tag v-if="row.score" :type="getScoreType(row.score)">
              {{ row.score }} 分
            </el-tag>
            <span v-else>-</span>
          </template>
        </el-table-column>
        <el-table-column prop="createTime" label="上传时间" />
        <el-table-column label="操作" width="250">
          <template #default="{ row }">
            <el-button link type="primary" @click="analyzeResume(row)" :loading="row.id === analyzingId">
              AI分析
            </el-button>
            <el-button link @click="viewAnalysis(row)">查看分析</el-button>
            <el-button link type="danger" @click="deleteResume(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && resumes.length === 0" description="暂无简历，点击上传" />
    </el-card>

    <el-dialog v-model="showUpload" title="上传简历" width="500px" append-to-body destroy-on-close>
      <el-upload
        ref="uploadRef"
        drag
        :auto-upload="false"
        :on-change="handleFileChange"
        :limit="1"
        accept=".pdf,.docx"
      >
        <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
        <div class="el-upload__text">将文件拖到此处，或<em>点击上传</em></div>
        <template #tip>
          <div class="el-upload__tip">只能上传 PDF 或 Word 文档</div>
        </template>
      </el-upload>
      <template #footer>
        <el-button @click="showUpload = false">取消</el-button>
        <el-button type="primary" @click="handleUpload" :loading="uploading">
          上传
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="showAnalysis" title="AI简历分析" width="600px" append-to-body>
      <template v-if="currentAnalysis">
        <div class="analysis-score">
          <span class="label">综合评分：</span>
          <el-tag :type="getScoreType(currentAnalysis.score)" size="large">
            {{ currentAnalysis.score }} 分
          </el-tag>
        </div>

        <div class="analysis-section" v-if="currentAnalysis.strengths && currentAnalysis.strengths.length">
          <h4>✅ 简历优点</h4>
          <ul>
            <li v-for="(item, index) in currentAnalysis.strengths" :key="'s' + index">
              {{ item }}
            </li>
          </ul>
        </div>

        <div class="analysis-section" v-if="currentAnalysis.weaknesses && currentAnalysis.weaknesses.length">
          <h4>⚠️ 需要改进</h4>
          <ul>
            <li v-for="(item, index) in currentAnalysis.weaknesses" :key="'w' + index">
              {{ item }}
            </li>
          </ul>
        </div>

        <div class="analysis-section" v-if="currentAnalysis.suggestions">
          <h4>💡 改进建议</h4>
          <p>{{ currentAnalysis.suggestions }}</p>
        </div>
      </template>
      <template #footer>
        <el-button @click="showAnalysis = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { resumeApi } from '@/api'
import { getScoreType } from '@/utils/score'

const loading = ref(false)
const uploading = ref(false)
const showUpload = ref(false)
const showAnalysis = ref(false)
const analyzingId = ref(null)
const uploadRef = ref()
const selectedFile = ref(null)
const resumes = ref([])
const currentAnalysis = ref(null)

async function loadResumes() {
  loading.value = true
  try {
    const res = await resumeApi.getList()
    resumes.value = res.data || []
  } finally {
    loading.value = false
  }
}

function handleFileChange(file) {
  selectedFile.value = file.raw
}

async function handleUpload() {
  if (!selectedFile.value) {
    ElMessage.warning('请选择文件')
    return
  }
  uploading.value = true
  try {
    await resumeApi.upload(selectedFile.value)
    ElMessage.success('上传成功')
    showUpload.value = false
    selectedFile.value = null
    uploadRef.value?.clearFiles()
    loadResumes()
  } finally {
    uploading.value = false
  }
}

async function analyzeResume(row) {
  analyzingId.value = row.id
  try {
    const res = await resumeApi.analyze(row.id)
    currentAnalysis.value = res.data
    showAnalysis.value = true
    ElMessage.success('分析完成')
    loadResumes()
  } catch {
    ElMessage.warning('分析失败，请稍后重试')
  } finally {
    analyzingId.value = null
  }
}

function viewAnalysis(row) {
  if (!row.aiAnalysis) {
    ElMessage.info('请先进行AI分析')
    return
  }
  try {
    const parsed = JSON.parse(row.aiAnalysis)
    currentAnalysis.value = {
      score: parsed.score || 0,
      strengths: parsed.strengths || [],
      weaknesses: parsed.weaknesses || [],
      suggestions: parsed.suggestions || ''
    }
    showAnalysis.value = true
  } catch {
    ElMessage.warning('分析数据格式异常，请重新分析')
  }
}

async function deleteResume(row) {
  try {
    await ElMessageBox.confirm('确定要删除这份简历吗？', '提示', {
      confirmButtonText: '确定',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await resumeApi.delete(row.id)
    ElMessage.success('删除成功')
    loadResumes()
  } catch {
  }
}

function formatSize(bytes) {
  if (!bytes) return '-'
  const sizes = ['B', 'KB', 'MB', 'GB']
  const i = Math.floor(Math.log(bytes) / Math.log(1024))
  return `${(bytes / Math.pow(1024, i)).toFixed(2)} ${sizes[i]}`
}

onMounted(loadResumes)
</script>

<style scoped>
.resume-page {
  padding: 24px;
  animation: ic-fade-up 0.45s ease both;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.card-header span {
  font-size: 16px;
  font-weight: 600;
  color: #1e293b;
  position: relative;
  padding-left: 12px;
}

.card-header span::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  transform: translateY(-50%);
  width: 4px;
  height: 16px;
  border-radius: 2px;
  background: linear-gradient(180deg, #6366f1, #8b5cf6);
}

.analysis-score {
  text-align: center;
  margin-bottom: 20px;
  padding: 18px;
  background: linear-gradient(135deg, #eef0fe, #f5f3ff);
  border-radius: 12px;
}

.analysis-score .label {
  font-size: 16px;
  color: #334155;
  margin-right: 8px;
}

.analysis-section {
  margin-bottom: 20px;
}

.analysis-section h4 {
  margin: 0 0 8px 0;
  padding-bottom: 6px;
  border-bottom: 1px solid #eef0f6;
  color: #1e293b;
}

.analysis-section ul {
  margin: 0;
  padding-left: 20px;
}

.analysis-section li {
  line-height: 1.8;
  color: #475569;
}

.analysis-section p {
  margin: 0;
  line-height: 1.8;
  color: #475569;
  white-space: pre-wrap;
}
</style>
