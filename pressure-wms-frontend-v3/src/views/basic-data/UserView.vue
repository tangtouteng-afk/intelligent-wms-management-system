<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索用户名 / 姓名 / 手机号"
        clearable
        style="width: 260px"
        @keyup.enter="handleSearch"
        @clear="handleSearch"
      />
      <el-button type="primary" @click="handleSearch">查询</el-button>
      <el-button v-permission="'basic:user:create'" type="success" @click="openDialog()">新增用户</el-button>
      <el-button v-permission="'basic:user:delete'" type="danger" plain :disabled="selectedIds.length === 0" @click="handleBatchDelete">
        批量删除 ({{ selectedIds.length }})
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe @selection-change="handleSelectionChange">
      <el-table-column type="selection" width="46" align="center" />
      <el-table-column prop="userId" label="ID" width="70" />
      <el-table-column prop="username" label="用户名" min-width="120" />
      <el-table-column prop="realName" label="姓名" min-width="110" />
      <el-table-column prop="employeeNo" label="工号" min-width="110" />
      <el-table-column prop="phone" label="手机号" min-width="130" />
      <el-table-column prop="email" label="邮箱" min-width="170" show-overflow-tooltip />
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-switch
            v-permission="'basic:user:update'"
            :model-value="row.status === 1"
            @change="val => handleToggleStatus(row, val ? 1 : 0)"
          />
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button v-permission="'basic:user:update'" link type="primary" @click="openDialog(row)">编辑</el-button>
          <el-button v-permission="'basic:user:delete'" link type="danger" @click="handleDelete(row)">删除</el-button>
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

    <el-dialog v-model="dialogVisible" :title="form.userId ? '编辑用户' : '新增用户'" width="500px">
      <el-form ref="formRef" :model="form" :rules="rules" label-width="85px">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" :disabled="Boolean(form.userId)" />
        </el-form-item>
        <el-form-item v-if="!form.userId" label="初始密码" prop="password">
          <el-input v-model="form.password" type="password" show-password />
        </el-form-item>
        <el-form-item label="真实姓名" prop="realName">
          <el-input v-model="form.realName" />
        </el-form-item>
        <el-form-item label="工号" prop="employeeNo">
          <el-input v-model="form.employeeNo" />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" />
        </el-form-item>
        <el-form-item label="邮箱">
          <el-input v-model="form.email" />
        </el-form-item>
        <el-form-item label="部门" prop="deptId">
          <el-select v-model="form.deptId" placeholder="选择部门" clearable style="width: 100%">
            <el-option v-for="d in deptList" :key="d.deptId" :label="d.deptName" :value="d.deptId" />
          </el-select>
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleIds" multiple placeholder="选择角色" clearable style="width: 100%">
            <el-option v-for="r in roleList" :key="r.roleId" :label="r.roleName" :value="r.roleId" />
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
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getUserPageApi,
  createUserApi,
  updateUserApi,
  updateUserStatusApi,
  deleteUserApi,
  deleteBatchUsersApi,
  getDeptListApi,
  getRoleListApi
} from '@/api/basicData'

const loading = ref(false)
const submitting = ref(false)
const tableData = ref([])
const total = ref(0)
const selectedIds = ref([])
const deptList = ref([])
const roleList = ref([])

const query = reactive({ pageNum: 1, pageSize: 10, keyword: '' })
const dialogVisible = ref(false)
const formRef = ref(null)
const form = reactive({
  userId: null,
  username: '',
  password: '',
  realName: '',
  employeeNo: '',
  phone: '',
  email: '',
  deptId: null,
  roleIds: [],
  status: 1
})

const rules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  password: [{ required: true, message: '请输入初始密码', trigger: 'blur' }],
  realName: [{ required: true, message: '请输入真实姓名', trigger: 'blur' }],
  employeeNo: [{ required: true, message: '请输入工号', trigger: 'blur' }],
  deptId: [{ required: true, message: '请选择部门', trigger: 'change' }]
}

async function loadData() {
  loading.value = true
  try {
    const res = await getUserPageApi({ ...query, keyword: query.keyword.trim() })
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
    userId: row?.userId ?? null,
    username: row?.username ?? '',
    password: '',
    realName: row?.realName ?? '',
    employeeNo: row?.employeeNo ?? '',
    phone: row?.phone ?? '',
    email: row?.email ?? '',
    deptId: row?.deptId ?? null,
    roleIds: Array.isArray(row?.roleIds) ? [...row.roleIds] : [],
    status: row?.status ?? 1
  })
  dialogVisible.value = true
}

async function handleSubmit() {
  const valid = await formRef.value?.validate().catch(() => false)
  if (!valid) return
  submitting.value = true
  try {
    if (form.userId) {
      await updateUserApi({ ...form })
      ElMessage.success('更新成功')
    } else {
      await createUserApi({ ...form })
      ElMessage.success('新增成功')
    }
    dialogVisible.value = false
    loadData()
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row, status) {
  try {
    await updateUserStatusApi(row.userId, status)
    row.status = status
    ElMessage.success('状态已更新')
  } catch {
    // 错误已由全局拦截器提示
  }
}

async function handleDelete(row) {
  try {
    await ElMessageBox.confirm(`确认删除用户「${row.username}」？`, '提示', { type: 'warning' })
    await deleteUserApi(row.userId)
    ElMessage.success('删除成功')
    loadData()
  } catch {
    // 取消或接口失败
  }
}

function handleSelectionChange(rows) {
  selectedIds.value = rows.map(r => r.userId)
}

async function handleBatchDelete() {
  if (selectedIds.value.length === 0) return
  try {
    await ElMessageBox.confirm(`确认批量删除已选的 ${selectedIds.value.length} 个用户？`, '提示', { type: 'warning' })
    await deleteBatchUsersApi(selectedIds.value)
    ElMessage.success('批量删除成功')
    loadData()
  } catch {
    // 取消或接口失败
  }
}

onMounted(async () => {
  loadData()
  const [dRes, rRes] = await Promise.all([
    getDeptListApi().catch(() => ({ data: [] })),
    getRoleListApi().catch(() => ({ data: [] }))
  ])
  deptList.value = dRes.data || []
  roleList.value = rRes.data || []
})
</script>

<style scoped>
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
