<template>
  <div class="stock-page">
    <!-- 上方：库存预警卡片 -->
    <el-card shadow="never" class="warn-card">
      <template #header>
        <div class="warn-head">
          <span>⚠️ 库存预警</span>
          <InventoryWarningConfig @saved="loadWarn" />
          <el-tag :type="warnList.length > 0 ? 'danger' : 'success'" size="small">
            {{ warnList.length > 0 ? `${warnList.length} 项待关注` : '当前库存健康，无预警' }}
          </el-tag>
        </div>
      </template>
      <el-table v-if="warnList.length > 0" v-loading="loadingWarn" :data="warnList" border stripe size="small" max-height="200">
        <el-table-column prop="materialCode" label="物料编码" width="130" />
        <el-table-column prop="materialName" label="物料名称" min-width="150" show-overflow-tooltip />
        <el-table-column prop="currentStock" label="当前库存" width="100" align="right" />
        <el-table-column prop="minThreshold" label="安全下限" width="100" align="right" />
        <el-table-column prop="maxThreshold" label="安全上限" width="100" align="right" />
        <el-table-column label="预警类型" width="120"><template #default="{ row }">{{ { LOW: '库存不足', HIGH: '库存超量', BOTH: '库存异常' }[row.warningLevel] || row.warningLevel }}</template></el-table-column>
        <el-table-column prop="warningMessage" label="预警说明" min-width="200" />
      </el-table>
      <div v-else class="warn-empty">所有物料均处于安全库存范围内。</div>
    </el-card>

    <!-- 下方：实时库存 / 库存流水 -->
    <el-card shadow="never">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="实时库存" name="stock">
        <div class="toolbar">
          <el-select v-model="query.field" style="width: 140px"><el-option label="物料名称" value="materialName" /><el-option label="物料编码" value="materialCode" /><el-option label="批次号" value="batchNo" /></el-select>
          <el-input v-model="query.keyword" placeholder="输入所选字段的搜索内容" clearable style="width: 260px" @keyup.enter="handleSearch" @clear="handleSearch" />
          <el-button type="primary" @click="handleSearch">查询</el-button>
        </div>
        <el-table v-loading="loading" :data="stockList" border stripe>
          <el-table-column prop="materialCode" label="物料编码" width="120" />
          <el-table-column prop="materialName" label="物料名称" min-width="150" show-overflow-tooltip />
          <el-table-column prop="batchNo" label="批次号" min-width="150" />
          <el-table-column prop="locationCode" label="库位" width="105" />
          <el-table-column prop="quantity" label="总库存" width="95" align="right" />
          <el-table-column prop="availableQuantity" label="可用库存" width="95" align="right" />
          <el-table-column prop="lockedQuantity" label="锁定库存" width="95" align="right" />
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.updatedTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button v-permission="'inventory:stock:adjust'" link type="primary" @click="openAdjust(row)">调整库存</el-button>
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
            @current-change="loadStock"
            @size-change="loadStock"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="库存流水" name="tx">
        <el-table v-loading="loadingTx" :data="txList" border stripe>
          <el-table-column prop="transactionId" label="流水ID" min-width="150" />
          <el-table-column prop="materialName" label="物料名称" min-width="140" />
          <el-table-column prop="batchNo" label="批次号" min-width="130" />
          <el-table-column prop="transactionType" label="类型" width="110" />
          <el-table-column prop="quantity" label="变动数量" width="100" align="right" />
          <el-table-column label="时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.transactionTime || row.createdTime) }}</template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <el-pagination v-model:current-page="txQuery.pageNum" v-model:page-size="txQuery.pageSize"
            :total="txTotal" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
            @current-change="loadTx" @size-change="changeTxSize" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="adjustVisible" title="调整库存" width="440px">
      <el-form :model="adjustForm" label-width="90px">
        <el-form-item label="物料">{{ adjustForm.materialName }}</el-form-item>
        <el-form-item label="批次号">{{ adjustForm.batchNo }}</el-form-item>
        <el-form-item label="增减数量">
          <el-input-number v-model="adjustForm.newQuantity" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="调整原因">
          <el-input v-model="adjustForm.reason" placeholder="请输入调整原因" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="adjustVisible = false">取消</el-button>
        <el-button type="primary" :loading="adjusting" @click="handleAdjust">确认调整</el-button>
      </template>
    </el-dialog>
    </el-card>
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  getInventoryPageApi,
  adjustInventoryApi,
  getInventoryTransactionPageApi,
  getInventoryWarningsApi
} from '@/api/inventory'
import { usePagedTable } from '@/composables/usePagedTable'
import { formatDateTime } from '@/utils/format'
import InventoryWarningConfig from '@/components/InventoryWarningConfig.vue'

const activeTab = ref('stock')
const loading = ref(false)
const loadingWarn = ref(false)
const stockList = ref([])
const total = ref(0)
const { query: txQuery, rows: txList, total: txTotal, loading: loadingTx, load: loadTx, changeSize: changeTxSize } = usePagedTable(getInventoryTransactionPageApi)
const warnList = ref([])
const query = reactive({ pageNum: 1, pageSize: 10, keyword: '', field: 'materialName' })

const adjustVisible = ref(false)
const adjusting = ref(false)
const adjustForm = reactive({
  inventoryId: null,
  materialName: '',
  batchNo: '',
  newQuantity: 0,
  reason: ''
})

async function loadStock() {
  loading.value = true
  try {
    const kw = query.keyword.trim()
    const res = await getInventoryPageApi({
      pageNum: query.pageNum,
      pageSize: query.pageSize,
      [query.field]: kw || undefined
    })
    const page = res.data || {}
    stockList.value = page.rows || page.list || page.records || (Array.isArray(res.data) ? res.data : [])
    total.value = page.total || stockList.value.length
  } finally {
    loading.value = false
  }
}

async function loadWarn() {
  loadingWarn.value = true
  try {
    const res = await getInventoryWarningsApi()
    warnList.value = Array.isArray(res.data) ? res.data : (res.data?.rows || res.data?.list || [])
  } finally {
    loadingWarn.value = false
  }
}

function openAdjust(row) {
  Object.assign(adjustForm, {
    inventoryId: row.inventoryId,
    materialName: row.materialName || row.materialCode,
    batchNo: row.batchNo || '-',
    newQuantity: 0,
    reason: ''
  })
  adjustVisible.value = true
}

async function handleAdjust() {
  if (!adjustForm.reason.trim()) {
    ElMessage.warning('请输入调整原因')
    return
  }
  adjusting.value = true
  try {
    await adjustInventoryApi(adjustForm.inventoryId, {
      quantity: adjustForm.newQuantity,
      remark: adjustForm.reason.trim()
    })
    ElMessage.success('库存调整成功')
    adjustVisible.value = false
    loadStock()
    loadWarn()
  } finally {
    adjusting.value = false
  }
}

function handleSearch() {
  query.pageNum = 1
  loadStock()
}

function handleTabChange(name) {
  if (name === 'tx') loadTx()
}

onMounted(() => {
  loadStock()
  loadWarn()
})
</script>

<style scoped>
.stock-page { display: flex; flex-direction: column; gap: 16px; }
.warn-head { display: flex; justify-content: space-between; align-items: center; }
.warn-empty { font-size: 13px; color: #67c23a; }
.toolbar { display: flex; gap: 10px; margin-bottom: 16px; }
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
</style>
