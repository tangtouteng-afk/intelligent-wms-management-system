import request from '@/utils/request'

// ---------- 出库管理 ----------
export const getOutboundPageApi = params => request({ url: '/outbound/page', method: 'get', params })
export const getOutboundDetailApi = id => request({ url: `/outbound/${id}`, method: 'get' })
export const createOutboundApi = data => request({ url: '/outbound/create', method: 'post', data })
export const updateOutboundStatusApi = (id, status) => request({ url: `/outbound/${id}/status`, method: 'put', params: { status } })
export const deleteOutboundApi = id => request({ url: `/outbound/${id}`, method: 'delete' })
export const cancelOutboundApi = id => request({ url: `/outbound/${id}/cancel`, method: 'put' })

// ---------- 成品管理 ----------
export const getFinishedProductPageApi = params => request({ url: '/product/page', method: 'get', params })
export const createFinishedProductApi = data => request({ url: '/product/create', method: 'post', data })
export const updateFinishedProductApi = data => request({ url: '/product/update', method: 'put', data })
export const updateFinishedProductStatusApi = (id, status) => request({ url: `/product/${id}/status`, method: 'put', params: { status } })
export const deleteFinishedProductApi = id => request({ url: `/product/${id}`, method: 'delete' })
export const getProductQcRecordsApi = productId => request({ url: `/product/qc/${productId}`, method: 'get' })
export const addProductQcRecordApi = data => request({ url: '/product/qc', method: 'post', data })
export const deleteProductQcRecordApi = qcId => request({ url: `/product/qc/${qcId}`, method: 'delete' })
