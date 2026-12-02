// Keep business requests aligned with the backend DTOs. Reject incomplete rows instead of dropping them.
export function purchaseOrderPayload(form) {
  if (!form.supplierId) throw new Error('请选择供应商')
  if (!form.details?.length) throw new Error('请至少添加一条采购明细')
  const detailList = form.details.map(d => {
    if (!d || !d.materialId || !Number.isFinite(Number(d.quantity)) || !(Number(d.quantity) > 0)
      || d.unitPrice == null || d.unitPrice === '' || !Number.isFinite(Number(d.unitPrice)) || Number(d.unitPrice) < 0) {
      throw new Error('请逐行选择物料，采购数量须大于0，单价须大于等于0')
    }
    return { materialId: d.materialId, quantity: d.quantity, unitPrice: d.unitPrice, expectedDeliveryDate: d.expectedDeliveryDate || undefined }
  })
  return {
    supplierId: form.supplierId, orderDate: form.orderDate,
    expectedDeliveryDate: form.expectedDeliveryDate || undefined, detailList
  }
}

export function warningConfigPayload(form) {
  if (!form.materialId || !['LOW', 'HIGH', 'BOTH'].includes(form.warnType)) throw new Error('请选择物料和预警类型')
  const valid = n => n != null && n !== '' && Number.isFinite(Number(n)) && Number(n) >= 0
  if ((form.warnType !== 'HIGH' && !valid(form.minThreshold)) || (form.warnType !== 'LOW' && !valid(form.maxThreshold))) {
    throw new Error('请填写大于等于0的预警阈值')
  }
  if (form.warnType === 'BOTH' && Number(form.minThreshold) > Number(form.maxThreshold)) throw new Error('库存下限不能大于上限')
  return {
    configId: form.configId,
    materialId: form.materialId,
    warnType: form.warnType,
    minThreshold: form.warnType === 'HIGH' ? null : form.minThreshold,
    maxThreshold: form.warnType === 'LOW' ? null : form.maxThreshold,
    notifyRoles: form.notifyRoles?.trim() || '',
    isEnabled: form.isEnabled ?? 1
  }
}

function requireDetails(details) {
  if (!details?.length || details.some(d => !d.materialId || !d.locationId || !Number.isFinite(Number(d.quantity)) || !(Number(d.quantity) > 0))) {
    throw new Error('请为每条明细选择物料、库位并填写大于0的数量')
  }
  return details.map(d => ({ ...d }))
}

export function inboundPayload(form) {
  if (!form.storageId) throw new Error('请选择目标仓库')
  const details = requireDetails(form.details).map(({ serialText, ...row }) => {
    if (row.unitPrice != null && (!Number.isFinite(Number(row.unitPrice)) || Number(row.unitPrice) < 0)) {
      throw new Error('入库单价须为大于等于0的数值')
    }
    if (form.inboundType === 'PRODUCTION' && serialText?.trim()) {
      const serialNos = serialText.trim().split(/\s*\n\s*/)
      if (!row.batchNo?.trim() || serialNos.length !== Number(row.quantity) || new Set(serialNos).size !== serialNos.length) {
        throw new Error('请填写生产批次，每件成品对应一个不同的序列号')
      }
      row.serialNos = serialNos
    }
    return row
  })
  return {
    document: { inboundType: form.inboundType, storageId: form.storageId, remark: form.remark },
    details
  }
}

export function outboundPayload(form) {
  if (!form.storageId) throw new Error('请选择出库仓库')
  if (form.outboundType === 'PICK' && !form.pickId) throw new Error('请选择已完成的来源领料单')
  return {
    outboundType: form.outboundType,
    pickId: form.outboundType === 'PICK' ? form.pickId : null,
    storageId: form.storageId,
    customerName: form.customerName,
    salesOrderNo: form.outboundType === 'SALE' ? form.salesOrderNo?.trim() || null : null,
    remark: form.remark,
    details: requireDetails(form.details)
  }
}

export function pickApplicationPayload(form) {
  if (!form.materialId || !(Number(form.quantity) > 0)) throw new Error('请选择物料并填写申请数量')
  return { application: { materialId: form.materialId, quantity: form.quantity, prodWorkOrderNo: form.workOrderNo, remark: form.remark }, details: [] }
}

export function pickReturnPayload(details, reason) {
  if (!reason?.trim()) throw new Error('请填写退料原因')
  const items = details.filter(d => Number(d.returnQuantity) > 0).map(d => {
    if (!d.detailId || Number(d.returnQuantity) > Number(d.actualQuantity || 0) - Number(d.returnedQuantity || 0)) throw new Error('退料数量不能超过实发可退余额')
    return { detailId: d.detailId, returnQuantity: d.returnQuantity }
  })
  if (!items.length || details.some(d => Number(d.returnQuantity) < 0)) throw new Error('请填写有效的退料数量')
  return { reason: reason.trim(), items }
}

export function countPayload(form) {
  if (!form.storageId || !form.details?.length) throw new Error('请选择仓库并添加盘点明细')
  const keys = new Set()
  const details = form.details.map(d => {
    if (!d.materialId || !d.locationId) throw new Error('请逐行选择物料和库位')
    const row = { materialId: d.materialId, locationId: d.locationId, batchNo: d.batchNo?.trim() || '' }
    const key = JSON.stringify([row.materialId, row.locationId, row.batchNo])
    if (keys.has(key)) throw new Error('同一物料、库位和批次不能重复盘点')
    keys.add(key)
    return row
  })
  return { count: { storageId: form.storageId, countType: form.countType, remark: form.remark }, details }
}

export function countMeasurementsPayload(details) {
  if (!details?.length || details.some(d => !d.detailId || d.actualQuantity == null || !Number.isFinite(Number(d.actualQuantity)) || Number(d.actualQuantity) < 0)) throw new Error('请逐行录入实盘数量，未盘项不能留空')
  return details.map(d => ({ detailId: d.detailId, actualQuantity: d.actualQuantity, remark: d.diffReason || '' }))
}

export function inboundQcPayload(details) {
  if (!details?.length) throw new Error('入库单没有可检验的明细')
  return details.map(d => {
    if (!d.detailId || !['PASS', 'REJECT'].includes(d.qcResult)
      || !(Number(d.sampleQuantity) > 0) || Number(d.sampleQuantity) > Number(d.quantity)
      || d.defectQuantity == null || !(Number(d.defectQuantity) >= 0) || Number(d.defectQuantity) > Number(d.sampleQuantity)) {
      throw new Error('请逐项填写质检结论，抽样数量须大于0且不超过入库数量，不合格数量不得超过抽样数量')
    }
    return {
      inboundDetailId: d.detailId,
      qcResult: d.qcResult,
      sampleQuantity: d.sampleQuantity,
      defectQuantity: d.defectQuantity,
      defectDescription: d.defectDescription || ''
    }
  })
}
