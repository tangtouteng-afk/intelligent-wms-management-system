import test from 'node:test'
import { purchaseOrderPayload } from '../src/utils/wmsContracts.js'
import assert from 'node:assert/strict'

test('purchase submission preserves a free item and rejects incomplete rows instead of dropping them', () => {
  const row = { materialId: 1, quantity: 2, unitPrice: 0 }
  const form = { supplierId: 1, orderDate: '2026-12-02', details: [row] }
  assert.equal(purchaseOrderPayload(form).detailList[0].unitPrice, 0)
  for (const invalid of [null, { ...row, materialId: null }, { ...row, quantity: 0 }, { ...row, quantity: Infinity }, { ...row, unitPrice: -1 }, { ...row, unitPrice: null }]) {
    assert.throws(() => purchaseOrderPayload({ ...form, details: [row, invalid] }), /逐行/)
  }
  assert.throws(() => purchaseOrderPayload({ ...form, supplierId: null }), /供应商/)
  assert.throws(() => purchaseOrderPayload({ ...form, details: [] }), /明细/)
})
import { inboundPayload, outboundPayload, inboundQcPayload, pickApplicationPayload, pickReturnPayload, countPayload, countMeasurementsPayload, warningConfigPayload } from '../src/utils/wmsContracts.js'

test('inbound request nests its header in document and preserves material/location/batch', () => {
  const form = { inboundType: 'PURCHASE', storageId: 7, remark: '到货', details: [{ materialId: 2, locationId: 9, batchNo: 'B1', quantity: 4 }] }
  const body = inboundPayload(form)
  assert.deepEqual(body.document, { inboundType: 'PURCHASE', storageId: 7, remark: '到货' })
  assert.deepEqual(body.details[0], { materialId: 2, locationId: 9, batchNo: 'B1', quantity: 4 })
  body.details[0].quantity = 8
  assert.equal(form.details[0].quantity, 4)
})

test('incomplete rows cannot be silently removed from a warehouse request', () => {
  const form = { storageId: 7, details: [{ materialId: 2, quantity: 1 }] }
  assert.throws(() => inboundPayload(form), /库位/)
  assert.throws(() => outboundPayload(form), /库位/)
  assert.throws(() => outboundPayload({ details: [] }), /仓库/)
})

test('outbound request retains warehouse and selected serial-number IDs', () => {
  const body = outboundPayload({ storageId: 7, outboundType: 'SALE', customerName: '客户', details: [{ materialId: 2, locationId: 9, quantity: 2, batchNo: 'P1', productIds: [3, 4] }] })
  assert.equal(body.storageId, 7)
  assert.deepEqual(body.details[0].productIds, [3, 4])
})

test('production receipt serials must match the batch quantity and be distinct', () => {
  const row = { materialId: 2, locationId: 9, batchNo: 'PB', quantity: 2, serialText: 'SN1\nSN2' }
  const form = { storageId: 1, inboundType: 'PRODUCTION', details: [row] }
  assert.deepEqual(inboundPayload(form).details[0].serialNos, ['SN1', 'SN2'])
  row.serialText = 'SN1\nSN1'
  assert.throws(() => inboundPayload(form), /序列号/)
})

test('quality inspection sends a result for each inbound detail using backend field names', () => {
  const body = inboundQcPayload([{ detailId: 5, quantity: 10, qcResult: 'PASS', sampleQuantity: 2, defectQuantity: 0 }])
  assert.deepEqual(body, [{ inboundDetailId: 5, qcResult: 'PASS', sampleQuantity: 2, defectQuantity: 0, defectDescription: '' }])
  const rejected = { detailId: 5, quantity: 10, qcResult: 'REJECT', sampleQuantity: 2, defectQuantity: 1 }
  assert.equal(inboundQcPayload([rejected])[0].qcResult, 'REJECT')
  assert.throws(() => inboundQcPayload([{ ...rejected, defectQuantity: 3 }]), /抽样/)
})

test('pick application uses the application DTO and does not drop the requested quantity', () => {
  const body = pickApplicationPayload({ materialId: 4, quantity: 3, workOrderNo: 'WO1', remark: '生产' })
  assert.equal(body.application.quantity, 3)
  assert.equal(body.application.prodWorkOrderNo, 'WO1')
  assert.equal(body.application.materialId, 4)
  assert.throws(() => pickApplicationPayload({ materialId: 4, quantity: 0 }), /数量/)
})

test('returns respect the remaining issued balance and require a reason', () => {
  const rows = [{ detailId: 1, actualQuantity: 5, returnedQuantity: 2, returnQuantity: 3 }]
  assert.deepEqual(pickReturnPayload(rows, ' 余料 '), { reason: '余料', items: [{ detailId: 1, returnQuantity: 3 }] })
  assert.throws(() => pickReturnPayload(rows, ''), /原因/)
  assert.throws(() => pickReturnPayload([{ ...rows[0], returnQuantity: 4 }], '余料'), /余额/)
})

test('count requests reject duplicate stock keys and distinguish unmeasured rows from zero', () => {
  const row = { materialId: 2, locationId: 3, batchNo: ' B1 ' }
  assert.equal(countPayload({ storageId: 1, details: [row] }).details[0].batchNo, 'B1')
  assert.throws(() => countPayload({ storageId: 1, details: [row, { ...row, batchNo: 'B1' }] }), /重复/)
  assert.throws(() => countMeasurementsPayload([{ detailId: 1, actualQuantity: null }]), /未盘/)
  assert.equal(countMeasurementsPayload([{ detailId: 1, actualQuantity: 0 }])[0].actualQuantity, 0)
})

test('only pick outbound carries an explicit issued source', () => {
  const form = { storageId: 1, outboundType: 'PICK', details: [{ materialId: 2, locationId: 3, quantity: 1 }] }
  assert.throws(() => outboundPayload(form), /来源/)
  assert.equal(outboundPayload({ ...form, pickId: 7 }).pickId, 7)
  assert.equal(outboundPayload({ ...form, outboundType: 'SALE', pickId: 7 }).pickId, null)
})

test('sales order reference survives submission and is cleared for other outbound types', () => {
  const form = { storageId: 1, outboundType: 'SALE', salesOrderNo: ' SO-42 ', details: [{ materialId: 2, locationId: 3, quantity: 1 }] }
  assert.equal(outboundPayload(form).salesOrderNo, 'SO-42')
  assert.equal(outboundPayload({ ...form, outboundType: 'RETURN' }).salesOrderNo, null)
})

test('optional inbound price is preserved and non-finite quantities are rejected', () => {
  const form = { storageId: 1, inboundType: 'PURCHASE', details: [{ materialId: 2, locationId: 3, quantity: 1, unitPrice: 0 }] }
  assert.equal(inboundPayload(form).details[0].unitPrice, 0)
  assert.throws(() => inboundPayload({ ...form, details: [{ ...form.details[0], unitPrice: -1 }] }), /单价/)
  assert.throws(() => inboundPayload({ ...form, details: [{ ...form.details[0], quantity: Infinity }] }), /数量/)
})

test('warning thresholds distinguish zero from missing and remove inactive bounds', () => {
  const form = { materialId: 1, warnType: 'BOTH', minThreshold: 0, maxThreshold: 10, isEnabled: 0 }
  assert.equal(warningConfigPayload(form).minThreshold, 0)
  assert.equal(warningConfigPayload(form).isEnabled, 0)
  assert.throws(() => warningConfigPayload({ ...form, minThreshold: 11 }), /下限/)
  assert.throws(() => warningConfigPayload({ ...form, maxThreshold: null }), /阈值/)
  assert.throws(() => warningConfigPayload({ ...form, maxThreshold: Infinity }), /阈值/)
  assert.equal(warningConfigPayload({ ...form, warnType: 'LOW', maxThreshold: 99 }).maxThreshold, null)
  assert.equal(warningConfigPayload({ ...form, warnType: 'HIGH', minThreshold: 99 }).minThreshold, null)
})
