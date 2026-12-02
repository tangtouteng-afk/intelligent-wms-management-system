<template>
  <div class="rag-knowledge">
    <el-card shadow="never" class="status-card">
      <el-descriptions title="RAG 引擎状态" :column="4" border size="small">
        <el-descriptions-item label="向量引擎">{{ status.embeddingMode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="对话模型">{{ status.chatMode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="文档数量">{{ status.documentCount ?? documents.length }}</el-descriptions-item>
        <el-descriptions-item label="分块总数">{{ status.chunkCount ?? '-' }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" style="margin-top: 16px">
      <div class="toolbar">
        <el-upload
          :show-file-list="false"
          :before-upload="handleBeforeUpload"
          accept=".pdf,.docx,.txt,.md"
        >
          <el-button type="primary" :loading="uploading">上传文档并向量化</el-button>
        </el-upload>
        <el-input v-model="note" placeholder="可选：上传备注" style="width: 260px" clearable />
        <el-button @click="loadAll">刷新</el-button>
      </div>

      <el-table v-loading="loading" :data="documents" border stripe>
        <el-table-column prop="id" label="ID" width="75" />
        <el-table-column prop="filename" label="文件名" min-width="200" show-overflow-tooltip />
        <el-table-column prop="fileType" label="类型" width="90" align="center" />
        <el-table-column prop="chunkCount" label="分块数" width="90" align="center" />
        <el-table-column prop="note" label="备注" min-width="150" show-overflow-tooltip />
        <el-table-column label="更新时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.updatedAt || row.createdAt) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="250" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="handleDownload(row)">下载</el-button>
            <el-button link type="primary" @click="handleEditNote(row)">改备注</el-button>
            <el-button link type="warning" @click="handleReindex(row)">重建索引</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ragStatusApi,
  ragDocumentsApi,
  ragUploadApi,
  ragDownloadApi,
  ragUpdateApi,
  ragReindexApi,
  ragDeleteApi
} from '@/api/rag'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const uploading = ref(false)
const status = ref({})
const documents = ref([])
const note = ref('')

async function loadAll() {
  loading.value = true
  try {
    const [sRes, dRes] = await Promise.all([
      ragStatusApi().catch(() => ({ data: {} })),
      ragDocumentsApi().catch(() => ({ data: [] }))
    ])
    status.value = sRes.data || {}
    documents.value = Array.isArray(dRes.data) ? dRes.data : (dRes.data?.list || [])
  } finally {
    loading.value = false
  }
}

function readAsBase64(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => {
      const str = String(reader.result || '')
      resolve(str.includes(',') ? str.split(',')[1] : str)
    }
    reader.onerror = reject
    reader.readAsDataURL(file)
  })
}

async function handleBeforeUpload(file) {
  uploading.value = true
  try {
    const content = await readAsBase64(file)
    await ragUploadApi({ filename: file.name, content, note: note.value })
    ElMessage.success('上传并向量化成功')
    note.value = ''
    loadAll()
  } finally {
    uploading.value = false
  }
  return false
}

async function handleDownload(row) {
  const res = await ragDownloadApi(row.id)
  const d = res.data || {}
  if (!d.content) {
    ElMessage.warning('无原始内容可下载')
    return
  }
  const binary = atob(d.content)
  const bytes = new Uint8Array(binary.length)
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i)
  const url = URL.createObjectURL(new Blob([bytes]))
  const a = document.createElement('a')
  a.href = url
  a.download = d.filename || row.filename || 'document'
  a.click()
  URL.revokeObjectURL(url)
}

async function handleEditNote(row) {
  const { value } = await ElMessageBox.prompt('请输入新的文档备注', '修改备注', {
    inputValue: row.note || ''
  })
  await ragUpdateApi({ id: row.id, note: value })
  ElMessage.success('备注已更新')
  loadAll()
}

async function handleReindex(row) {
  await ragReindexApi(row.id)
  ElMessage.success('索引已重建')
  loadAll()
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除文档「${row.filename}」？`, '提示', { type: 'warning' })
  await ragDeleteApi(row.id)
  ElMessage.success('删除成功')
  loadAll()
}

onMounted(loadAll)
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
</style>
