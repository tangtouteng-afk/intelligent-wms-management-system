import request from '@/utils/request'
import { getMaterialPageApi } from './basicData'
import { getFinishedProductPageApi, getOutboundPageApi } from './outbound'
import { getPickDocumentPageApi } from './inventory'
import { getInboundPageApi, getSupplierPageApi } from './purchase'

const byId = prefix => id => request({ url: `${prefix}/${encodeURIComponent(id)}`, method: 'get' })
export const optionSources = {
  material: {
    key: 'materialId', label: m => `${m.materialCode || ''} ${m.materialName || m.materialId}`.trim(),
    page: (keyword, pageNum, pageSize, query) => getMaterialPageApi({ ...query, keyword, pageNum, pageSize }),
    byId: byId('/material')
  },
  product: {
    key: 'productId', label: p => `${p.serialNo || p.productId} (${p.productionBatchNo || '无批次'})`,
    page: (serialNo, pageNum, pageSize, query) => getFinishedProductPageApi({ ...query, serialNo, pageNum, pageSize }),
    byId: byId('/product')
  },
  pick: {
    key: 'pickId', label: p => p.pickNo,
    page: (keyword, pageNum, pageSize, query) => getPickDocumentPageApi({ ...query, keyword, pageNum, pageSize }),
    byId: byId('/pick/document')
  },
  inbound: {
    key: 'inboundId', label: p => p.inboundNo,
    page: (inboundNo, pageNum, pageSize, query) => getInboundPageApi({ ...query, inboundNo, pageNum, pageSize }),
    byId: byId('/inbound/detail')
  },
  outbound: {
    key: 'outboundId', label: p => p.outboundNo,
    page: (keyword, pageNum, pageSize, query) => getOutboundPageApi({ ...query, keyword, pageNum, pageSize }),
    byId: byId('/outbound')
  },
  supplier: {
    key: 'supplierId', label: p => p.supplierName,
    page: (keyword, pageNum, pageSize, query) => getSupplierPageApi({ ...query, keyword, pageNum, pageSize }),
    byId: byId('/supplier')
  }
}
