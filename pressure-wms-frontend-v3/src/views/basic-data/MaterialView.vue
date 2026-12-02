<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索物料编码 / 名称 / 规格"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'basic:material:create'" type="success" @click="openDialog()">新增物料</el-button>
      <el-button v-permission="'basic:material:delete'" type="danger" plain :disabled="selectedIds.length === 0" @click="handleBatchDelete">
        批量删除 ({{ selectedIds.length }})
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="46" align="center" />
      <el-table-column prop="materialCode" label="物料编码" min-width="130" />
      <el-table-column prop="materialName" label="物料名称" min-width="150" show-overflow-tooltip />
      <el-table-column prop="specification" label="规格型号" min-width="130" show-overflow-tooltip />
      <el-table-column prop="category" label="分类" width="110" />
      <el-table-column prop="unit" label="单位" width="80" align="center" />
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-switch
            :model-value="row.status === 1"
            @change="val => handleToggleStatus(row, val ? 1 : 0)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-permission="'basic:material:update'" link type="primary" @click="openDialog(row)">编辑</el-button>
          <el-button v-permission="'basic:material:delete'" link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.materialId ? '编辑物料' : '新增物料'" width="520px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="物料编码" prop="materialCode">
          <el-input v-model="form.materialCode" :placeholder="form.materialId ? '请输入物料编码' : '留空则系统自动生成'" />
        </el-form-item>
        <el-form-item label="物料名称" prop="materialName">
          <el-input v-model="form.materialName" />
        </el-form-item>
        <el-form-item label="规格型号">
          <el-input v-model="form.specification" />
        </el-form-item>
        <el-form-item label="物料分类" prop="category">
          <el-select v-model="form.category" filterable allow-create default-first-option placeholder="选择或输入物料分类" style="width: 100%">
            <el-option label="原材料" value="原材料" />
            <el-option label="半成品" value="半成品" />
            <el-option label="成品" value="成品" />
            <el-option label="辅料配件" value="辅料配件" />
          </el-select>
        </el-form-item>
        <el-form-item label="计量单位" prop="unit">
          <el-select v-model="form.unit" filterable allow-create default-first-option placeholder="选择或输入计量单位" style="width: 100%">
            <el-option label="个" value="个" />
            <el-option label="台" value="台" />
            <el-option label="套" value="套" />
            <el-option label="支" value="支" />
            <el-option label="件" value="件" />
            <el-option label="kg" value="kg" />
            <el-option label="m" value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="参考单价"><el-input-number v-model="form.unitPrice" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="最低库存"><el-input-number v-model="form.minStock" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="最高库存"><el-input-number v-model="form.maxStock" :min="0" :precision="2" /></el-form-item>
        <el-form-item label="采购提前期"><el-input-number v-model="form.leadTime" :min="0" :precision="0" /> 天</el-form-item>
        <el-form-item label="供应商">
          <PagedRemoteSelect v-model="form.supplierId" source="supplier" placeholder="搜索供应商" />
        </el-form-item>
        <el-form-item label="批次管理">
          <el-switch v-model="form.isBatchManaged" :active-value="1" :inactive-value="0" />
        </el-form-item>
        <el-form-item label="分管仓管员">
          <el-select v-model="form.managerId" placeholder="选择分管仓管员" clearable style="width: 100%">
            <el-option
              v-for="u in warehouseAdmins"
              :key="u.userId"
              :label="`${u.realName || u.username} (${u.username})`"
              :value="u.userId"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">保存</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getMaterialPageApi,
  createMaterialApi,
  updateMaterialApi,
  updateMaterialStatusApi,
  deleteMaterialApi,
  deleteBatchMaterialsApi,
  getWarehouseAdminsApi
} from '@/api/basicData'

const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const selectedIds = ref([])
const warehouseAdmins = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })
const dialogVisible = ref(false)
const formRef = ref(null)
const form = reactive({
  materialId: null,
  materialCode: '',
  materialName: '',
  specification: '',
  category: '原材料',
  unit: '个',
  unitPrice: null,
  minStock: null,
  maxStock: null,
  leadTime: null,
  supplierId: null,
  managerId: null,
  isBatchManaged: 1,
  status: 1
})

const rules = {
  materialName: [{ required: true, message: '请输入物料名称', trigger: 'blur' }],
  category: [{ required: true, message: '请输入物料分类', trigger: 'blur' }],
  unit: [{ required: true, message: '请输入计量单位', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  try {
    const res = await getMaterialPageApi({ ...query, keyword: query.keyword.trim() })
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
    materialId: row?.materialId ?? null,
    materialCode: row?.materialCode ?? '',
    materialName: row?.materialName ?? '',
    specification: row?.specification ?? '',
    category: row?.category ?? '原材料',
    unit: row?.unit ?? '个',
    unitPrice: row?.unitPrice ?? null,
    minStock: row?.minStock ?? null,
    maxStock: row?.maxStock ?? null,
    leadTime: row?.leadTime ?? null,
    supplierId: row?.supplierId ?? null,
    managerId: row?.managerId ?? null,
    isBatchManaged: row?.isBatchManaged ?? 1,
    status: row?.status ?? 1
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  if (form.minStock != null && form.maxStock != null && Number(form.minStock) > Number(form.maxStock)) {
    return ElMessage.warning('最低库存不能大于最高库存')
  }
  submitting.value = true
  try {
    if (form.materialId) {
      await updateMaterialApi({ ...form })
      ElMessage.success('更新成功')
    } else {
      await createMaterialApi({ ...form })
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row, status) {
  await updateMaterialStatusApi(row.materialId, status)
  row.status = status
  ElMessage.success('状态已更新')
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除物料「${row.materialName}」？`, '提示', { type: 'warning' })
  await deleteMaterialApi(row.materialId)
  ElMessage.success('删除成功')
  loadData()
}

function handleSelectionChange(rows) {
  selectedIds.value = rows.map(r => r.materialId)
}

async function handleBatchDelete() {
  if (selectedIds.value.length === 0) return
  await ElMessageBox.confirm(`确认批量删除已选的 ${selectedIds.value.length} 项物料？`, '提示', { type: 'warning' })
  await deleteBatchMaterialsApi(selectedIds.value)
  ElMessage.success('批量删除成功')
  loadData()
}

onMounted(async () => {
  loadData()
  const res = await getWarehouseAdminsApi().catch(() => ({ data: [] }))
  warehouseAdmins.value = res.data || []
})

</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
