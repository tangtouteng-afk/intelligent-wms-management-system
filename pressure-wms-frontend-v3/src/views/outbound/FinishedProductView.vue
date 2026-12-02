<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input v-model="query.serialNo" placeholder="搜索成品序列号" clearable style="width: 260px" @keyup.enter="handleSearch" @clear="handleSearch" />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'outbound:product:create'" type="success" @click="openDialog()">新增成品</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="productId" label="ID" width="70" />
      <el-table-column prop="serialNo" label="成品序列号" min-width="150" />
      <el-table-column prop="productionBatchNo" label="生产批次" min-width="140" />
      <el-table-column prop="threadSpec" label="螺纹规格" width="110" />
      <el-table-column label="量程" width="120" align="center">
        <template #default="{ row }">{{ row.rangeMin ?? '-' }} ~ {{ row.rangeMax ?? '-' }}</template>
      </el-table-column>
      <el-table-column prop="accuracyClass" label="精度等级" width="95" align="center" />
      <el-table-column prop="qcResult" label="质检结果" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.qcResult === 'PASS' || row.qcResult === 'QUALIFIED' ? 'success' : 'info'" size="small">
            {{ row.qcResult || '-' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="productionDate" label="生产日期" width="115" />
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button link type="success" @click="openQcDialog(row)">质检记录</el-button>
          <el-button v-permission="'outbound:product:create'" link type="primary" @click="openDialog(row)">编辑</el-button>
          <el-button v-permission="'outbound:product:create'" link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.productId ? '编辑成品' : '新增成品'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="成品物料" prop="materialId">
          <PagedRemoteSelect v-model="form.materialId" source="material" placeholder="搜索成品物料" />
        </el-form-item>
        <el-form-item label="成品序列号" prop="serialNo">
          <el-input v-model="form.serialNo" />
        </el-form-item>
        <el-form-item label="生产批次" prop="productionBatchNo">
          <el-input v-model="form.productionBatchNo" />
        </el-form-item>
        <el-form-item label="螺纹规格">
          <el-select v-model="form.threadSpec" filterable allow-create default-first-option placeholder="选择或输入螺纹规格" style="width: 100%">
            <el-option label="M20*1.5" value="M20*1.5" />
            <el-option label="M14*1.5" value="M14*1.5" />
            <el-option label="G1/4" value="G1/4" />
            <el-option label="G1/2" value="G1/2" />
            <el-option label="NPT1/4" value="NPT1/4" />
            <el-option label="NPT1/2" value="NPT1/2" />
          </el-select>
        </el-form-item>
        <el-form-item label="量程下限"><el-input-number v-model="form.rangeMin" :precision="4" /></el-form-item>
        <el-form-item label="量程上限"><el-input-number v-model="form.rangeMax" :precision="4" /></el-form-item>
        <el-form-item label="生产日期"><el-date-picker v-model="form.productionDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item v-if="!form.productId" label="来源领料单">
          <PagedRemoteSelect v-model="form.pickId" source="pick" :query="{ status: 'COMPLETED' }" placeholder="搜索已完成领料单（选填）" />
        </el-form-item>
        <el-form-item v-if="!form.productId" label="生产工单号"><el-input v-model="form.workOrderNo" maxlength="50" /></el-form-item>
        <el-form-item label="精度等级">
          <el-input-number v-model="form.accuracyClass" :step="0.1" :precision="2" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 成品质检记录弹窗 -->
    <el-dialog v-model="qcVisible" :title="`质检记录 - ${qcProduct?.serialNo || ''}`" width="min(950px, 95vw)">
      <el-form label-width="90px" inline>
        <el-form-item label="设备编号"><el-input v-model="qcForm.equipmentId" maxlength="50" /></el-form-item>
        <el-form-item label="压力值"><el-input-number v-model="qcForm.pressureValue" :precision="4" /></el-form-item>
        <el-form-item label="温度"><el-input-number v-model="qcForm.temperature" :precision="2" /></el-form-item>
        <el-form-item label="湿度"><el-input-number v-model="qcForm.humidity" :min="0" :max="100" :precision="2" /></el-form-item>
        <el-form-item label="误差"><el-input-number v-model="qcForm.deviation" :min="-99.999" :max="99.999" :precision="3" /></el-form-item>
      </el-form>
      <div class="toolbar">
        <el-select v-model="qcForm.qcResult" style="width: 130px">
          <el-option label="合格 (PASS)" value="PASS" />
          <el-option label="不合格 (FAIL)" value="FAIL" />
        </el-select>
        <el-input v-model="qcForm.remark" placeholder="质检备注 / 测量值说明" clearable />
        <el-button v-permission="'outbound:product:qc'" type="primary" :loading="qcSubmitting" @click="handleAddQc">新增记录</el-button>
      </div>
      <el-alert title="质检记录保留用于追溯；更正结论请新增复检记录。" type="info" :closable="false" />
      <el-table v-loading="qcLoading" :data="qcList" border stripe size="small">
        <el-table-column prop="qcId" label="ID" width="70" />
        <el-table-column prop="qcResult" label="结论" width="100" align="center" />
        <el-table-column prop="equipmentId" label="设备编号" min-width="120" />
        <el-table-column prop="pressureValue" label="压力值" width="100" />
        <el-table-column prop="temperature" label="温度" width="90" />
        <el-table-column prop="humidity" label="湿度" width="90" />
        <el-table-column prop="deviation" label="误差" width="90" />
        <el-table-column prop="rawData" label="质检记录" min-width="180" show-overflow-tooltip />
        <el-table-column label="时间" width="160">
          <template #default="{ row }">{{ formatDateTime(row.qcDate || row.createdTime) }}</template>
        </el-table-column>
      </el-table>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getFinishedProductPageApi,
  createFinishedProductApi,
  updateFinishedProductApi,
  deleteFinishedProductApi,
  getProductQcRecordsApi,
  addProductQcRecordApi
} from '@/api/outbound'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, serialNo: '' })
const dialogVisible = ref(false)
const formRef = ref(null)

const qcVisible = ref(false)
const qcLoading = ref(false)
const qcSubmitting = ref(false)
const qcProduct = ref(null)
const qcList = ref([])
const emptyQcForm = () => ({ qcResult: 'PASS', remark: '', equipmentId: '', pressureValue: null, temperature: null, humidity: null, deviation: null })
const qcForm = reactive(emptyQcForm())

async function openQcDialog(row) {
  qcProduct.value = row
  Object.assign(qcForm, emptyQcForm())
  qcVisible.value = true
  await loadQcList()
}

async function loadQcList() {
  if (!qcProduct.value?.productId) return
  qcLoading.value = true
  try {
    const res = await getProductQcRecordsApi(qcProduct.value.productId)
    qcList.value = Array.isArray(res.data) ? res.data : (res.data?.rows || [])
  } finally {
    qcLoading.value = false
  }
}

async function handleAddQc() {
  if (!qcProduct.value?.productId) return
  qcSubmitting.value = true
  try {
    await addProductQcRecordApi({
      productId: qcProduct.value.productId,
      qcResult: qcForm.qcResult,
      equipmentId: qcForm.equipmentId,
      pressureValue: qcForm.pressureValue,
      temperature: qcForm.temperature,
      humidity: qcForm.humidity,
      deviation: qcForm.deviation,
      rawData: qcForm.remark
    })
    ElMessage.success('质检记录已添加')
    Object.assign(qcForm, emptyQcForm())
    loadQcList()
    loadData()
  } finally {
    qcSubmitting.value = false
  }
}

const form = reactive({
  productId: null,
  materialId: null,
  serialNo: '',
  productionBatchNo: '',
  threadSpec: '',
  rangeMin: 0,
  rangeMax: 1.6,
  productionDate: '',
  pickId: null,
  workOrderNo: '',
  accuracyClass: 1.6
})

const rules = {
  materialId: [{ required: true, message: '请选择成品物料', trigger: 'change' }],
  serialNo: [{ required: true, message: '请输入成品序列号', trigger: 'blur' }],
  productionBatchNo: [{ required: true, message: '请输入生产批次', trigger: 'blur' }]
}

const statusMap = {
  REGISTERED: { label: '待入库', type: 'warning' },
  IN_STOCK: { label: '在库', type: 'success' },
  OUTBOUND: { label: '已出库', type: 'info' },
  QC_FAIL: { label: '质检不合格', type: 'danger' },
  OUT_STOCK: { label: '已出库', type: 'info' },
  SHIPPED: { label: '已发货', type: 'info' },
  PENDING_QC: { label: '待质检', type: 'warning' },
  QUALIFIED: { label: '合格', type: 'success' },
  UNQUALIFIED: { label: '不合格', type: 'danger' }
}
const statusLabel = s => statusMap[s]?.label || String(s ?? '-')
const statusType = s => statusMap[s]?.type || 'info'

async function loadData() {
  loading.value = true
  try {
    const res = await getFinishedProductPageApi(query)
    const page = res.data || {}
    tableData.value = page.rows || page.list || page.records || []
    total.value = page.total || 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadData()
}

function openDialog(row) {
  Object.assign(form, {
    productId: row?.productId ?? null,
    materialId: row?.materialId ?? null,
    serialNo: row?.serialNo ?? '',
    productionBatchNo: row?.productionBatchNo ?? '',
    threadSpec: row?.threadSpec ?? '',
    rangeMin: row?.rangeMin ?? 0,
    rangeMax: row?.rangeMax ?? 1.6,
    productionDate: row?.productionDate ?? null,
    pickId: null,
    workOrderNo: '',
    accuracyClass: row?.accuracyClass ?? 1.6
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (form.rangeMin == null || form.rangeMax == null || Number(form.rangeMin) > Number(form.rangeMax)) {
    return ElMessage.warning('请填写有效量程，下限不能大于上限')
  }
  submitting.value = true
  try {
    if (form.productId) {
      await updateFinishedProductApi({ ...form })
      ElMessage.success('更新成功')
    } else {
      await createFinishedProductApi({ ...form })
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除成品「${row.serialNo || row.productId}」？`, '提示', { type: 'warning' })
  await deleteFinishedProductApi(row.productId)
  ElMessage.success('删除成功')
  loadData()
}

onMounted(loadData)

</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
