<template>
  <el-card shadow="never">
    <div class="toolbar">
      <el-input v-model="query.countNo" placeholder="搜索盘点单号" clearable @keyup.enter="search" />
      <el-button @click="search">查询</el-button>
      <el-button v-permission="'inventory:count:edit'" type="primary" @click="openCreate">新建盘点</el-button>
    </div>
    <el-table v-loading="loading" :data="rows" border stripe>
      <el-table-column prop="countNo" label="盘点单号" min-width="180" />
      <el-table-column label="仓库"><template #default="{ row }">{{ storageName(row.storageId) }}</template></el-table-column>
      <el-table-column label="状态"><template #default="{ row }">{{ labels[row.status] || row.status }}</template></el-table-column>
      <el-table-column prop="countDate" label="盘点日期" />
      <el-table-column prop="totalItems" label="明细数" width="85" />
      <el-table-column prop="diffItems" label="差异项" width="85" />
      <el-table-column label="操作" width="270"><template #default="{ row }">
        <el-button link type="primary" @click="openDetail(row)">查看 / 录入</el-button>
        <el-button v-if="row.status === 'CREATED'" v-permission="'inventory:count:input'" link @click="act(row, 'start')">开始</el-button>
        <el-button v-if="['CREATED', 'COUNTING'].includes(row.status)" v-permission="'inventory:count:edit'" link type="warning" @click="act(row, 'cancel')">作废</el-button>
        <el-button v-if="row.status === 'CREATED'" v-permission="'inventory:count:edit'" link type="danger" @click="act(row, 'delete')">删除</el-button>
      </template></el-table-column>
    </el-table>
    <el-pagination v-model:current-page="query.pageNum" :page-size="query.pageSize" :total="total" layout="total, prev, pager, next" @current-change="load" />

    <el-dialog v-model="creating" title="新建库存盘点" width="850px" destroy-on-close>
      <el-form label-width="80px">
        <el-form-item label="仓库"><el-select v-model="form.storageId" @change="onStorageChange"><el-option v-for="s in storages" :key="s.storageId" :label="s.storageName" :value="s.storageId" /></el-select></el-form-item>
        <el-form-item label="盘点类型"><el-select v-model="form.countType"><el-option label="抽盘" value="SPOT" /><el-option label="年度盘点" value="ANNUAL" /><el-option label="循环盘点" value="CYCLE" /></el-select></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" /></el-form-item>
      </el-form>
      <el-button @click="form.details.push({ materialId: null, locationId: null, batchNo: '' })">添加明细</el-button>
      <el-table :data="form.details" border>
        <el-table-column label="物料" min-width="230"><template #default="{ row }"><PagedRemoteSelect v-model="row.materialId" source="material" @change="rememberMaterial" /></template></el-table-column>
        <el-table-column label="库位" min-width="160"><template #default="{ row }"><el-select v-model="row.locationId" :disabled="!form.storageId"><el-option v-for="l in locations" :key="l.locationId" :label="l.locationCode" :value="l.locationId" /></el-select></template></el-table-column>
        <el-table-column label="批次"><template #default="{ row }"><el-input v-model="row.batchNo" placeholder="无批次可留空" /></template></el-table-column>
        <el-table-column width="70"><template #default="{ $index }"><el-button link type="danger" @click="form.details.splice($index, 1)">移除</el-button></template></el-table-column>
      </el-table>
      <template #footer><el-button @click="creating = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveCreate">创建</el-button></template>
    </el-dialog>

    <el-dialog v-model="viewing" :title="`盘点明细 ${current.countNo || ''}`" width="1000px">
      <el-alert title="实盘录入时记录账面数量；审核前账面发生变化需重新录入。有差异时由复核人员审核调账。" type="info" :closable="false" />
      <el-table :data="current.details || []" border>
        <el-table-column label="物料" min-width="150"><template #default="{ row }">{{ materialName(row.materialId) }}</template></el-table-column>
        <el-table-column label="库位" width="100"><template #default="{ row }">{{ locationNames[row.locationId] || row.locationId }}</template></el-table-column>
        <el-table-column prop="batchNo" label="批次" />
        <el-table-column prop="systemQuantity" label="账面数量" />
        <el-table-column label="实盘数量" width="170"><template #default="{ row }"><el-input-number v-model="row.actualQuantity" :disabled="!editable || !$hasPerm('inventory:count:input')" :min="0" :precision="2" controls-position="right" /></template></el-table-column>
        <el-table-column prop="diffQuantity" label="已保存差异" />
        <el-table-column label="原因"><template #default="{ row }"><el-input v-model="row.diffReason" :disabled="!editable || !$hasPerm('inventory:count:input')" /></template></el-table-column>
      </el-table>
      <template #footer>
        <el-button @click="viewing = false">关闭</el-button>
        <el-button v-if="editable" v-permission="'inventory:count:input'" type="primary" :loading="saving" @click="saveMeasurements">保存实盘</el-button>
        <el-button v-if="current.status === 'COUNTING'" v-permission="'inventory:count:review'" :loading="saving" @click="finish(false)">无差异结单</el-button>
        <el-button v-if="current.status === 'COUNTING'" v-permission="'inventory:count:review'" type="success" :loading="saving" @click="finish(true)">审核通过并调账</el-button>
      </template>
    </el-dialog>
  </el-card>
</template>

<script setup>
import PagedRemoteSelect from '@/components/PagedRemoteSelect.vue'
import { optionSources } from '@/api/optionSources'
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { getLocationListApi } from '@/api/basicData'
import { getCountPageApi, getCountDetailApi, createCountApi, startCountApi, inputCountApi, reviewCountApi, completeCountApi, cancelCountApi, deleteCountApi } from '@/api/inventory'
import { useWarehouseCatalog } from '@/composables/useWarehouseCatalog'
import { countPayload, countMeasurementsPayload } from '@/utils/wmsContracts'

const loading = ref(false)
const saving = ref(false)
const creating = ref(false)
const viewing = ref(false)
const rows = ref([])
const total = ref(0)
const materials = ref([])
const locationNames = ref({})
const current = ref({})
const query = reactive({ pageNum: 1, pageSize: 10, countNo: '' })
const form = reactive({ storageId: null, countType: 'SPOT', remark: '', details: [] })
const { storages, locations, loadWarehouses, onStorageChange } = useWarehouseCatalog(form)
const labels = { CREATED: '已创建', COUNTING: '盘点中', COMPLETED: '已完成', CANCELLED: '已作废', REVIEW: '待审核' }
const editable = computed(() => ['CREATED', 'COUNTING'].includes(current.value.status))
const materialName = id => materials.value.find(m => String(m.materialId) === String(id))?.materialName || id
const storageName = id => storages.value.find(s => String(s.storageId) === String(id))?.storageName || id
async function load() {
  loading.value = true
  try { const res = await getCountPageApi({ ...query, countNo: query.countNo.trim() || undefined }); rows.value = res.data.rows; total.value = res.data.total } finally { loading.value = false }
}
function search() { query.pageNum = 1; load() }
function openCreate() { Object.assign(form, { storageId: null, countType: 'SPOT', remark: '', details: [{ materialId: null, locationId: null, batchNo: '' }] }); creating.value = true }
async function saveCreate() {
  let payload
  try { payload = countPayload(form) } catch (e) { return ElMessage.warning(e.message) }
  saving.value = true
  try { await createCountApi(payload); creating.value = false; ElMessage.success('盘点单已创建'); await load() } finally { saving.value = false }
}
function rememberMaterial(id, material) {
  if (material && !materials.value.some(m => String(m.materialId) === String(id))) materials.value.push(material)
}
async function openDetail(row) {
  const res = await getCountDetailApi(row.countId)
  current.value = res.data
  viewing.value = true
  const ids = [...new Set((res.data.details || []).map(d => d.materialId))]
  await Promise.all(ids.filter(id => !materials.value.some(m => String(m.materialId) === String(id)))
    .map(async id => {
      const material = await optionSources.material.byId(id).catch(() => null)
      if (material?.data) rememberMaterial(id, material.data)
    }))
}
async function saveMeasurements() {
  let payload
  try { payload = countMeasurementsPayload(current.value.details) } catch (e) { return ElMessage.warning(e.message) }
  saving.value = true
  try { await inputCountApi(current.value.countId, payload); await openDetail(current.value); await load(); ElMessage.success('实盘已保存') } finally { saving.value = false }
}
async function finish(review) {
  if ((current.value.details || []).some(d => d.diffQuantity == null)) {
    return ElMessage.warning('请先点击「保存实盘」保存录入的实盘数量，再执行结单或审核调账')
  }
  let reason = ''
  if (review) {
    try { ({ value: reason } = await ElMessageBox.prompt('请填写差异复核说明，确认后将调整库存', '审核盘点', { inputPattern: /\S+/, inputErrorMessage: '请填写复核说明' })) } catch { return }
  }
  saving.value = true
  try {
    if (review) await reviewCountApi(current.value.countId, 'PASS', reason)
    else await completeCountApi(current.value.countId)
    await openDetail(current.value); await load(); ElMessage.success('盘点已完成')
  } finally { saving.value = false }
}
async function act(row, action) {
  try {
    if (action === 'start') await startCountApi(row.countId)
    if (action === 'delete') { await ElMessageBox.confirm('确认删除未开始的盘点单？', '删除盘点'); await deleteCountApi(row.countId) }
    if (action === 'cancel') { const { value } = await ElMessageBox.prompt('请输入作废原因', '作废盘点', { inputPattern: /\S+/, inputErrorMessage: '请输入原因' }); await cancelCountApi(row.countId, value) }
    await load()
  } catch { /* interceptor displays API errors */ }
}
onMounted(async () => {
  await Promise.all([load(), loadWarehouses()])
  const l = await getLocationListApi()
  locationNames.value = Object.fromEntries((l.data || []).map(row => [row.locationId, row.locationCode]))
})
</script>

<style scoped>
.toolbar { display: flex; gap: 12px; margin-bottom: 16px; }
.toolbar .el-input { max-width: 260px; }
.el-pagination { margin-top: 16px; justify-content: flex-end; }
</style>
