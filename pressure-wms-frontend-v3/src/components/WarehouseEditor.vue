<template>
  <el-dialog v-model="visible" :title="`${editing ? '编辑' : '新增'}${labels[kind]}`" width="520px" destroy-on-close>
    <el-form ref="formRef" :model="form" label-width="90px">
      <el-form-item v-if="kind === 'warehouse'" label="所属企业" prop="companyId" :rules="required('请选择所属企业')">
        <el-select v-model="form.companyId" filterable :loading="loadingCompanies" style="width: 100%">
          <el-option v-for="c in companies" :key="c.companyId" :label="c.companyName" :value="c.companyId" />
        </el-select>
      </el-form-item>
      <el-form-item v-else label="所属上级">{{ parentName }}</el-form-item>
      <el-form-item label="编码" :prop="`${kind}Code`" :rules="required('请输入编码')">
        <el-input v-model="form[`${kind}Code`]" maxlength="20" />
      </el-form-item>
      <el-form-item label="名称" :prop="`${kind}Name`" :rules="required('请输入名称')">
        <el-input v-model="form[`${kind}Name`]" maxlength="50" />
      </el-form-item>
      <el-form-item v-if="kind === 'storage'" label="仓库类型" prop="storageType" :rules="required('请选择仓库类型')">
        <el-select v-model="form.storageType" style="width: 100%">
          <el-option v-for="type in storageTypes" :key="type" :label="type" :value="type" />
        </el-select>
      </el-form-item>
      <template v-if="kind === 'warehouse'">
        <el-form-item label="地址"><el-input v-model="form.address" maxlength="200" /></el-form-item>
        <el-form-item label="负责人"><el-input v-model="form.manager" maxlength="50" /></el-form-item>
      </template>
      <el-form-item v-if="editing" label="状态">
        <el-radio-group v-model="form.status"><el-radio :value="1">启用</el-radio><el-radio :value="0">停用</el-radio></el-radio-group>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">保存</el-button>
    </template>
  </el-dialog>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getWarehouseCompaniesApi, saveWarehouseNodeApi } from '@/api/basicData'

const emit = defineEmits(['saved'])
const labels = { warehouse: '库房', storage: '仓库', location: '库位' }
const storageTypes = ['原材料仓', '半成品仓', '成品仓', '待检区', '不良品区']
const visible = ref(false)
const editing = ref(false)
const saving = ref(false)
const kind = ref('warehouse')
const form = reactive({})
const formRef = ref(null)
const companies = ref([])
const loadingCompanies = ref(false)
const parentName = ref('')
const required = message => [{ required: true, whitespace: true, message, trigger: 'change', transform: value => value == null ? '' : String(value) }]

async function open(type, row, parent) {
  kind.value = type
  editing.value = !!row
  Object.keys(form).forEach(key => delete form[key])
  Object.assign(form, { [`${type}Code`]: '', [`${type}Name`]: '', status: 1 }, row || {})
  if (type === 'storage') form.warehouseId = parent.warehouseId
  if (type === 'location') form.storageId = parent.storageId
  parentName.value = parent?.warehouseName || parent?.storageName || ''
  visible.value = true
  if (type === 'warehouse') {
    loadingCompanies.value = true
    try {
      const res = await getWarehouseCompaniesApi()
      companies.value = res.data || []
    } finally {
      loadingCompanies.value = false
    }
  }
}

async function save() {
  if (!await formRef.value?.validate().catch(() => false)) return
  saving.value = true
  try {
    const data = { ...form }
    data[`${kind.value}Code`] = data[`${kind.value}Code`].trim()
    data[`${kind.value}Name`] = data[`${kind.value}Name`].trim()
    await saveWarehouseNodeApi(kind.value, data, editing.value)
    ElMessage.success('保存成功')
    visible.value = false
    emit('saved', kind.value)
  } finally {
    saving.value = false
  }
}
defineExpose({ open })
</script>
