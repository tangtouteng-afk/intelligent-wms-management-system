<template>
  <div>
    <el-card shadow="never">
      <el-descriptions title="人脸识别引擎状态" :column="4" border size="small">
        <el-descriptions-item label="运行模式">{{ status.mode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="活体检测">{{ status.livenessEnabled ? '已开启' : '关闭' }}</el-descriptions-item>
        <el-descriptions-item label="相似度阈值">{{ status.similarityThreshold ?? status.threshold ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="已注册样本">{{ records.length }}</el-descriptions-item>
      </el-descriptions>
    </el-card>

    <el-card shadow="never" style="margin-top: 16px">
      <div class="toolbar">
        <el-button type="primary" @click="toggleCamera">
          {{ cameraActive ? '关闭摄像头' : '开启摄像头采集' }}
        </el-button>
        <el-button v-if="cameraActive" type="success" :loading="busy" @click="captureAndRegister">拍照注册人脸</el-button>
        <el-button v-if="cameraActive" type="warning" :loading="busy" @click="captureAndVerify">拍照 1:1 验证</el-button>
        <el-upload :show-file-list="false" :before-upload="handleRegisterUpload" accept="image/*">
          <el-button plain :loading="busy">上传照片注册</el-button>
        </el-upload>
        <el-input v-model="note" placeholder="可选：人脸样本备注" style="width: 210px" clearable />
        <el-button type="danger" plain :disabled="records.length === 0" @click="handleClearAll">清空全部</el-button>
      </div>

      <div v-if="cameraActive" class="camera-preview">
        <video ref="videoRef" autoplay playsinline muted class="face-video" />
      </div>

      <el-table v-loading="loading" :data="records" border stripe>
        <el-table-column prop="id" label="ID" width="80" />
        <el-table-column prop="note" label="备注" min-width="180" />
        <el-table-column label="注册时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.createdAt || row.createdTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEditNote(row)">修改备注</el-button>
            <el-button link type="danger" @click="handleDelete(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
    </el-card>
  </div>
</template>

<script setup>
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  faceStatusApi,
  faceRecordsApi,
  faceRegisterApi,
  faceVerifyApi,
  faceUpdateApi,
  faceDeleteApi
} from '@/api/face'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const busy = ref(false)
const status = ref({})
const records = ref([])
const note = ref('')

const cameraActive = ref(false)
const videoRef = ref(null)
let mediaStream = null

function fileToDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(String(reader.result || ''))
    reader.onerror = reject
    reader.readAsDataURL(file)
  })
}

function stopCamera() {
  if (mediaStream) {
    mediaStream.getTracks().forEach(t => t.stop())
    mediaStream = null
  }
  if (videoRef.value) videoRef.value.srcObject = null
  cameraActive.value = false
}

async function toggleCamera() {
  if (cameraActive.value) {
    stopCamera()
    return
  }
  if (!navigator.mediaDevices?.getUserMedia) {
    ElMessage.warning('当前浏览器不支持摄像头采集，请使用上传照片方式')
    return
  }
  try {
    mediaStream = await navigator.mediaDevices.getUserMedia({
      video: { facingMode: 'user', width: { ideal: 640 }, height: { ideal: 480 } },
      audio: false
    })
    cameraActive.value = true
    await nextTick()
    if (videoRef.value) videoRef.value.srcObject = mediaStream
  } catch (err) {
    ElMessage.error(`无法开启摄像头：${err.message || '请检查权限'}`)
  }
}

function captureFrame() {
  const video = videoRef.value
  if (!video || !video.videoWidth || !video.videoHeight) return null
  const canvas = document.createElement('canvas')
  canvas.width = video.videoWidth
  canvas.height = video.videoHeight
  canvas.getContext('2d').drawImage(video, 0, 0, canvas.width, canvas.height)
  return canvas.toDataURL('image/jpeg', 0.85)
}

async function captureAndRegister() {
  const image = captureFrame()
  if (!image) {
    ElMessage.warning('摄像头画面尚未就绪，请稍候重试')
    return
  }
  busy.value = true
  try {
    await faceRegisterApi(image, note.value)
    ElMessage.success('拍照注册人脸成功')
    note.value = ''
    loadAll()
  } finally {
    busy.value = false
  }
}

async function captureAndVerify() {
  const image = captureFrame()
  if (!image) {
    ElMessage.warning('摄像头画面尚未就绪，请稍候重试')
    return
  }
  busy.value = true
  try {
    const res = await faceVerifyApi(image)
    const matched = res.data?.matched ?? true
    const sim = res.data?.score ?? res.data?.similarity
    const score = sim != null ? `（相似度 ${Number(sim).toFixed(3)}）` : ''
    if (matched) ElMessage.success(`人脸验证通过${score}`)
    else ElMessage.warning(`人脸未匹配${score}`)
  } finally {
    busy.value = false
  }
}

async function loadAll() {
  loading.value = true
  try {
    const [sRes, rRes] = await Promise.all([
      faceStatusApi().catch(() => ({ data: {} })),
      faceRecordsApi().catch(() => ({ data: [] }))
    ])
    status.value = sRes.data || {}
    records.value = Array.isArray(rRes.data) ? rRes.data : []
  } finally {
    loading.value = false
  }
}

async function handleRegisterUpload(file) {
  busy.value = true
  try {
    const image = await fileToDataUrl(file)
    await faceRegisterApi(image, note.value)
    ElMessage.success('人脸注册成功')
    note.value = ''
    loadAll()
  } finally {
    busy.value = false
  }
  return false
}

async function openEditNote(row) {
  const { value } = await ElMessageBox.prompt('请输入新的样本备注', '更新人脸信息', {
    inputValue: row.note || ''
  })
  await faceUpdateApi({ id: row.id, note: value })
  ElMessage.success('备注已更新')
  loadAll()
}

async function handleDelete(row) {
  await ElMessageBox.confirm('确认删除该人脸样本？', '提示', { type: 'warning' })
  await faceDeleteApi(row.id)
  ElMessage.success('删除成功')
  loadAll()
}

async function handleClearAll() {
  await ElMessageBox.confirm('确认清空当前账号下全部人脸样本？', '提示', { type: 'warning' })
  await faceDeleteApi(undefined)
  ElMessage.success('已清空')
  loadAll()
}

onMounted(loadAll)
onBeforeUnmount(stopCamera)
</script>

<style scoped>
.toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 16px; flex-wrap: wrap; }
.camera-preview {
  width: 360px;
  height: 240px;
  border-radius: 8px;
  overflow: hidden;
  background: #101924;
  margin-bottom: 16px;
}
.face-video {
  width: 100%;
  height: 100%;
  object-fit: cover;
  transform: scaleX(-1);
}
</style>
