<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索出库单号 / 客户 / 销售单号"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'outbound:manage:create'" type="success" @click="openCreate">新增出库单</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="outboundNo" label="出库单号" min-width="160" />
      <el-table-column label="出库类型" width="110" align="center">
        <template #default="{ row }">{{ typeLabel(row.outboundType) }}</template>
      </el-table-column>
      <el-table-column prop="customerName" label="客户 / 领用方" min-width="150" show-overflow-tooltip />
      <el-table-column prop="totalQuantity" label="出库总数" width="95" align="right" />
      <el-table-column label="状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="出库时间" width="170">
        <template #default="{ row }">{{ formatTime(row.outboundDate) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="220" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button
            v-if="row.status === 'DRAFT' && $hasPerm('outbound:manage:confirm')"
            link
            type="success"
            @click="handleStatus(row, 'COMPLETED')"
          >确认完成</el-button>
          <el-button v-if="row.status === 'DRAFT' && $hasPerm('outbound:manage:create')" link type="warning" @click="handleCancel(row)">取消出库</el-button>
          <el-button
            v-if="['DRAFT', 'CANCELLED'].includes(row.status) && $hasPerm('outbound:manage:create')"
            link
            type="danger"
            @click="handleDelete(row)"
          >删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="createVisible" title="新增出库单" width="720px" destroy-on-close>
      <el-form ref="createRef" :model="createForm" :rules="createRules" label-width="95px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="出库类型" prop="outboundType">
              <el-select v-model="createForm.outboundType" style="width: 100%">
                <el-option label="销售出库" value="SALE" />
                <el-option label="领料出库" value="PICK" />
                <el-option label="退货出库" value="RETURN" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="客户/领用方" prop="customerName">
              <el-input v-model="createForm.customerName" placeholder="请输入客户或领用方名称" />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item v-if="createForm.outboundType === 'SALE'" label="销售单号">
          <el-input v-model="createForm.salesOrderNo" maxlength="50" placeholder="关联销售订单号（选填）" />
        </el-form-item>
        <el-form-item label="出库仓库" prop="storageId">
          <el-select v-model="createForm.storageId" placeholder="选择仓库" @change="onStorageChange">
            <el-option v-for="s in storages" :key="s.storageId" :label="s.storageName" :value="s.storageId" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item v-if="createForm.outboundType === 'PICK'" label="来源领料单">
          <PagedRemoteSelect v-model="createForm.pickId" source="pick" :query="{ status: 'COMPLETED' }" placeholder="搜索已完成领料单" @change="selectSourcePick" />
        </el-form-item>

        <div class="detail-header">
          <span>出库明细</span>
          <el-button type="primary" plain size="small" @click="addDetailRow">+ 添加物料</el-button>
        </div>
        <el-table :data="createForm.details" border size="small">
          <el-table-column label="物料" min-width="220">
            <template #default="{ row }">
              <PagedRemoteSelect v-model="row.materialId" source="material" @change="row.productIds = []" />
            </template>
          </el-table-column>
          <el-table-column label="库位" min-width="150"><template #default="{ row }">
            <el-select v-model="row.locationId" placeholder="选择库位" :disabled="!createForm.storageId">
              <el-option v-for="l in locations" :key="l.locationId" :label="l.locationName || l.locationCode" :value="l.locationId" />
            </el-select>
          </template></el-table-column>
          <el-table-column label="成品序列号（适用时）" min-width="230"><template #default="{ row }">
            <PagedRemoteSelect v-model="row.productIds" source="product" multiple :disabled="!row.materialId"
              :query="{ status: 'IN_STOCK', materialId: row.materialId, productionBatchNo: row.batchNo || undefined }"
              placeholder="搜索成品序列号" @change="(ids, items) => selectProducts(row, items)" />
          </template></el-table-column>
          <el-table-column label="出库数量" width="130">
            <template #default="{ row }">
              <el-input-number v-model="row.quantity" :disabled="!!row.productIds.length" :min="0.01" :precision="2" size="small" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="批次号" width="150">
            <template #default="{ row }">
              <el-input v-model="row.batchNo" :disabled="!!row.productIds.length" size="small" placeholder="批次号" />
            </template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ $index }">
              <el-button link type="danger" @click="createForm.details.splice($index, 1)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" title="出库单详情" width="660px">
      <el-descriptions v-if="currentRow" :column="2" border size="small">
        <el-descriptions-item label="出库单号">{{ currentRow.outboundNo }}</el-descriptions-item>
        <el-descriptions-item label="出库类型">{{ typeLabel(currentRow.outboundType) }}</el-descriptions-item>
        <el-descriptions-item label="客户/领用方">{{ currentRow.customerName || '-' }}</el-descriptions-item>
        <el-descriptions-item label="销售单号">{{ currentRow.salesOrderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="出库总数">{{ currentRow.totalQuantity ?? 0 }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ statusLabel(currentRow.status) }}</el-descriptions-item>
        <el-descriptions-item label="出库时间" :span="2">{{ formatTime(currentRow.outboundDate) }}</el-descriptions-item>
        <el-descriptions-item label="备注" :span="2">{{ currentRow.remark || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table v-if="detailItems.length > 0" :data="detailItems" border size="small" style="margin-top: 14px">
        <el-table-column prop="materialCode" label="物料编码" width="120" />
        <el-table-column prop="materialName" label="物料名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="batchNo" label="批次号" min-width="130" />
        <el-table-column prop="quantity" label="出库数量" width="95" align="right" />
      </el-table>
    </el-dialog>

    <div class="pager">
      <el-pagination
        v-model:current-page="query.pageNum"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadData"
        @size-change="loadData"
      />
    </div>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getOutboundPageApi, getOutboundDetailApi, createOutboundApi, updateOutboundStatusApi, deleteOutboundApi, cancelOutboundApi } from '@/api/outbound'
import { useWarehouseCatalog } from '@/composables/useWarehouseCatalog'
import { outboundPayload } from '@/utils/wmsContracts'
import { getPickDetailsApi } from '@/api/inventory'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

const detailVisible = ref(false)
const currentRow = ref(null)
const createVisible = ref(false)
const createRef = ref(null)
const submitting = ref(false)
const createForm = reactive({ outboundType: 'SALE', pickId: null, storageId: null, customerName: '', salesOrderNo: '', remark: '', details: [] })
async function selectSourcePick(id, source) {
  if (!id || !source) return
  const res = await getPickDetailsApi(id)
  if (createForm.pickId !== id) return
  createForm.storageId = source.storageId
  createForm.details = (res.data || []).filter(d => Number(d.actualQuantity) > 0).map(d => ({ materialId: d.materialId, locationId: d.locationId, batchNo: d.batchNo, quantity: d.actualQuantity, productIds: [] }))
}
const { storages, locations, loadWarehouses, onStorageChange } = useWarehouseCatalog(createForm)
function selectProducts(row, items) {
  if (!items.length) return
  row.quantity = items.length
  row.batchNo = items[0].productionBatchNo
}
const createRules = {
  storageId: [{ required: true, message: '请选择出库仓库', trigger: 'change' }],
  outboundType: [{ required: true, message: '请选择出库类型', trigger: 'change' }],
  customerName: [{ required: true, message: '请输入客户或领用方', trigger: 'blur' }]
}

function addDetailRow() {
  createForm.details.push({ materialId: null, locationId: null, productIds: [], quantity: 1, batchNo: '' })
}

function openCreate() {
  Object.assign(createForm, {
    outboundType: 'SALE',
    pickId: null,
    storageId: null,
    customerName: '',
    salesOrderNo: '',
    remark: '',
    details: [{ materialId: null, locationId: null, productIds: [], quantity: 1, batchNo: '' }]
  })
  createVisible.value = true
}

async function handleCreate() {
  const valid = await createRef.value?.validate().catch(() => false)
  if (!valid) return
  let payload
  try {
    payload = outboundPayload(createForm)
  } catch (error) {
    ElMessage.warning(error.message)
    return
  }
  submitting.value = true
  try {
    await createOutboundApi(payload)
    ElMessage.success('出库单创建成功')
    createVisible.value = false
    loadData()
  } catch (_) {
    // handled by interceptor
  } finally {
    submitting.value = false
  }
}

const typeMap = { SALE: '销售出库', PICK: '领料出库', RETURN: '退货出库' }
const typeLabel = t => typeMap[t] || t || '-'

const statusMap = {
  CREATED: { label: '已创建', type: 'info' },
  DRAFT: { label: '草稿', type: 'info' },
  PENDING: { label: '待出库', type: 'warning' },
  OUTBOUND: { label: '出库中', type: 'warning' },
  IN_PROGRESS: { label: '出库中', type: 'warning' },
  COMPLETED: { label: '已完成', type: 'success' },
  CANCELLED: { label: '已取消', type: 'danger' }
}
const statusLabel = s => statusMap[s]?.label || String(s ?? '-')
const statusType = s => statusMap[s]?.type || 'info'
const formatTime = t => (t ? String(t).replace('T', ' ') : '-')

const detailItems = ref([])

async function openDetail(row) {
  currentRow.value = row
  detailItems.value = row.details || []
  detailVisible.value = true
  try {
    const res = await getOutboundDetailApi(row.outboundId)
    if (res.data) {
      currentRow.value = res.data
      detailItems.value = res.data.details || []
    }
  } catch (_) {
    // 保留列表基础字段展示
  }
}

async function loadData() {
  loading.value = true
  try {
    const res = await getOutboundPageApi(query)
    const page = res.data || {}
    tableData.value = page.rows || page.list || page.records || []
    total.value = page.total || 0
  } catch (_) {
    tableData.value = []
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

async function handleStatus(row, status) {
  try {
    await updateOutboundStatusApi(row.outboundId, status)
    ElMessage.success('出库状态已更新')
    loadData()
  } catch (_) {
    // handled by interceptor
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除出库单「${row.outboundNo}」？`, '提示', { type: 'warning' })
    await deleteOutboundApi(row.outboundId)
    ElMessage.success('删除成功')
    loadData()
  } catch (_) {
    // cancelled or error already notified
  }
}

async function handleCancel(row) {
  try {
    await ElMessageBox.confirm(`确认取消出库单「${row.outboundNo}」？`, '提示', { type: 'warning' })
    await cancelOutboundApi(row.outboundId)
    ElMessage.success('出库单已取消')
    await loadData()
  } catch (_) {
    // Cancellation or request error is already handled.
  }
}

onMounted(async () => { loadData(); await loadWarehouses() })

</script>

<style scoped>
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
.detail-header { display: flex; justify-content: space-between; align-items: center; margin: 12px 0 8px; font-weight: 600; font-size: 14px; }
</style>
