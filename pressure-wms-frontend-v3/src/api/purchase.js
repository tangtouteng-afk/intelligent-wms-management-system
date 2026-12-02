import request from '@/utils/request'

// ---------- 供应商 ----------
export const getSupplierPageApi = params => request({ url: '/supplier/page', method: 'get', params })
export const createSupplierApi = data => request({ url: '/supplier/create', method: 'post', data })
export const updateSupplierApi = data => request({ url: '/supplier/update', method: 'put', data })
export const deleteSupplierApi = id => request({ url: `/supplier/${id}`, method: 'delete' })

// ---------- 采购订单 ----------
export const getSupplierListApi = () => request({ url: '/supplier/list', method: 'get' })
export const getPurchaseOrderPageApi = params => request({ url: '/purchase-order/page', method: 'get', params })
export const getPurchaseOrderDetailApi = id => request({ url: `/purchase-order/detail/${id}`, method: 'get' })
export const createPurchaseOrderApi = data => request({ url: '/purchase-order/create', method: 'post', data })
export const generateInboundFromPoApi = (poId, storageId) => request({ url: `/purchase-order/generate-inbound/${poId}`, method: 'post', params: { storageId } })
export const submitPurchaseOrderApi = poId => request({ url: `/purchase-order/submit/${poId}`, method: 'post' })
export const approvePurchaseOrderApi = poId => request({ url: `/purchase-order/approve/${poId}`, method: 'post' })
export const rejectPurchaseOrderApi = (poId, reason) => request({ url: `/purchase-order/reject/${poId}`, method: 'post', params: { reason } })
export const closePurchaseOrderApi = poId => request({ url: `/purchase-order/close/${poId}`, method: 'post' })
export const deletePurchaseOrderApi = poId => request({ url: `/purchase-order/delete/${poId}`, method: 'delete' })

// ---------- 入库管理 ----------
export const getInboundPageApi = params => request({ url: '/inbound/page', method: 'get', params })
export const getInboundDetailApi = inboundId => request({ url: `/inbound/detail/${inboundId}`, method: 'get' })
export const createInboundApi = data => request({ url: '/inbound/create', method: 'post', data })
export const submitInboundQcApi = inboundId => request({ url: `/inbound/submit-qc/${inboundId}`, method: 'post' })
export const executeInboundQcApi = (inboundId, data) => request({ url: `/inbound/execute-qc/${inboundId}`, method: 'post', data })
export const storeInboundApi = inboundId => request({ url: `/inbound/store/${inboundId}`, method: 'post' })
export const directStoreInboundApi = inboundId => request({ url: `/inbound/direct-store/${inboundId}`, method: 'post' })
export const deleteInboundApi = inboundId => request({ url: `/inbound/delete/${inboundId}`, method: 'delete' })
export const cancelInboundApi = (inboundId, reason) => request({ url: `/inbound/cancel/${inboundId}`, method: 'post', params: { reason } })
