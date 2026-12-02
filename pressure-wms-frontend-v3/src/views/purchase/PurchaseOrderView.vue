<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索采购单号 / ERP单号"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px" @change="handleSearch">
        <el-option v-for="(cfg, key) in statusMap" :key="key" :label="cfg.label" :value="key" />
      </el-select>
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'purchase:order:create'" type="success" @click="openCreate">新增采购单</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="poNo" label="采购单号" min-width="160" />
      <el-table-column prop="erpPoNo" label="ERP 单号" min-width="130" />
      <el-table-column prop="totalAmount" label="总金额" width="110" align="right" />
      <el-table-column label="状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="orderDate" label="下单日期" width="115" />
      <el-table-column prop="expectedDeliveryDate" label="预计交期" width="115" />
      <el-table-column label="操作" width="290" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openDetail(row)">详情</el-button>
          <el-button
            v-if="isEditableStatus(row.status) && $hasPerm('purchase:order:update')"
            link
            type="primary"
            @click="doAction('submit', row)"
          >提交</el-button>
          <el-button
            v-if="isPendingApproval(row.status) && $hasPerm('purchase:order:approve')"
            link
            type="success"
            @click="doAction('approve', row)"
          >审批</el-button>
          <el-button
            v-if="isPendingApproval(row.status) && $hasPerm('purchase:order:approve')"
            link
            type="warning"
            @click="doAction('reject', row)"
          >驳回</el-button>
          <el-button
            v-if="['APPROVED', 'RECEIVED'].includes(row.status) && $hasPerm('purchase:inbound:create')"
            link
            type="success"
            @click="openGenerateInbound(row)"
          >生成入库单</el-button>
          <el-button
            v-if="row.status === 'APPROVED' && $hasPerm('purchase:order:approve')"
            link
            type="info"
            @click="doAction('close', row)"
          >关闭</el-button>
          <el-button
            v-if="(isEditableStatus(row.status) || row.status === 'REJECTED') && $hasPerm('purchase:order:delete')"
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

    <el-dialog v-model="generateVisible" title="生成采购入库单" width="460px" destroy-on-close :close-on-click-modal="!generating" :close-on-press-escape="!generating" :show-close="!generating">
      <el-form ref="generateRef" :model="generateForm" label-width="90px">
        <el-form-item label="采购单号">{{ generateForm.poNo }}</el-form-item>
        <el-form-item label="目标仓库" prop="storageId" :rules="[{ required: true, message: '请选择目标仓库', trigger: 'change' }]">
          <el-select v-model="generateForm.storageId" :loading="loadingStorages" :disabled="generating" filterable placeholder="请选择启用的仓库" no-data-text="暂无启用仓库" style="width: 100%">
            <el-option v-for="s in storages" :key="s.storageId" :value="s.storageId" :label="`${s.storageName} (${s.storageCode || s.storageId})`" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button :disabled="generating" @click="generateVisible = false">取消</el-button>
        <el-button type="primary" :loading="generating" :disabled="loadingStorages || !storages.length" @click="generateInbound">生成入库单</el-button>
      </template>
    </el-dialog>

    <!-- 新增采购单（含物料明细行） -->
    <el-dialog v-model="createVisible" title="新增采购订单" width="760px" destroy-on-close>
      <el-form ref="createRef" :model="createForm" :rules="createRules" label-width="95px">
        <el-row :gutter="12">
          <el-col :span="12">
            <el-form-item label="供应商" prop="supplierId">
              <PagedRemoteSelect v-model="createForm.supplierId" source="supplier" placeholder="搜索供应商" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="下单日期" prop="orderDate">
              <el-date-picker v-model="createForm.orderDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="预计交期">
              <el-date-picker v-model="createForm.expectedDeliveryDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="订单总额">
              <el-input :model-value="computedTotalAmount.toFixed(2)" disabled />
            </el-form-item>
          </el-col>
        </el-row>

        <div class="detail-header">
          <span>采购物料明细</span>
          <el-button type="primary" plain size="small" @click="addDetailRow">+ 添加物料</el-button>
        </div>
        <el-table :data="createForm.details" border size="small">
          <el-table-column label="物料" min-width="220">
            <template #default="{ row }">
              <PagedRemoteSelect v-model="row.materialId" source="material" @change="(id, material) => onMaterialChange(row, material)" />
            </template>
          </el-table-column>
          <el-table-column label="数量" width="130">
            <template #default="{ row }">
              <el-input-number v-model="row.quantity" :min="1" :precision="2" size="small" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="单价" width="130">
            <template #default="{ row }">
              <el-input-number v-model="row.unitPrice" :min="0" :precision="2" size="small" style="width: 100%" />
            </template>
          </el-table-column>
          <el-table-column label="小计" width="100" align="right">
            <template #default="{ row }">{{ ((row.quantity || 0) * (row.unitPrice || 0)).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="70" align="center">
            <template #default="{ $index }">
              <el-button link type="danger" @click="removeDetailRow($index)">移除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleCreate">保存</el-button>
      </template>
    </el-dialog>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailVisible" title="采购订单详情" width="680px">
      <div v-loading="detailLoading">
        <el-descriptions v-if="detailRow" :column="2" border size="small">
          <el-descriptions-item label="采购单号">{{ detailRow.poNo }}</el-descriptions-item>
          <el-descriptions-item label="ERP 单号">{{ detailRow.erpPoNo || '-' }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusLabel(detailRow.status) }}</el-descriptions-item>
          <el-descriptions-item label="总金额">{{ detailRow.totalAmount ?? 0 }}</el-descriptions-item>
          <el-descriptions-item label="下单日期">{{ detailRow.orderDate || '-' }}</el-descriptions-item>
          <el-descriptions-item label="预计交期">{{ detailRow.expectedDeliveryDate || '-' }}</el-descriptions-item>
        </el-descriptions>

        <el-table v-if="detailItems.length" :data="detailItems" border size="small" style="margin-top: 14px">
          <el-table-column prop="materialCode" label="物料编码" width="130" />
          <el-table-column prop="materialName" label="物料名称" min-width="150" />
          <el-table-column prop="quantity" label="采购数量" width="100" align="right" />
          <el-table-column prop="unitPrice" label="单价" width="100" align="right" />
        </el-table>
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getPurchaseOrderPageApi,
  getPurchaseOrderDetailApi,
  createPurchaseOrderApi,
  generateInboundFromPoApi,
  submitPurchaseOrderApi,
  approvePurchaseOrderApi,
  rejectPurchaseOrderApi,
  closePurchaseOrderApi,
  deletePurchaseOrderApi
} from '@/api/purchase'
import { getStorageListApi } from '@/api/basicData'
import { purchaseOrderPayload } from '@/utils/wmsContracts'

const generateVisible = ref(false)
const generating = ref(false)
const loadingStorages = ref(false)
const generateRef = ref(null)
const storages = ref([])
const generateForm = reactive({ poId: null, poNo: '', storageId: null })
let storageRequestVersion = 0

async function openGenerateInbound(row) {
  const version = ++storageRequestVersion
  Object.assign(generateForm, { poId: row.poId, poNo: row.poNo, storageId: null })
  storages.value = []
  generateVisible.value = true
  loadingStorages.value = true
  try {
    const res = await getStorageListApi()
    if (version === storageRequestVersion) storages.value = (res.data || []).filter(s => Number(s.status) === 1)
  } catch (_) {
    // The request interceptor displays the API error.
  } finally {
    if (version === storageRequestVersion) loadingStorages.value = false
  }
}

async function generateInbound() {
  if (generating.value || !await generateRef.value?.validate().catch(() => false)) return
  generating.value = true
  try {
    await generateInboundFromPoApi(generateForm.poId, generateForm.storageId)
    ElMessage.success('已生成入库单')
    generateVisible.value = false
    await loadData()
  } catch (_) {
    // The request interceptor displays the API error.
  } finally {
    generating.value = false
  }
}

const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', status: '' })

const createVisible = ref(false)
const createRef = ref(null)
const createForm = reactive({
  supplierId: null,
  orderDate: '',
  expectedDeliveryDate: '',
  details: []
})
const createRules = {
  supplierId: [{ required: true, message: '请选择供应商', trigger: 'change' }],
  orderDate: [{ required: true, message: '请选择下单日期', trigger: 'change' }]
}

const detailVisible = ref(false)
const detailLoading = ref(false)
const detailRow = ref(null)
const detailItems = ref([])

const statusMap = {
  CREATED: { label: '已创建', type: 'info' },
  DRAFT: { label: '草稿', type: 'info' },
  PENDING: { label: '待审批', type: 'warning' },
  SUBMITTED: { label: '待审批', type: 'warning' },
  APPROVED: { label: '已审批', type: 'success' },
  REJECTED: { label: '已驳回', type: 'danger' },
  PARTIAL_RECEIVED: { label: '部分收货', type: 'warning' },
  RECEIVED: { label: '已收货', type: 'success' },
  CLOSED: { label: '已关闭', type: 'info' },
  CANCELLED: { label: '已取消', type: 'danger' }
}
const statusLabel = s => statusMap[s]?.label || String(s ?? '-')
const statusType = s => statusMap[s]?.type || 'info'
const isEditableStatus = s => s === 'CREATED' || s === 'DRAFT'
const isPendingApproval = s => s === 'PENDING' || s === 'SUBMITTED'

const computedTotalAmount = computed(() =>
  createForm.details.reduce((sum, item) => sum + Number(item.quantity || 0) * Number(item.unitPrice || 0), 0)
)

async function loadData() {
  loading.value = true
  try {
    const poNo = query.keyword.trim()
    const res = await getPurchaseOrderPageApi({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      poNo: poNo || undefined,
      status: query.status || undefined
    })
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

function addDetailRow() {
  createForm.details.push({ materialId: null, quantity: 1, unitPrice: 0 })
}

function removeDetailRow(index) {
  createForm.details.splice(index, 1)
}

function onMaterialChange(row, mat) {
  if (mat && mat.unitPrice != null && !row.unitPrice) {
    row.unitPrice = Number(mat.unitPrice) || 0
  }
}

function openCreate() {
  Object.assign(createForm, {
    supplierId: null,
    orderDate: new Date().toISOString().slice(0, 10),
    expectedDeliveryDate: '',
    details: [{ materialId: null, quantity: 1, unitPrice: 0 }]
  })
  createVisible.value = true
}

async function openDetail(row) {
  detailRow.value = row
  detailItems.value = []
  detailVisible.value = true
  detailLoading.value = true
  try {
    const res = await getPurchaseOrderDetailApi(row.poId)
    const data = res.data || {}
    detailRow.value = data.order || data || row
    detailItems.value = data.details || data.items || []
  } catch (_) {
    // keep basic row info
  } finally {
    detailLoading.value = false
  }
}

async function handleCreate() {
  const valid = await createRef.value?.validate().catch(() => false)
  if (!valid) return
  let payload
  try { payload = purchaseOrderPayload(createForm) } catch (error) { return ElMessage.warning(error.message) }
  submitting.value = true
  try {
    await createPurchaseOrderApi(payload)
    ElMessage.success('采购订单创建成功')
    createVisible.value = false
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
      await submitPurchaseOrderApi(row.poId)
      ElMessage.success('已提交审批')
    } else if (type === 'approve') {
      await approvePurchaseOrderApi(row.poId)
      ElMessage.success('审批通过')
    } else if (type === 'reject') {
      const { value } = await ElMessageBox.prompt('请输入驳回原因', '驳回采购单', { inputPattern: /.+/, inputErrorMessage: '请输入原因' })
      await rejectPurchaseOrderApi(row.poId, value)
      ElMessage.success('已驳回')
    } else if (type === 'close') {
      await closePurchaseOrderApi(row.poId)
      ElMessage.success('已关闭')
    } else if (type === 'delete') {
      await ElMessageBox.confirm(`确认删除采购单「${row.poNo}」？`, '提示', { type: 'warning' })
      await deletePurchaseOrderApi(row.poId)
      ElMessage.success('删除成功')
    }
    loadData()
  } catch (_) {
    // user cancelled or API error already notified
  }
}

onMounted(loadData)

</script>

<style scoped>
.toolbar { display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
.detail-header { display: flex; justify-content: space-between; align-items: center; margin: 12px 0 8px; font-weight: 600; font-size: 14px; }
</style>
