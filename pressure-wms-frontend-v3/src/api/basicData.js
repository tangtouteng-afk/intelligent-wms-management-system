import request from '@/utils/request'

// ---------- 用户管理 ----------
export const getUserPageApi = params => request({ url: '/user/page', method: 'get', params })
export const createUserApi = data => request({ url: '/user/create', method: 'post', data })
export const updateUserApi = data => request({ url: '/user/update', method: 'put', data })
export const updateUserStatusApi = (id, status) => request({ url: `/user/${id}/status`, method: 'put', params: { status } })
export const deleteUserApi = id => request({ url: `/user/${id}`, method: 'delete' })
export const deleteBatchUsersApi = ids => request({ url: '/user/batch', method: 'delete', data: ids })
export const getDeptListApi = () => request({ url: '/department/list', method: 'get' })
export const getRoleListApi = () => request({ url: '/role/all', method: 'get' })

// ---------- 物料管理 ----------
export const getMaterialPageApi = params => request({ url: '/material/page', method: 'get', params })
export const createMaterialApi = data => request({ url: '/material/create', method: 'post', data })
export const updateMaterialApi = data => request({ url: '/material/update', method: 'put', data })
export const updateMaterialStatusApi = (id, status) => request({ url: `/material/${id}/status`, method: 'put', params: { status } })
export const deleteMaterialApi = id => request({ url: `/material/${id}`, method: 'delete' })
export const deleteBatchMaterialsApi = ids => request({ url: '/material/batch', method: 'delete', data: ids })
export const getWarehouseAdminsApi = () => request({ url: '/user/warehouse-admins', method: 'get' })

// ---------- 仓库结构（库房 -> 仓库 -> 库位） ----------
export const getWarehouseListApi = () => request({ url: '/warehouse/list', method: 'get' })
export const getStorageListApi = warehouseId => request({ url: '/warehouse/storage/list', method: 'get', params: { warehouseId } })
export const getLocationListApi = storageId => request({ url: '/warehouse/location/list', method: 'get', params: { storageId } })

export const getWarehouseCompaniesApi = () => request({ url: '/warehouse/company-options', method: 'get' })
export const saveWarehouseNodeApi = (kind, data, editing) => {
  const prefix = kind === 'warehouse' ? '/warehouse' : `/warehouse/${kind}`
  return request({ url: `${prefix}/${editing ? 'update' : 'create'}`, method: editing ? 'put' : 'post', data })
}
export const deleteWarehouseNodeApi = (kind, id) => request({
  url: kind === 'warehouse' ? `/warehouse/${id}` : `/warehouse/${kind}/${id}`, method: 'delete'
})
