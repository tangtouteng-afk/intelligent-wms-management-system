<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-tag :type="status.connected ? 'success' : 'info'">
        Neo4j: {{ status.connected ? '已连接' : '未连接 / 降级' }}
      </el-tag>
      <el-input v-model="keyword" placeholder="输入实体关键词" clearable style="width: 260px" @keyup.enter="loadSubgraph" />
      <el-input-number v-model="depth" :min="1" :max="3" controls-position="right" />
      <el-button type="primary" :loading="loading" @click="loadSubgraph">查询子图</el-button>
      <el-button type="warning" :loading="rebuilding" @click="handleRebuild">重建图谱</el-button>
    </div>
    <div ref="graphRef" class="graph-canvas" />
  </el-card>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref } from 'vue'
import echarts from '@/utils/echarts'
import { ElMessage } from 'element-plus'
import { graphStatusApi, graphSubgraphApi, graphRebuildApi } from '@/api/rag'

const status = ref({})
const keyword = ref('')
const depth = ref(2)
const loading = ref(false)
const rebuilding = ref(false)
const graphRef = ref(null)
let chart = null

function renderGraph(nodes = [], edges = []) {
  if (!graphRef.value) return
  if (!chart) chart = echarts.init(graphRef.value)
  chart.setOption({
    tooltip: { show: true },
    series: [
      {
        type: 'graph',
        layout: 'force',
        roam: true,
        draggable: true,
        label: { show: true, position: 'right' },
        force: { repulsion: 260, edgeLength: 100 },
        data: nodes.map(n => ({
          id: String(n.id ?? n.name),
          name: n.name || String(n.id),
          symbolSize: 34,
          itemStyle: { color: '#2c4a63' }
        })),
        links: edges.map(e => ({
          source: String(e.source),
          target: String(e.target),
          label: { show: true, formatter: e.relation || e.type || '' }
        }))
      }
    ]
  })
}

async function loadSubgraph() {
  loading.value = true
  try {
    const res = await graphSubgraphApi(keyword.value.trim() || undefined, depth.value)
    const d = res.data || {}
    renderGraph(d.nodes || [], d.edges || d.links || [])
  } finally {
    loading.value = false
  }
}

async function handleRebuild() {
  rebuilding.value = true
  try {
    const res = await graphRebuildApi()
    ElMessage.success(res.message || '已触发图谱重建')
    loadSubgraph()
  } finally {
    rebuilding.value = false
  }
}

function handleResize() {
  chart && chart.resize()
}

onMounted(async () => {
  const sRes = await graphStatusApi().catch(() => ({ data: {} }))
  status.value = sRes.data || {}
  loadSubgraph()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
  if (chart) {
    chart.dispose()
    chart = null
  }
})
</script>

<style scoped>
.toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
}
.graph-canvas {
  width: 100%;
  height: 520px;
  border: 1px solid #e6ebf1;
  border-radius: 6px;
}
</style>
