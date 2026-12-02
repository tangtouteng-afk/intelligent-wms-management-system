<template>
  <div>
    <el-row :gutter="16">
      <el-col :xs="24" :md="7">
        <el-card shadow="never">
          <template #header><div class="loc-header"><span>1. 库房列表</span><el-button v-permission="'basic:warehouse:edit'" size="small" @click="editor.open('warehouse')">新增库房</el-button></div></template>
          <el-table
            v-loading="loadingW"
            :data="warehouses"
            highlight-current-row
            border
            @current-change="handleSelectWarehouse"
          >
            <el-table-column prop="warehouseCode" label="编码" width="100" />
            <el-table-column prop="warehouseName" label="库房名称" show-overflow-tooltip />
            <el-table-column label="启用" width="60"><template #default="{ row }">{{ Number(row.status) === 1 ? '是' : '否' }}</template></el-table-column>
            <el-table-column label="操作" width="105"><template #default="{ row }">
              <el-button v-permission="'basic:warehouse:edit'" link @click.stop="editor.open('warehouse', row)">编辑</el-button>
              <el-button v-permission="'basic:warehouse:edit'" link type="danger" @click.stop="removeNode('warehouse', row)">删除</el-button>
            </template></el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="7">
        <el-card shadow="never">
          <template #header><div class="loc-header"><span>2. 仓库列表</span><el-button v-permission="'basic:warehouse:edit'" size="small" :disabled="!selectedWarehouse" @click="editor.open('storage', null, selectedWarehouse)">新增仓库</el-button></div></template>
          <el-table
            v-loading="loadingS"
            :data="storages"
            highlight-current-row
            border
            empty-text="请先选择左侧库房"
            @current-change="handleSelectStorage"
          >
            <el-table-column prop="storageCode" label="编码" width="100" />
            <el-table-column prop="storageName" label="仓库名称" show-overflow-tooltip />
            <el-table-column label="启用" width="60"><template #default="{ row }">{{ Number(row.status) === 1 ? '是' : '否' }}</template></el-table-column>
            <el-table-column label="操作" width="105"><template #default="{ row }">
              <el-button v-permission="'basic:warehouse:edit'" link @click.stop="editor.open('storage', row, selectedWarehouse)">编辑</el-button>
              <el-button v-permission="'basic:warehouse:edit'" link type="danger" @click.stop="removeNode('storage', row)">删除</el-button>
            </template></el-table-column>
          </el-table>
        </el-card>
      </el-col>

      <el-col :xs="24" :md="10">
        <el-card shadow="never">
          <template #header>
            <div class="loc-header">
              <span>3. 库位状态（共 {{ locations.length }} | 占用 {{ occupiedCount }} | 空闲 {{ freeCount }}）</span>
              <el-button v-permission="'basic:warehouse:edit'" size="small" :disabled="!selectedStorage" @click="editor.open('location', null, selectedStorage)">新增库位</el-button>
              <el-radio-group v-model="viewMode" size="small">
                <el-radio-button value="grid">网格</el-radio-button>
                <el-radio-button value="table">列表</el-radio-button>
              </el-radio-group>
            </div>
          </template>

          <div v-if="viewMode === 'grid'" v-loading="loadingL">
            <el-empty v-if="!locations.length" description="请先选择中间仓库" :image-size="60" />
            <div v-else class="location-grid">
              <div
                v-for="loc in locations"
                :key="loc.locationId"
                class="location-cell"
                :class="isOccupied(loc) ? 'is-occupied' : 'is-free'"
                role="button"
                tabindex="0"
                @click="openLocationDetail(loc)"
                @keyup.enter="openLocationDetail(loc)"
              >
                <div class="loc-code">{{ loc.locationCode }}</div>
                <div class="loc-name">{{ loc.locationName || '-' }}</div>
                <el-tag v-if="Number(loc.status) === 0" type="info" size="small">已停用</el-tag>
                <el-tag :type="isOccupied(loc) ? 'warning' : 'success'" size="small">
                  {{ isOccupied(loc) ? '已占用' : '空闲' }}
                </el-tag>
                <div>
                  <el-button v-permission="'basic:warehouse:edit'" link @click.stop="editor.open('location', loc, selectedStorage)">编辑</el-button>
                  <el-button v-permission="'basic:warehouse:edit'" link type="danger" @click.stop="removeNode('location', loc)">删除</el-button>
                </div>
              </div>
            </div>
          </div>

          <el-table
            v-else
            v-loading="loadingL"
            :data="locations"
            border
            empty-text="请先选择中间仓库"
            @row-click="openLocationDetail"
          >
            <el-table-column prop="locationCode" label="库位编码" min-width="110" />
            <el-table-column prop="locationName" label="库位名称" show-overflow-tooltip />
            <el-table-column label="启用" width="60"><template #default="{ row }">{{ Number(row.status) === 1 ? '是' : '否' }}</template></el-table-column>
            <el-table-column label="操作" width="105"><template #default="{ row }">
              <el-button v-permission="'basic:warehouse:edit'" link @click.stop="editor.open('location', row, selectedStorage)">编辑</el-button>
              <el-button v-permission="'basic:warehouse:edit'" link type="danger" @click.stop="removeNode('location', row)">删除</el-button>
            </template></el-table-column>
            <el-table-column label="状态" width="85" align="center">
              <template #default="{ row }">
                <el-tag :type="isOccupied(row) ? 'warning' : 'success'" size="small">
                  {{ isOccupied(row) ? '已占用' : '空闲' }}
                </el-tag>
              </template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <WarehouseEditor ref="editor" @saved="reloadNodes" />
    <el-dialog v-model="detailVisible" title="库位库存明细" width="600px">
      <el-descriptions v-if="selectedLocation" :column="2" border size="small" style="margin-bottom: 12px">
        <el-descriptions-item label="库位编码">{{ selectedLocation.locationCode }}</el-descriptions-item>
        <el-descriptions-item label="库位名称">{{ selectedLocation.locationName || '-' }}</el-descriptions-item>
      </el-descriptions>
      <el-table v-loading="loadingInv" :data="locationInventories" border size="small" empty-text="当前库位暂无在库物料">
        <el-table-column prop="materialCode" label="物料编码" width="120" />
        <el-table-column prop="materialName" label="物料名称" min-width="140" />
        <el-table-column prop="batchNo" label="批次号" width="130" />
        <el-table-column prop="availableQuantity" label="可用数量" width="90" align="right" />
      </el-table>
        <div class="pager">
          <el-pagination v-model:current-page="inventoryQuery.pageNum" v-model:page-size="inventoryQuery.pageSize"
            :total="inventoryTotal" :page-sizes="[10, 20, 50]" layout="total, sizes, prev, pager, next"
            @current-change="loadLocationInventory" @size-change="changeInventorySize" />
        </div>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import WarehouseEditor from '@/components/WarehouseEditor.vue'
import { getWarehouseListApi, getStorageListApi, getLocationListApi, deleteWarehouseNodeApi } from '@/api/basicData'
import { getInventoryPageApi } from '@/api/inventory'
import { usePagedTable } from '@/composables/usePagedTable'

const loadingW = ref(false)
const loadingS = ref(false)
const loadingL = ref(false)
const warehouses = ref([])
const storages = ref([])
const locations = ref([])
const viewMode = ref('grid')
const editor = ref(null)
const selectedWarehouse = ref(null)
const selectedStorage = ref(null)

const detailVisible = ref(false)
const selectedLocation = ref(null)
const { query: inventoryQuery, rows: locationInventories, total: inventoryTotal, loading: loadingInv,
  load: loadLocationInventory, reset: resetLocationInventory, changeSize: changeInventorySize } = usePagedTable(getInventoryPageApi, { locationId: null })

const isOccupied = loc => Number(loc?.isOccupied) === 1
const occupiedCount = computed(() => locations.value.filter(isOccupied).length)
const freeCount = computed(() => locations.value.length - occupiedCount.value)

async function handleSelectWarehouse(row) {
  selectedWarehouse.value = row || null
  selectedStorage.value = null
  storages.value = []
  locations.value = []
  if (!row?.warehouseId) return
  loadingS.value = true
  try {
    const res = await getStorageListApi(row.warehouseId)
    if (selectedWarehouse.value?.warehouseId !== row.warehouseId) return
    storages.value = res.data || []
  } catch (_) {
    storages.value = []
  } finally {
    loadingS.value = false
  }
}

async function handleSelectStorage(row) {
  selectedStorage.value = row || null
  locations.value = []
  if (!row?.storageId) return
  loadingL.value = true
  try {
    const res = await getLocationListApi(row.storageId)
    if (selectedStorage.value?.storageId !== row.storageId) return
    locations.value = res.data || []
  } catch (_) {
    locations.value = []
  } finally {
    loadingL.value = false
  }
}

async function openLocationDetail(loc) {
  selectedLocation.value = loc
  resetLocationInventory({ locationId: loc.locationId })
  detailVisible.value = true
  await loadLocationInventory()
}

async function removeNode(kind, row) {
  try {
    await ElMessageBox.confirm(`确认删除「${row[`${kind}Name`]}」？`, '提示', { type: 'warning' })
    await deleteWarehouseNodeApi(kind, row[`${kind}Id`])
    ElMessage.success('删除成功')
    await reloadNodes(kind)
  } catch (_) {
    // Cancellation or request error is already handled.
  }
}

async function reloadNodes(kind) {
  if (kind === 'warehouse') {
    selectedWarehouse.value = null
    selectedStorage.value = null
    storages.value = []
    locations.value = []
    await loadWarehouses()
  } else if (kind === 'storage') {
    await handleSelectWarehouse(selectedWarehouse.value)
  } else {
    await handleSelectStorage(selectedStorage.value)
  }
}

async function loadWarehouses() {
  loadingW.value = true
  try {
    const res = await getWarehouseListApi()
    warehouses.value = res.data || []
  } catch (_) {
    warehouses.value = []
  } finally {
    loadingW.value = false
  }
}
onMounted(loadWarehouses)
</script>

<style scoped lang="scss">
.pager { margin-top: 16px; display: flex; justify-content: flex-end; }
.loc-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.location-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(120px, 1fr));
  gap: 10px;
}
.location-cell {
  border: 1px solid #dcdfe6;
  border-radius: 6px;
  padding: 10px;
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
  &:hover {
    transform: translateY(-2px);
    box-shadow: 0 4px 10px rgba(0, 0, 0, 0.08);
  }
  &.is-occupied {
    background: #fdf6ec;
    border-color: #f3d19e;
  }
  &.is-free {
    background: #f0f9eb;
    border-color: #c2e7b0;
  }
  .loc-code {
    font-weight: 600;
    font-size: 13px;
    margin-bottom: 4px;
  }
  .loc-name {
    font-size: 12px;
    color: #606266;
    margin-bottom: 6px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
</style>
