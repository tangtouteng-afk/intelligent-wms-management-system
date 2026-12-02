<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索供应商名称 / 编码 / 联系人"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'purchase:supplier:create'" type="success" @click="openDialog()">新增供应商</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="supplierCode" label="供应商编码" width="130" />
      <el-table-column prop="supplierName" label="供应商名称" min-width="180" show-overflow-tooltip />
      <el-table-column prop="contactPerson" label="联系人" width="110" />
      <el-table-column prop="contactPhone" label="联系电话" width="130" />
      <el-table-column prop="address" label="地址" min-width="180" show-overflow-tooltip />
      <el-table-column label="操作" width="150" fixed="right">
        <template #default="{ row }">
          <el-button v-permission="'purchase:supplier:update'" link type="primary" @click="openDialog(row)">编辑</el-button>
          <el-button v-permission="'purchase:supplier:delete'" link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.supplierId ? '编辑供应商' : '新增供应商'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="供应商编码" prop="supplierCode">
          <el-input v-model="form.supplierCode" />
        </el-form-item>
        <el-form-item label="供应商名称" prop="supplierName">
          <el-input v-model="form.supplierName" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="form.contactPerson" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="form.contactPhone" />
        </el-form-item>
        <el-form-item label="税号"><el-input v-model="form.taxId" maxlength="50" /></el-form-item>
        <el-form-item label="银行账户"><el-input v-model="form.bankAccount" maxlength="50" /></el-form-item>
        <el-form-item label="评级"><el-rate v-model="form.rating" clearable /></el-form-item>
        <el-form-item v-if="form.supplierId" label="状态">
          <el-radio-group v-model="form.status"><el-radio :value="1">启用</el-radio><el-radio :value="0">停用</el-radio></el-radio-group>
        </el-form-item>
        <el-form-item label="联系地址">
          <el-input v-model="form.address" />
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
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getSupplierPageApi, createSupplierApi, updateSupplierApi, deleteSupplierApi } from '@/api/purchase'

const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })
const dialogVisible = ref(false)
const formRef = ref(null)
const form = reactive({
  supplierId: null,
  supplierCode: '',
  supplierName: '',
  contactPerson: '',
  contactPhone: '',
  address: '',
  taxId: '',
  bankAccount: '',
  rating: null,
  status: 1
})

const rules = {
  supplierCode: [{ required: true, message: '请输入供应商编码', trigger: 'blur' }],
  supplierName: [{ required: true, message: '请输入供应商名称', trigger: 'blur' }]
}

async function loadData() {
  loading.value = true
  try {
    const res = await getSupplierPageApi(query)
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
    supplierId: row?.supplierId ?? null,
    supplierCode: row?.supplierCode ?? '',
    supplierName: row?.supplierName ?? '',
    contactPerson: row?.contactPerson ?? '',
    contactPhone: row?.contactPhone ?? '',
    address: row?.address ?? '',
    taxId: row?.taxId ?? '',
    bankAccount: row?.bankAccount ?? '',
    rating: row?.rating ?? null,
    status: row?.status ?? 1
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (form.supplierId) {
      await updateSupplierApi({ ...form })
      ElMessage.success('更新成功')
    } else {
      await createSupplierApi({ ...form })
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row) {
  await ElMessageBox.confirm(`确认删除供应商「${row.supplierName}」？`, '提示', { type: 'warning' })
  await deleteSupplierApi(row.supplierId)
  ElMessage.success('删除成功')
  loadData()
}

onMounted(loadData)
</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
