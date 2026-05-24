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
        <el-table-column label="操作" width="200">
          <template #default="{ row }">
            <el-button link @click="analyzeResume(row)">AI分析</el-button>
            <el-button link type="danger" @click="deleteResume(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!loading && resumes.length === 0" description="暂无简历，点击上传" />
    </el-card>

    <el-dialog v-model="showUpload" title="上传简历" width="500px">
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
const uploadRef = ref()
const selectedFile = ref(null)
const resumes = ref([])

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
  try {
    await resumeApi.analyze(row.id)
    ElMessage.success('分析完成')
    loadResumes()
  } catch {
    ElMessage.warning('分析失败，请稍后重试')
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
  padding: 20px;
}

.card-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
}
</style>
