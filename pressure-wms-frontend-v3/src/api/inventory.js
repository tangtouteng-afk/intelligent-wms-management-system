import request from '@/utils/request'

// ---------- 库存查询 / 流水 / 预警 ----------
export const getInventoryPageApi = params => request({ url: '/inventory/list', method: 'get', params: { ...params, page: params.page ?? params.pageNum, size: params.size ?? params.pageSize } })
export const adjustInventoryApi = (inventoryId, params) => request({ url: `/inventory/adjust/${inventoryId}`, method: 'put', params })
export const getInventoryTransactionPageApi = params => request({ url: '/inventory/transactions', method: 'get', params: { ...params, page: params.page ?? params.pageNum, size: params.size ?? params.pageSize } })
export const getInventoryWarningsApi = () => request({ url: '/inventory/warnings', method: 'get' })
export const getWarningConfigsApi = () => request({ url: '/inventory/warning-configs', method: 'get' })
export const saveWarningConfigApi = data => request({ url: '/inventory/warning-config', method: data.configId ? 'put' : 'post', data })

// ---------- 领料申请 ----------
export const getPickMaterialOptionsApi = () => request({ url: '/pick/material-options', method: 'get' })
export const getPickApplicationPageApi = params => request({ url: '/pick/application/list', method: 'get', params: { page: params.pageNum, size: params.pageSize, applicationNo: params.keyword } })
export const addPickApplicationApi = data => request({ url: '/pick/application', method: 'post', data })
export const submitPickApplicationApi = id => request({ url: `/pick/application/${id}/submit`, method: 'put' })
export const approvePickApplicationApi = id => request({ url: `/pick/application/${id}/approve`, method: 'put' })
export const rejectPickApplicationApi = (id, remark) => request({ url: `/pick/application/${id}/reject`, method: 'put', params: { remark } })
export const deletePickApplicationApi = id => request({ url: `/pick/application/${id}`, method: 'delete' })

// ---------- 领料单 ----------
export const getPickDocumentPageApi = params => request({ url: '/pick/document/list', method: 'get', params: { page: params.pageNum, size: params.pageSize, pickNo: params.keyword, status: params.status } })
export const createPickDocumentApi = (applicationId, storageId) => request({ url: '/pick/document', method: 'post', params: { applicationId, storageId } })
export const getPickDetailsApi = pickId => request({ url: `/pick/document/${pickId}/details`, method: 'get' })
export const executePickApi = (pickId, data) => request({ url: `/pick/document/${pickId}/execute`, method: 'post', data })
export const checkPickApi = (pickId, data) => request({ url: `/pick/document/${pickId}/check`, method: 'put', data })
export const completePickApi = (pickId, signedBy) => request({ url: `/pick/document/${pickId}/complete`, method: 'put', params: { signedBy } })
export const returnPickApi = (pickId, data) => request({ url: `/pick/document/${pickId}/return`, method: 'post', data })
export const deletePickDocumentApi = pickId => request({ url: `/pick/document/${pickId}`, method: 'delete' })

// ---------- 盘点 ----------
export const getCountPageApi = params => request({ url: '/count/page', method: 'get', params })
export const getCountDetailApi = id => request({ url: `/count/detail/${id}`, method: 'get' })
export const createCountApi = data => request({ url: '/count/create', method: 'post', data })
export const startCountApi = id => request({ url: `/count/start/${id}`, method: 'post' })
export const inputCountApi = (id, data) => request({ url: `/count/input-actual/${id}`, method: 'post', data })
export const reviewCountApi = (id, reviewStatus, diffReason) => request({ url: `/count/review/${id}`, method: 'post', params: { reviewStatus, diffReason } })
export const completeCountApi = id => request({ url: `/count/complete/${id}`, method: 'post' })
export const cancelCountApi = (id, reason) => request({ url: `/count/cancel/${id}`, method: 'post', params: { reason } })
export const deleteCountApi = id => request({ url: `/count/delete/${id}`, method: 'delete' })

// ---------- 追溯管理 ----------
export const getTracePageApi = params => request({ url: '/trace/list', method: 'get', params })
export const previewAutoTraceApi = productId => request({ url: `/trace/auto-preview/${productId}`, method: 'get' })
export const getFullTraceApi = productId => request({ url: `/trace/full/${productId}`, method: 'get' })
export const addTraceApi = data => request({ url: '/trace', method: 'post', data })
export const deleteTraceApi = id => request({ url: `/trace/${id}`, method: 'delete' })
export const getTraceByTraceNoApi = traceNo => request({ url: `/trace/trace-no/${encodeURIComponent(traceNo)}`, method: 'get' })
export const getTraceByBatchNoApi = batchNo => request({ url: `/trace/batch/${encodeURIComponent(batchNo)}`, method: 'get' })
export const getBatchRelationshipPageApi = params => request({ url: '/trace/batch-relationship/list', method: 'get', params: { ...params, page: params.page ?? params.pageNum, size: params.size ?? params.pageSize } })
export const addBatchRelationshipApi = data => request({ url: '/trace/batch-relationship', method: 'post', data })
export const deleteBatchRelationshipApi = id => request({ url: `/trace/batch-relationship/${id}`, method: 'delete' })
