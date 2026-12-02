<template>
  <el-button @click="open">预警配置</el-button>
  <el-dialog v-model="visible" title="库存预警配置" width="min(900px, 95vw)" destroy-on-close>
    <el-button v-permission="'inventory:stock:adjust'" type="primary" @click="edit()">新增配置</el-button>
    <el-table v-loading="loading" :data="configs" border style="margin-top: 12px">
      <el-table-column prop="materialName" label="物料" min-width="140" />
      <el-table-column prop="warnTypeDesc" label="预警类型" min-width="120" />
      <el-table-column prop="minThreshold" label="下限" />
      <el-table-column prop="maxThreshold" label="上限" />
      <el-table-column label="状态"><template #default="{ row }">{{ Number(row.isEnabled) === 1 ? '启用' : '停用' }}</template></el-table-column>
      <el-table-column label="操作"><template #default="{ row }"><el-button v-permission="'inventory:stock:adjust'" link type="primary" @click="edit(row)">编辑</el-button></template></el-table-column>
    </el-table>
  </el-dialog>
  <el-dialog v-model="editVisible" :title="form.configId ? '编辑预警配置' : '新增预警配置'" width="500px" destroy-on-close>
    <el-form label-width="100px">
      <el-form-item label="物料" required>
        <PagedRemoteSelect v-model="form.materialId" source="material" placeholder="搜索物料编码或名称" />
      </el-form-item>
      <el-form-item label="预警类型" required>
        <el-select v-model="form.warnType"><el-option label="低库存" value="LOW" /><el-option label="高库存" value="HIGH" /><el-option label="双向" value="BOTH" /></el-select>
      </el-form-item>
      <el-form-item v-if="form.warnType !== 'HIGH'" label="库存下限" required><el-input-number v-model="form.minThreshold" :min="0" :precision="2" /></el-form-item>
      <el-form-item v-if="form.warnType !== 'LOW'" label="库存上限" required><el-input-number v-model="form.maxThreshold" :min="0" :precision="2" /></el-form-item>
      <el-form-item label="通知角色"><el-input v-model="form.notifyRoles" placeholder="角色编码，多个以逗号分隔（选填）" maxlength="200" /></el-form-item>
      <el-form-item v-if="form.configId" label="状态"><el-switch v-model="form.isEnabled" :active-value="1" :inactive-value="0" /></el-form-item>
    </el-form>
    <template #footer><el-button @click="editVisible = false">取消</el-button><el-button v-permission="'inventory:stock:adjust'" type="primary" :loading="saving" @click="save">保存</el-button></template>
  </el-dialog>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getWarningConfigsApi, saveWarningConfigApi } from '@/api/inventory'
import { warningConfigPayload } from '@/utils/wmsContracts'
const emit = defineEmits(['saved'])
const visible = ref(false)
const editVisible = ref(false)
const loading = ref(false)
const saving = ref(false)
const configs = ref([])
const form = reactive({})
async function open() {
  visible.value = true
  loading.value = true
  try {
    const res = await getWarningConfigsApi()
    configs.value = res.data || []
  } finally { loading.value = false }
}
function edit(row) {
  Object.keys(form).forEach(key => delete form[key])
  Object.assign(form, { materialId: null, warnType: 'BOTH', minThreshold: 0, maxThreshold: null, notifyRoles: '', isEnabled: 1 }, row || {})
  editVisible.value = true
}
async function save() {
  let payload
  try { payload = warningConfigPayload(form) } catch (error) { return ElMessage.warning(error.message) }
  saving.value = true
  try {
    await saveWarningConfigApi(payload)
    ElMessage.success('预警配置已保存')
    editVisible.value = false
    emit('saved')
    await open()
  } finally { saving.value = false }
}
</script>
