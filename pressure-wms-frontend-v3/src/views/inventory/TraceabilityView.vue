<template>
  <el-card shadow="never">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- Tab 1: 追溯链记录 -->
      <el-tab-pane label="追溯链记录" name="trace">
        <div class="toolbar">
          <el-input v-model="query.keyword" placeholder="搜索追溯码 / 批次号 / 工单号" clearable style="width: 260px" @keyup.enter="handleSearch" @clear="handleSearch" />
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button v-permission="'inventory:trace:create'" type="success" @click="openTraceCreate">生成 / 补全追溯</el-button>
        </div>
        <el-table v-loading="loading" :data="traceList" border stripe>
          <el-table-column prop="traceNo" label="追溯码" min-width="155" />
          <el-table-column prop="batchNo" label="成品批次" min-width="135" />
          <el-table-column prop="rawMaterialBatch" label="原料批次" min-width="135" />
          <el-table-column prop="inboundDocNo" label="入库单号" min-width="140" />
          <el-table-column prop="pickDocNo" label="领料单号" min-width="140" />
          <el-table-column prop="outboundDocNo" label="出库单号" min-width="140" />
          <el-table-column prop="customerName" label="客户" min-width="120" show-overflow-tooltip />
          <el-table-column label="记录时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createdTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="140" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openDetail(row)">详情</el-button>
              <el-button v-permission="'inventory:trace:delete'" link type="danger" @click="handleDeleteTrace(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <el-pagination
            v-model:current-page="query.pageNum"
            v-model:page-size="query.pageSize"
            :total="total"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadTrace"
            @size-change="loadTrace"
          />
        </div>
      </el-tab-pane>

      <!-- Tab 2: 批次血缘关系 -->
      <el-tab-pane label="批次血缘关系" name="relation">
        <div class="toolbar">
          <el-button type="primary" @click="loadRel">刷新</el-button>
          <el-button v-permission="'inventory:trace:create'" type="success" @click="openRelCreate">新建批次关系</el-button>
        </div>
        <el-table v-loading="loadingRel" :data="relList" border stripe>
          <el-table-column prop="parentBatchNo" label="父批次（原料）" min-width="160" />
          <el-table-column prop="childBatchNo" label="子批次（成品）" min-width="160" />
          <el-table-column prop="relationType" label="关联类型" width="120" />
          <el-table-column label="建立时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createdTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="100" fixed="right">
            <template #default="{ row }">
              <el-button v-permission="'inventory:trace:delete'" link type="danger" @click="handleDeleteRel(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <el-pagination v-model:current-page="relQuery.pageNum" v-model:page-size="relQuery.pageSize"
            :total="relTotal" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
            @current-change="loadRel" @size-change="changeRelSize" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="追溯链详情" width="560px">
      <el-descriptions v-if="detailRow" :column="2" border size="small">
        <el-descriptions-item label="追溯码">{{ detailRow.traceNo }}</el-descriptions-item>
        <el-descriptions-item label="成品批次">{{ detailRow.batchNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="原料批次">{{ detailRow.rawMaterialBatch || '-' }}</el-descriptions-item>
        <el-descriptions-item label="工单号">{{ detailRow.workOrderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="入库单号">{{ detailRow.inboundDocNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="领料单号">{{ detailRow.pickDocNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="出库单号">{{ detailRow.outboundDocNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="客户">{{ detailRow.customerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="记录时间" :span="2">{{ formatDateTime(detailRow.createdTime) }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <!-- 自动生成 / 补全追溯记录 -->
    <el-dialog v-model="traceDialogVisible" title="按成品自动生成 / 补全追溯链" width="520px">
      <el-form :model="traceForm" label-width="90px">
        <el-form-item label="选择成品">
          <PagedRemoteSelect v-model="traceForm.productId" source="product" placeholder="搜索成品序列号" @change="handleAutoPreview" />
        </el-form-item>
        <el-form-item label="追溯码"><el-input v-model="traceForm.traceNo" placeholder="自动生成" /></el-form-item>
        <el-form-item label="成品批次"><el-input v-model="traceForm.batchNo" /></el-form-item>
        <el-form-item label="原料批次"><el-input v-model="traceForm.rawMaterialBatch" /></el-form-item>
        <el-form-item label="工单号"><el-input v-model="traceForm.workOrderNo" /></el-form-item>
        <el-form-item label="入库单号">
          <PagedRemoteSelect v-model="traceForm.inboundDocNo" source="inbound" value-key="inboundNo" allow-create placeholder="搜索或输入单号" />
        </el-form-item>
        <el-form-item label="领料单号">
          <PagedRemoteSelect v-model="traceForm.pickDocNo" source="pick" value-key="pickNo" allow-create placeholder="搜索或输入单号" />
        </el-form-item>
        <el-form-item label="出库单号">
          <PagedRemoteSelect v-model="traceForm.outboundDocNo" source="outbound" value-key="outboundNo" allow-create placeholder="搜索或输入单号" />
        </el-form-item>
        <el-form-item label="客户名称"><el-input v-model="traceForm.customerName" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="traceDialogVisible = false">取消</el-button>
        <el-button type="success" :disabled="!traceForm.productId" :loading="submitting" @click="handleAutoGenerate">一键自动生成</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreateTrace">保存当前表单</el-button>
      </template>
    </el-dialog>

    <!-- 新建批次关系 -->
    <el-dialog v-model="relDialogVisible" title="新建批次血缘关系" width="460px">
      <el-form :model="relForm" label-width="110px">
        <el-form-item label="关联物料">
          <PagedRemoteSelect v-model="relForm.materialId" source="material" placeholder="搜索关联物料" />
        </el-form-item>
        <el-form-item label="父批次（原料）"><el-input v-model="relForm.parentBatchNo" /></el-form-item>
        <el-form-item label="子批次（成品）"><el-input v-model="relForm.childBatchNo" /></el-form-item>
        <el-form-item label="关联类型">
          <el-select v-model="relForm.relationType" style="width: 100%">
            <el-option label="生产关联 (PRODUCTION)" value="PRODUCTION" />
            <el-option label="装配关联 (ASSEMBLY)" value="ASSEMBLY" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="relDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreateRel">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getTracePageApi,
  previewAutoTraceApi,
  getFullTraceApi,
  addTraceApi,
  deleteTraceApi,
  getBatchRelationshipPageApi,
  addBatchRelationshipApi,
  deleteBatchRelationshipApi
} from '@/api/inventory'
import { usePagedTable } from '@/composables/usePagedTable'
import { formatDateTime } from '@/utils/format'

const activeTab = ref('trace')
const loading = ref(false)
const submitting = ref(false)
const traceList = ref([])
const total = ref(0)
const { query: relQuery, rows: relList, total: relTotal, loading: loadingRel, load: loadRel, changeSize: changeRelSize } = usePagedTable(getBatchRelationshipPageApi)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

const detailVisible = ref(false)
const detailRow = ref(null)
const traceDialogVisible = ref(false)
const traceForm = reactive({ productId: null, traceNo: '', batchNo: '', rawMaterialBatch: '', workOrderNo: '', inboundDocNo: '', pickDocNo: '', outboundDocNo: '', customerName: '' })
const relDialogVisible = ref(false)
const relForm = reactive({ materialId: null, parentBatchNo: '', childBatchNo: '', relationType: 'PRODUCTION' })

async function loadTrace() {
  loading.value = true
  try {
    const kw = query.keyword.trim()
    const params = { pageNum: query.pageNum, pageSize: query.pageSize }
    if (kw) {
      if (kw.startsWith('WO')) params.workOrderNo = kw
      else if (kw.startsWith('B-')) params.batchNo = kw
      else params.traceNo = kw
    }
    const res = await getTracePageApi(params)
    const page = res.data || {}
    traceList.value = page.rows || page.list || page.records || (Array.isArray(res.data) ? res.data : [])
    total.value = page.total || traceList.value.length
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadTrace()
}

function handleTabChange(name) {
  if (name === 'relation') loadRel()
}

function openDetail(row) {
  detailRow.value = row
  detailVisible.value = true
}

async function openTraceCreate() {
  Object.assign(traceForm, { productId: null, traceNo: '', batchNo: '', rawMaterialBatch: '', workOrderNo: '', inboundDocNo: '', pickDocNo: '', outboundDocNo: '', customerName: '' })
  traceDialogVisible.value = true

}

async function handleAutoPreview(productId) {
  if (!productId) return
  const res = await previewAutoTraceApi(productId).catch(() => null)
  const d = res?.data
  if (d) {
    Object.assign(traceForm, {
      traceNo: d.traceNo || '',
      batchNo: d.batchNo || '',
      rawMaterialBatch: d.rawMaterialBatch || '',
      workOrderNo: d.workOrderNo || '',
      inboundDocNo: d.inboundDocNo || '',
      pickDocNo: d.pickDocNo || '',
      outboundDocNo: d.outboundDocNo || '',
      customerName: d.customerName || ''
    })
  }
}

async function handleAutoGenerate() {
  if (!traceForm.productId) return
  submitting.value = true
  try {
    await getFullTraceApi(traceForm.productId)
    ElMessage.success('已按业务单据自动生成/补全追溯链')
    traceDialogVisible.value = false
    loadTrace()
  } finally {
    submitting.value = false
  }
}

async function handleCreateTrace() {
  submitting.value = true
  try {
    await addTraceApi({ ...traceForm })
    ElMessage.success('追溯记录创建成功')
    traceDialogVisible.value = false
    loadTrace()
  } finally {
    submitting.value = false
  }
}

async function handleDeleteTrace(row) {
  await ElMessageBox.confirm(`确认删除追溯记录「${row.traceNo}」？`, '提示', { type: 'warning' })
  await deleteTraceApi(row.traceId)
  ElMessage.success('删除成功')
  loadTrace()
}

async function openRelCreate() {
  Object.assign(relForm, { materialId: null, parentBatchNo: '', childBatchNo: '', relationType: 'PRODUCTION' })
  relDialogVisible.value = true

}

async function handleCreateRel() {
  submitting.value = true
  try {
    await addBatchRelationshipApi({ ...relForm })
    ElMessage.success('批次关系创建成功')
    relDialogVisible.value = false
    loadRel()
  } finally {
    submitting.value = false
  }
}

async function handleDeleteRel(row) {
  await ElMessageBox.confirm('确认删除该批次关系？', '提示', { type: 'warning' })
  await deleteBatchRelationshipApi(row.relationId)
  ElMessage.success('删除成功')
  loadRel()
}

onMounted(loadTrace)
</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
