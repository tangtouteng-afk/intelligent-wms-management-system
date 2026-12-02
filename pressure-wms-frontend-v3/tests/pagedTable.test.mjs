import test from 'node:test'
import assert from 'node:assert/strict'
import { usePagedTable } from '../src/composables/usePagedTable.js'

test('table pagination forwards page and filters, and changing page size starts at page one', async () => {
  const calls = []
  const table = usePagedTable(async query => {
    calls.push(query)
    return { data: { rows: [{ id: (query.pageNum - 1) * query.pageSize + 1 }], total: 65 } }
  }, { locationId: 7 })
  table.query.pageNum = 2
  await table.load()
  assert.equal(table.rows.value[0].id, 11)
  assert.equal(table.total.value, 65)
  assert.deepEqual(calls[0], { pageNum: 2, pageSize: 10, locationId: 7 })
  table.query.pageSize = 20
  await table.changeSize()
  assert.equal(calls[1].pageNum, 1)
  assert.equal(calls[1].pageSize, 20)
  assert.equal(calls[1].locationId, 7)
})

test('a late location response cannot replace a different location or clear its loading indicator', async () => {
  const pending = []
  const table = usePagedTable(() => new Promise(resolve => pending.push(resolve)), { locationId: 1 })
  const first = table.load()
  table.reset({ locationId: 2 })
  const second = table.load()
  pending[0]({ data: { rows: [{ id: 'old' }], total: 1 } })
  await first
  assert.deepEqual(table.rows.value, [])
  assert.equal(table.loading.value, true)
  pending[1]({ data: { rows: [{ id: 'new' }], total: 1 } })
  await second
  assert.equal(table.rows.value[0].id, 'new')
  assert.equal(table.query.locationId, 2)
  assert.equal(table.loading.value, false)
})

test('deleting the last row on a final page returns to the last existing page', async () => {
  const pages = []
  const table = usePagedTable(async ({ pageNum }) => {
    pages.push(pageNum)
    return { data: { rows: pageNum === 2 ? [{ id: 11 }] : [], total: 20 } }
  })
  table.query.pageNum = 3
  await table.load()
  assert.deepEqual(pages, [3, 2])
  assert.equal(table.query.pageNum, 2)
  assert.equal(table.rows.value[0].id, 11)
  assert.equal(table.loading.value, false)
})

test('an empty result resets an out-of-range page without repeatedly reloading', async () => {
  let calls = 0
  const table = usePagedTable(async () => { calls++; return { data: { rows: [], total: 0 } } })
  table.query.pageNum = 2
  await table.load()
  assert.equal(table.query.pageNum, 1)
  assert.equal(calls, 2)
  assert.equal(table.total.value, 0)
})
