<template>
  <el-card shadow="never">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- Tab 1: 领料申请 -->
      <el-tab-pane label="领料申请" name="application">
        <div class="toolbar">
          <el-input
            v-model="query.keyword"
            placeholder="搜索申请单号"
            clearable
            style="width: 260px"
            @keyup.enter="handleSearch"
            @clear="handleSearch"
          />
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button v-permission="'inventory:pick:apply'" type="success" @click="openDialog">新建领料申请</el-button>
        </div>

        <el-table v-loading="loading" :data="tableData" border stripe>
          <el-table-column prop="applicationNo" label="申请单号" min-width="155" />
          <el-table-column prop="prodWorkOrderNo" label="关联工单" min-width="140" />
          <el-table-column prop="materialName" label="申请物料" min-width="140" show-overflow-tooltip />
          <el-table-column prop="applicantName" label="申请人" width="95" />
          <el-table-column prop="approverName" label="审批人" width="95" />
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="申请时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createdTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="250" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="isEditable(row.status) && $hasPerm('inventory:pick:apply')"
                link
                type="primary"
                @click="doAction('submit', row)"
              >提交</el-button>
              <el-button
                v-if="isPendingApproval(row.status) && $hasPerm('inventory:pick:approve')"
                link
                type="success"
                @click="doAction('approve', row)"
              >审批</el-button>
              <el-button
                v-if="isPendingApproval(row.status) && $hasPerm('inventory:pick:approve')"
                link
                type="warning"
                @click="doAction('reject', row)"
              >驳回</el-button>
              <el-button
                v-if="row.status === 'APPROVED' && $hasPerm('inventory:pick:execute')"
                link
                type="primary"
                @click="handleCreateDoc(row)"
              >生成领料单</el-button>
              <el-button
                v-if="(isEditable(row.status) || row.status === 'REJECTED') && $hasPerm('inventory:pick:delete')"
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
      </el-tab-pane>

      <!-- Tab 2: 领料单执行 -->
      <el-tab-pane label="领料单" name="document">
        <div class="toolbar">
          <el-input
            v-model="docQuery.keyword"
            placeholder="搜索领料单号 / 申请单号"
            clearable
            style="width: 260px"
            @keyup.enter="loadDocs"
            @clear="loadDocs"
          />
          <el-button type="primary" @click="loadDocs">查询</el-button>
        </div>
        <el-table v-loading="loadingDoc" :data="docList" border stripe>
          <el-table-column prop="pickNo" label="领料单号" min-width="160" />
          <el-table-column prop="applicationId" label="申请ID" width="90" />
          <el-table-column prop="totalQuantity" label="领料总数" width="95" align="right" />
          <el-table-column label="状态" width="105" align="center">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="165">
            <template #default="{ row }">{{ formatDateTime(row.createdTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="340" fixed="right">
            <template #default="{ row }">
              <el-button link @click="openWork(row, 'view')">明细</el-button>
              <el-button v-if="row.status === 'CREATED'" v-permission="'inventory:pick:execute'" link type="primary" @click="openWork(row, 'execute')">配料锁库</el-button>
              <el-button v-if="row.status === 'COMPLETED'" v-permission="'inventory:pick:execute'" link type="warning" @click="openWork(row, 'return')">退料</el-button>
              <el-button
                v-if="canCheckDoc(row.status) && $hasPerm('inventory:pick:execute')"
                link
                type="primary"
                @click="openWork(row, 'check')"
              >复核</el-button>
              <el-button
                v-if="canCompleteDoc(row.status) && $hasPerm('inventory:pick:execute')"
                link
                type="success"
                @click="doDocAction('complete', row)"
              >完成</el-button>
              <el-button
                v-if="isEditable(row.status) && $hasPerm('inventory:pick:execute')"
                link
                type="danger"
                @click="doDocAction('delete', row)"
              >删除</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <el-pagination
            v-model:current-page="docQuery.pageNum"
            v-model:page-size="docQuery.pageSize"
            :total="docTotal"
            :page-sizes="[10, 20, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadDocs"
            @size-change="loadDocs"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="dialogVisible" title="新建领料申请" width="500px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="申请物料" prop="materialId">
          <el-select v-model="form.materialId" filterable placeholder="选择物料" style="width: 100%">
            <el-option
              v-for="m in materialOptions"
              :key="m.materialId"
              :label="`${m.materialCode} - ${m.materialName}`"
              :value="m.materialId"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="申请数量" prop="quantity">
          <el-input-number v-model="form.quantity" :min="1" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="关联工单号">
          <el-input v-model="form.workOrderNo" placeholder="选填，留空自动生成" />
        </el-form-item>
        <el-form-item label="备注说明">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">提交申请</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="chooseStorage" title="选择领料仓库" width="420px">
      <el-select v-model="selectedStorage" placeholder="选择已启用仓库"><el-option v-for="s in storages" :key="s.storageId" :label="s.storageName" :value="s.storageId" /></el-select>
      <template #footer><el-button @click="chooseStorage = false">取消</el-button><el-button type="primary" :loading="working" @click="generateDocument">生成领料单</el-button></template>
    </el-dialog>
    <el-dialog v-model="workVisible" :title="`${workTitles[workMode]} ${workDoc.pickNo || ''}`" width="1050px">
      <el-alert v-if="workMode === 'execute'" title="从所选仓库选择库存并填写计划数量，提交后锁定库存；复核填写实发量，签收完成时扣减。最多显示200条，请按批次搜索。" type="info" :closable="false" />
      <div v-if="workMode === 'execute'" class="toolbar"><el-input v-model="stockBatch" placeholder="搜索批次" clearable /><el-button @click="loadStock">查询库存</el-button></div>
      <el-table :data="workRows" border>
        <el-table-column v-if="workMode === 'view' || workMode === 'return'" type="expand">
          <template #default="{ row }">
            <p v-if="row.checkRemark">校验备注：{{ row.checkRemark }}</p>
            <el-table :data="row.returns || []" empty-text="暂无逐笔退料记录">
              <el-table-column prop="createdTime" label="退料时间" />
              <el-table-column prop="quantity" label="退料数量" />
              <el-table-column prop="operatorId" label="操作人ID" />
              <el-table-column prop="reason" label="退料原因" />
            </el-table>
          </template>
        </el-table-column>
        <el-table-column prop="materialId" label="物料ID" width="90" />
        <el-table-column label="库位" min-width="100"><template #default="{ row }">{{ locationMap[row.locationId]?.locationCode || row.locationId }}</template></el-table-column>
        <el-table-column prop="batchNo" label="批次" min-width="130" />
        <el-table-column v-if="workMode === 'execute'" prop="availableQuantity" label="可用数量" width="100" />
        <el-table-column v-if="workMode === 'execute'" label="本次计划" width="170"><template #default="{ row }"><el-input-number v-model="row.plannedQuantity" :min="0" :max="Number(row.availableQuantity)" :precision="2" controls-position="right" /></template></el-table-column>
        <el-table-column v-else prop="plannedQuantity" label="计划数量" width="100" />
        <el-table-column label="实发数量" width="170"><template #default="{ row }"><el-input-number v-if="workMode === 'check'" v-model="row.actualQuantity" :min="0" :precision="2" controls-position="right" /><span v-else>{{ row.actualQuantity ?? '-' }}</span></template></el-table-column>
        <el-table-column v-if="workMode === 'check'" label="复核结论" width="130"><template #default="{ row }"><el-select v-model="row.checkStatus"><el-option label="通过" value="PASS" /><el-option label="不通过" value="FAIL" /></el-select></template></el-table-column>
        <el-table-column v-if="workMode === 'return'" prop="returnedQuantity" label="已退数量" width="100" />
        <el-table-column v-if="workMode === 'return'" label="本次退料" width="170"><template #default="{ row }"><el-input-number v-model="row.returnQuantity" :min="0" :max="Number(row.actualQuantity || 0) - Number(row.returnedQuantity || 0)" :precision="2" controls-position="right" /></template></el-table-column>
      </el-table>
      <el-input v-if="workMode === 'return'" v-model="returnReason" placeholder="填写退料原因" style="margin-top: 16px" />
      <template #footer><el-button @click="workVisible = false">关闭</el-button><el-button v-if="workMode !== 'view'" v-permission="'inventory:pick:execute'" type="primary" :loading="working" @click="submitWork">提交</el-button></template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getPickMaterialOptionsApi,
  getPickApplicationPageApi,
  addPickApplicationApi,
  submitPickApplicationApi,
  approvePickApplicationApi,
  rejectPickApplicationApi,
  deletePickApplicationApi,
  getPickDocumentPageApi,
  createPickDocumentApi,
  checkPickApi,
  completePickApi,
  deletePickDocumentApi,
  getPickDetailsApi,
  executePickApi,
  returnPickApi,
  getInventoryPageApi
} from '@/api/inventory'
import { formatDateTime } from '@/utils/format'
import { getStorageListApi, getLocationListApi } from '@/api/basicData'
import { pickApplicationPayload, pickReturnPayload } from '@/utils/wmsContracts'

const activeTab = ref('application')
const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const materialOptions = ref([])
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

const loadingDoc = ref(false)
const docList = ref([])
const docTotal = ref(0)
const docQuery = reactive({ pageNum: 1, pageSize: 10, keyword: '' })

const dialogVisible = ref(false)
const formRef = ref(null)
const form = reactive({ materialId: null, quantity: 1, workOrderNo: '', remark: '' })
const rules = {
  materialId: [{ required: true, message: '请选择物料', trigger: 'change' }],
  quantity: [{ required: true, message: '请输入申请数量', trigger: 'blur' }]
}

const statusMap = {
  CREATED: { label: '已创建', type: 'info' },
  DRAFT: { label: '草稿', type: 'info' },
  PENDING: { label: '待处理', type: 'warning' },
  SUBMITTED: { label: '待审批', type: 'warning' },
  APPROVED: { label: '已通过', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' },
  PICKING: { label: '领料中', type: 'warning' },
  CHECKING: { label: '复核中', type: 'primary' },
  CHECKED: { label: '已复核', type: 'primary' },
  COMPLETED: { label: '已完成', type: 'success' }
}
const statusLabel = s => statusMap[s]?.label || String(s ?? '-')
const statusType = s => statusMap[s]?.type || 'info'
const isEditable = s => s === 'CREATED' || s === 'DRAFT' || s === 'PENDING'
const isPendingApproval = s => s === 'PENDING' || s === 'SUBMITTED'
const canCheckDoc = s => s === 'PICKING'
const canCompleteDoc = s => s === 'CHECKING'

async function loadData() {
  loading.value = true
  try {
    const res = await getPickApplicationPageApi(query)
    const page = res.data || {}
    tableData.value = page.rows || page.list || page.records || []
    total.value = page.total || 0
  } catch (_) {
    tableData.value = []
  } finally {
    loading.value = false
  }
}

async function loadDocs() {
  loadingDoc.value = true
  try {
    const res = await getPickDocumentPageApi(docQuery)
    const page = res.data || {}
    docList.value = page.rows || page.list || page.records || []
    docTotal.value = page.total || 0
  } catch (_) {
    docList.value = []
  } finally {
    loadingDoc.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function handleTabChange(name) {
  if (name === 'document') loadDocs()
}

function openDialog() {
  Object.assign(form, { materialId: null, quantity: 1, workOrderNo: '', remark: '' })
  dialogVisible.value = true
}

async function handleCreate() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    await addPickApplicationApi(pickApplicationPayload(form))
    ElMessage.success('领料申请创建成功')
    dialogVisible.value = false
    loadData()
  } catch (_) {
    // handled by interceptor
  } finally {
    submitting.value = false
  }
}

async function doAction(type, row) {
  try {
    if (type === 'submit') {
      await submitPickApplicationApi(row.applicationId)
      ElMessage.success('已提交审批')
    } else if (type === 'approve') {
      await approvePickApplicationApi(row.applicationId)
      ElMessage.success('审批通过')
    } else if (type === 'reject') {
      const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回领料申请', { inputPattern: /.+/, inputErrorMessage: '请输入原因' })
      await rejectPickApplicationApi(row.applicationId, value)
      ElMessage.success('已驳回')
    } else if (type === 'delete') {
      await ElMessageBox.confirm(`确认删除领料申请「${row.applicationNo}」？`, '提示', { type: 'warning' })
      await deletePickApplicationApi(row.applicationId)
      ElMessage.success('删除成功')
    }
    loadData()
  } catch (_) {
    // cancelled or error already notified
  }
}

async function handleCreateDoc(row) {
  pendingApplication.value = row
  selectedStorage.value = null
  chooseStorage.value = true
}

async function generateDocument() {
  if (!selectedStorage.value) return ElMessage.warning('请选择领料仓库')
  working.value = true
  try {
    await createPickDocumentApi(pendingApplication.value.applicationId, selectedStorage.value)
    ElMessage.success('已生成领料单')
    chooseStorage.value = false
    activeTab.value = 'document'
    await Promise.all([loadDocs(), loadData()])
  } finally { working.value = false }
}

async function doDocAction(type, row) {
  try {
    if (type === 'complete') {
      const { value } = await ElMessageBox.prompt('请输入签收人姓名', '签收完成', { inputPattern: /\S+/, inputErrorMessage: '请填写签收人' })
      await completePickApi(row.pickId, value)
      ElMessage.success('领料单已完成')
    } else if (type === 'delete') {
      await ElMessageBox.confirm(`确认删除领料单「${row.pickNo}」？`, '提示', { type: 'warning' })
      await deletePickDocumentApi(row.pickId)
      ElMessage.success('删除成功')
    }
    loadDocs()
  } catch (_) {
    // cancelled or error already notified
  }
}

const chooseStorage = ref(false)
const selectedStorage = ref(null)
const pendingApplication = ref(null)
const storages = ref([])
const locationMap = ref({})
const workVisible = ref(false)
const working = ref(false)
const workMode = ref('view')
const workDoc = ref({})
const workRows = ref([])
const stockBatch = ref('')
const returnReason = ref('')
let returnRequestId
const workTitles = { view: '领料明细', execute: '配料锁库', check: '实发复核', return: '领料退料' }
async function loadStock() {
  const res = await getInventoryPageApi({ page: 1, size: 200, storageId: workDoc.value.storageId, materialId: workDoc.value.materialId, batchNo: stockBatch.value })
  workRows.value = (res.data.rows || []).filter(r => String(locationMap.value[r.locationId]?.storageId) === String(workDoc.value.storageId) && Number(r.availableQuantity) > 0)
    .map(r => ({ ...r, plannedQuantity: 0 }))
}
async function openWork(row, mode) {
  workDoc.value = row
  workMode.value = mode
  stockBatch.value = ''
  returnRequestId = null
  returnReason.value = ''
  if (mode === 'execute') await loadStock()
  else {
    const res = await getPickDetailsApi(row.pickId)
    workRows.value = (res.data || []).map(d => ({ ...d, actualQuantity: d.actualQuantity ?? d.plannedQuantity, checkStatus: d.checkStatus === 'FAIL' ? 'FAIL' : 'PASS', returnQuantity: 0 }))
  }
  workVisible.value = true
}
async function submitWork() {
  if (working.value) return
  let data
  try {
    if (workMode.value === 'return') {
      data = pickReturnPayload(workRows.value, returnReason.value)
      returnRequestId ??= Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, '0')).join('')
      data.requestId = returnRequestId
    }
    else if (workMode.value === 'execute') {
      data = workRows.value.filter(d => Number(d.plannedQuantity) > 0).map(d => ({ materialId: d.materialId, locationId: d.locationId, batchNo: d.batchNo, plannedQuantity: d.plannedQuantity }))
      if (!data.length) throw new Error('请填写至少一条大于0的计划数量')
    } else {
      data = workRows.value.map(d => ({ detailId: d.detailId, actualQuantity: d.actualQuantity, checkStatus: d.checkStatus }))
      if (!data.length || data.some(d => d.actualQuantity == null || Number(d.actualQuantity) < 0)) throw new Error('请逐项填写实发数量')
    }
  } catch (e) { return ElMessage.warning(e.message) }
  working.value = true
  try {
    if (workMode.value === 'return') await returnPickApi(workDoc.value.pickId, data)
    else if (workMode.value === 'execute') await executePickApi(workDoc.value.pickId, data)
    else await checkPickApi(workDoc.value.pickId, data)
    workVisible.value = false
    await loadDocs()
    ElMessage.success('操作成功')
  } finally { working.value = false }
}

onMounted(async () => {
  loadData()
  const res = await getPickMaterialOptionsApi().catch(() => ({ data: [] }))
  materialOptions.value = res.data || []
  const [s, l] = await Promise.all([getStorageListApi(), getLocationListApi()])
  storages.value = (s.data || []).filter(r => r.status !== 0)
  locationMap.value = Object.fromEntries((l.data || []).map(r => [r.locationId, r]))
})
</script>

<style scoped>
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
