<template>
  <el-card shadow="never">
    <template #header>
      <div class="head">
        <span>工作流编排（本地 DAG / Dify）</span>
        <div class="head-tags">
          <el-tag type="primary">引擎：{{ status.engine || status.mode || 'auto' }}</el-tag>
          <el-tag v-if="result?.elapsedMs != null" type="success">耗时：{{ result.elapsedMs }} ms</el-tag>
        </div>
      </div>
    </template>

    <div class="toolbar">
      <el-select v-model="mode" style="width: 160px">
        <el-option label="自动 (Auto)" value="auto" />
        <el-option label="混合 (Hybrid)" value="hybrid" />
        <el-option label="向量 (RAG)" value="rag" />
        <el-option label="图谱 (Graph)" value="graph" />
      </el-select>
      <el-input v-model="question" placeholder="输入工作流测试问题..." clearable @keyup.enter="handleRun" />
      <el-button type="primary" :loading="running" @click="handleRun">运行工作流</el-button>
    </div>

    <div v-if="result" class="result-box">
      <template v-if="steps.length">
        <el-divider content-position="left">DAG 执行步骤</el-divider>
        <el-timeline>
          <el-timeline-item
            v-for="(step, idx) in steps"
            :key="idx"
            :type="step.status === 'FAILED' ? 'danger' : 'success'"
            :timestamp="step.durationMs != null ? `${step.durationMs} ms` : ''"
          >
            <div class="step-title">
              <strong>{{ step.name || step.node || `步骤 ${idx + 1}` }}</strong>
              <el-tag size="small" :type="step.status === 'FAILED' ? 'danger' : 'success'">
                {{ step.status || 'DONE' }}
              </el-tag>
            </div>
            <div v-if="step.detail || step.summary" class="step-detail">
              {{ step.detail || step.summary }}
            </div>
          </el-timeline-item>
        </el-timeline>
      </template>

      <el-divider content-position="left">执行结果</el-divider>
      <div class="answer">{{ result.answer || result.output || JSON.stringify(result, null, 2) }}</div>

      <template v-if="citations.length">
        <el-divider content-position="left">参考来源（{{ citations.length }}）</el-divider>
        <el-table :data="citations" border size="small">
          <el-table-column prop="title" label="文档/来源" min-width="180">
            <template #default="{ row }">{{ row.title || row.docName || row.source || '-' }}</template>
          </el-table-column>
          <el-table-column prop="score" label="相关度" width="100" align="right">
            <template #default="{ row }">{{ row.score != null ? Number(row.score).toFixed(3) : '-' }}</template>
          </el-table-column>
          <el-table-column prop="content" label="摘要片段" min-width="260" show-overflow-tooltip>
            <template #default="{ row }">{{ row.content || row.snippet || '-' }}</template>
          </el-table-column>
        </el-table>
      </template>
    </div>
  </el-card>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { workflowStatusApi, workflowRunApi } from '@/api/rag'

const status = ref({})
const mode = ref('auto')
const question = ref('')
const running = ref(false)
const result = ref(null)

const steps = computed(() => {
  const s = result.value?.steps || result.value?.trace || []
  return Array.isArray(s) ? s : []
})

const citations = computed(() => {
  const c = result.value?.citations || result.value?.sources || []
  return Array.isArray(c) ? c : []
})

async function handleRun() {
  const q = question.value.trim()
  if (!q) return
  running.value = true
  try {
    const res = await workflowRunApi({
      sessionId: `wf-${Date.now()}`,
      question: q,
      mode: mode.value
    })
    result.value = res.data || res
  } catch (_) {
    // handled by interceptor
  } finally {
    running.value = false
  }
}

onMounted(async () => {
  const res = await workflowStatusApi().catch(() => ({ data: {} }))
  status.value = res.data || {}
})
</script>

<style scoped>
.head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
}
.head-tags {
  display: flex;
  gap: 8px;
}
.toolbar {
  display: flex;
  gap: 10px;
}
.step-title {
  display: flex;
  align-items: center;
  gap: 8px;
}
.step-detail {
  margin-top: 4px;
  font-size: 13px;
  color: #606266;
}
.answer {
  white-space: pre-wrap;
  background: #f5f7fa;
  padding: 14px;
  border-radius: 6px;
  line-height: 1.6;
}
</style>
