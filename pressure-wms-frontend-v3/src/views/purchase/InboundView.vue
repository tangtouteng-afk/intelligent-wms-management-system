<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.inboundNo"
        placeholder="搜索入库单号"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'purchase:inbound:create'" type="success" @click="openCreate">新增入库单</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="inboundNo" label="入库单号" min-width="160" />
      <el-table-column prop="inboundType" label="入库类型" width="110" />
      <el-table-column prop="totalQuantity" label="入库总数" width="95" align="right" />
      <el-table-column label="状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="350" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button v-if="['DRAFT', 'QC_PENDING', 'QC_REJECT'].includes(row.status) && $hasPerm('purchase:inbound:create')" link type="warning" @click="doAction('cancel', row)">作废</el-button>
          <el-button
            v-if="isInitialStatus(row.status) && $hasPerm('purchase:inbound:create')"
            link
            type="primary"
            @click="doAction('qc', row)"
          >提交质检</el-button>
          <el-button
            v-if="isQcPending(row.status) && $hasPerm('purchase:inbound:qc')"
            link
            type="warning"
            @click="openQc(row)"
          >执行质检</el-button>
          <el-button
            v-if="isInitialStatus(row.status) && $hasPerm('purchase:inbound:store')"
            link
            type="success"
            @click="doAction('directStore', row)"
          >直接入库</el-button>
          <el-button
            v-if="isQcPassed(row.status) && $hasPerm('purchase:inbound:store')"
            link
            type="success"
            @click="doAction('store', row)"
          >确认上架</el-button>
          <el-button
            v-if="isInitialStatus(row.status) && $hasPerm('purchase:inbound:create')"
            link
            type="danger"
            @click="doAction('delete', row)"
          >删除</el-button>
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
        @current-change="loadData"
        @size-change="loadData"
      />
    </div>

    <!-- 新增入库单 -->
    <el-dialog v-model="createVisible" title="新增入库单" width="min(1100px, 95vw)" destroy-on-close>
      <el-form :model="createForm" label-width="90px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="入库类型" required>
              <el-select v-model="createForm.inboundType" style="width: 100%">
                <el-option label="采购入库" value="PURCHASE" />
                <el-option label="生产退料" value="RETURN" />
                <el-option label="生产入库" value="PRODUCTION" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="目标仓库" required>
              <el-select v-model="createForm.storageId" placeholder="选择仓库" style="width: 100%" @change="onStorageChange">
                <el-option v-for="s in storages" :key="s.storageId" :label="s.storageName" :value="s.storageId" />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" placeholder="选填备注" />
        </el-form-item>

        <div class="detail-header">
          <span>入库明细</span>
          <el-button type="primary" plain size="small" @click="addInboundRow">+ 添加物料</el-button>
        </div>
        <el-table :data="createForm.details" border size="small">
          <el-table-column label="物料" min-width="220">
            <template #default="{ row }">
              <PagedRemoteSelect v-model="row.materialId" source="material" placeholder="搜索物料编码或名称" />
            </template>
          </el-table-column>
          <el-table-column label="库位" min-width="150">
            <template #default="{ row }">
              <el-select v-model="row.locationId" placeholder="选择库位" :disabled="!createForm.storageId">
                <el-option v-for="l in locations" :key="l.locationId" :label="l.locationName || l.locationCode" :value="l.locationId" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="130">
            <template #default="{ row }">
              <el-input-number v-model="row.quantity" :min="0.01" :precision="2" size="small" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="单价（选填）" width="145">
            <template #default="{ row }">
              <el-input-number v-model="row.unitPrice" :min="0" :precision="2" :controls="false" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column v-if="createForm.inboundType === 'PRODUCTION'" label="成品序列号" min-width="210">
            <template #default="{ row }">
              <el-input v-model="row.serialText" type="textarea" placeholder="序列号每行一个，填写对应生产批次" />
            </template>
          </el-table-column>
          <el-table-column label="批次号" width="150">
            <template #default="{ row }">
              <el-input v-model="row.batchNo" size="small" placeholder="留空自动生成" />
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
        <el-button type="primary" :loading="createSubmitting" @click="handleCreate">保存入库单</el-button>
      </template>
    </el-dialog>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="入库单详情" width="660px">
      <div v-loading="detailLoading">
        <el-descriptions v-if="detailRow" :column="2" border size="small">
          <el-descriptions-item label="入库单号">{{ detailRow.inboundNo }}</el-descriptions-item>
          <el-descriptions-item label="入库类型">{{ detailRow.inboundType || '-' }}</el-descriptions-item>
          <el-descriptions-item label="入库总数">{{ detailRow.totalQuantity ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusLabel(detailRow.status) }}</el-descriptions-item>
          <el-descriptions-item label="创建时间" :span="2">{{ formatDateTime(detailRow.createdTime) }}</el-descriptions-item>
          <el-descriptions-item label="备注" :span="2">{{ detailRow.remark || '-' }}</el-descriptions-item>
        </el-descriptions>
        <el-table v-if="detailItems.length" :data="detailItems" border size="small" style="margin-top: 14px">
          <el-table-column prop="materialCode" label="物料编码" width="130" />
          <el-table-column prop="materialName" label="物料名称" min-width="150" />
          <el-table-column prop="batchNo" label="批次号" width="130" />
          <el-table-column prop="quantity" label="数量" width="90" align="right" />
          <el-table-column prop="unitPrice" label="单价" width="100" align="right" />
          <el-table-column prop="totalAmount" label="金额" width="100" align="right" />
          <el-table-column v-if="detailRow?.inboundType === 'PRODUCTION'" label="成品序列号" min-width="160">
            <template #default="{ row }">{{ row.serialNos?.join('、') }}</template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>

    <!-- 执行质检弹窗 -->
    <el-dialog v-model="qcVisible" title="执行入库质检" width="800px">
      <p>{{ qcForm.inboundNo }}</p>
      <el-table :data="qcForm.details" border>
        <el-table-column prop="materialName" label="物料" min-width="130" />
        <el-table-column prop="quantity" label="入库数量" width="90" />
        <el-table-column label="结论" width="110"><template #default="{ row }">
          <el-select v-model="row.qcResult"><el-option label="合格" value="PASS" /><el-option label="不合格" value="REJECT" /></el-select>
        </template></el-table-column>
        <el-table-column label="抽样数量" width="145"><template #default="{ row }">
          <el-input-number v-model="row.sampleQuantity" :min="0.01" :max="Number(row.quantity)" :precision="2" style="width: 120px" />
        </template></el-table-column>
        <el-table-column label="不合格数" width="145"><template #default="{ row }">
          <el-input-number v-model="row.defectQuantity" :min="0" :max="Number(row.sampleQuantity)" :precision="2" style="width: 120px" />
        </template></el-table-column>
        <el-table-column label="说明"><template #default="{ row }"><el-input v-model="row.defectDescription" /></template></el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="qcVisible = false">取消</el-button>
        <el-button type="primary" :loading="qcSubmitting" @click="handleExecuteQc">提交质检结果</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getInboundPageApi,
  getInboundDetailApi,
  createInboundApi,
  submitInboundQcApi,
  executeInboundQcApi,
  storeInboundApi,
  directStoreInboundApi,
  deleteInboundApi,
  cancelInboundApi
} from '@/api/purchase'
import { formatDateTime } from '@/utils/format'
import { useWarehouseCatalog } from '@/composables/useWarehouseCatalog'
import { inboundPayload, inboundQcPayload } from '@/utils/wmsContracts'

const loading = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, inboundNo: '' })

const createVisible = ref(false)
const createSubmitting = ref(false)
const createForm = reactive({ inboundType: 'PURCHASE', storageId: null, remark: '', details: [] })
const { storages, locations, loadWarehouses, onStorageChange } = useWarehouseCatalog(createForm)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailRow = ref(null)
const detailItems = ref([])

const qcVisible = ref(false)
const qcSubmitting = ref(false)
const qcForm = reactive({ inboundId: null, inboundNo: '', details: [] })

const statusMap = {
  CREATED: { label: '已创建', type: 'info' },
  DRAFT: { label: '草稿', type: 'info' },
  PENDING: { label: '待处理', type: 'warning' },
  QC_PENDING: { label: '待质检', type: 'warning' },
  PENDING_QC: { label: '质检中', type: 'warning' },
  QC_PASS: { label: '质检合格', type: 'primary' },
  QC_PASSED: { label: '待上架', type: 'primary' },
  QUALIFIED: { label: '待上架', type: 'primary' },
  QC_FAIL: { label: '质检不合格', type: 'danger' },
  QC_REJECT: { label: '质检不合格', type: 'danger' },
  STORED: { label: '已入库', type: 'success' },
  COMPLETED: { label: '已入库', type: 'success' },
  CANCELLED: { label: '已取消', type: 'danger' }
}
const statusLabel = s => statusMap[s]?.label || String(s ?? '-')
const statusType = s => statusMap[s]?.type || 'info'
const isInitialStatus = s => s === 'CREATED' || s === 'DRAFT' || s === 'PENDING'
const isQcPending = s => s === 'QC_PENDING' || s === 'PENDING_QC'
const isQcPassed = s => s === 'QC_PASS' || s === 'QC_PASSED' || s === 'QUALIFIED'

async function loadData() {
  loading.value = true
  try {
    const res = await getInboundPageApi(query)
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

function addInboundRow() {
  createForm.details.push({ materialId: null, locationId: null, quantity: 1, batchNo: '' })
}

function openCreate() {
  Object.assign(createForm, {
    inboundType: 'PURCHASE',
    storageId: null,
    remark: '',
    details: [{ materialId: null, locationId: null, quantity: 1, batchNo: '' }]
  })
  createVisible.value = true
}

async function handleCreate() {
  let payload
  try {
    payload = inboundPayload(createForm)
  } catch (error) {
    ElMessage.warning(error.message)
    return
  }
  createSubmitting.value = true
  try {
    await createInboundApi(payload)
    ElMessage.success('入库单创建成功')
    createVisible.value = false
    loadData()
  } catch (_) {
    // handled by interceptor
  } finally {
    createSubmitting.value = false
  }
}

async function openDetail(row) {
  detailRow.value = row
  detailItems.value = []
  detailVisible.value = true
  detailLoading.value = true
  try {
    const res = await getInboundDetailApi(row.inboundId)
    const data = res.data || {}
    detailRow.value = data.inbound || data || row
    detailItems.value = data.details || data.items || []
  } catch (_) {
    // keep basic row info
  } finally {
    detailLoading.value = false
  }
}

async function openQc(row) {
  const res = await getInboundDetailApi(row.inboundId)
  const details = res.data?.details || []
  if (!details.length) return ElMessage.warning('入库单没有可检验的明细')
  Object.assign(qcForm, { inboundId: row.inboundId, inboundNo: row.inboundNo, details: details.map(d => ({
    ...d, qcResult: 'PASS', sampleQuantity: Number(d.quantity), defectQuantity: 0, defectDescription: ''
  })) })
  qcVisible.value = true
}

async function handleExecuteQc() {
  let payload
  try {
    payload = inboundQcPayload(qcForm.details)
  } catch (error) {
    ElMessage.warning(error.message)
    return
  }
  qcSubmitting.value = true
  try {
    await executeInboundQcApi(qcForm.inboundId, payload)
    ElMessage.success('质检结果已提交')
    qcVisible.value = false
    loadData()
  } catch (_) {
    // handled by interceptor
  } finally {
    qcSubmitting.value = false
  }
}

async function doAction(type, row) {
  try {
    if (type === 'qc') {
      await submitInboundQcApi(row.inboundId)
      ElMessage.success('已提交质检')
    } else if (type === 'directStore') {
      await directStoreInboundApi(row.inboundId)
      ElMessage.success('已直接入库')
    } else if (type === 'store') {
      await storeInboundApi(row.inboundId)
      ElMessage.success('已确认上架')
    } else if (type === 'cancel') {
      const { value } = await ElMessageBox.prompt('请填写作废原因', '作废入库单', { inputValidator: v => !!v?.trim() || '请填写作废原因' })
      await cancelInboundApi(row.inboundId, value.trim())
      ElMessage.success('入库单已作废')
    } else if (type === 'delete') {
      await ElMessageBox.confirm(`确认删除入库单「${row.inboundNo}」？`, '提示', { type: 'warning' })
      await deleteInboundApi(row.inboundId)
      ElMessage.success('删除成功')
    }
    loadData()
  } catch (_) {
    // user cancelled or API error already notified
  }
}

onMounted(async () => { loadData(); await loadWarehouses() })

</script>

<style scoped>
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
.detail-header { display: flex; justify-content: space-between; align-items: center; margin: 12px 0 8px; font-weight: 600; font-size: 14px; }
</style>
