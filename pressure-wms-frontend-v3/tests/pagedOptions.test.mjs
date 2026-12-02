import test from 'node:test'
import assert from 'node:assert/strict'
import { createPagedOptions } from '../src/utils/pagedOptions.js'

test('all records remain reachable beyond the old 200-row limit', async () => {
  const rows = Array.from({ length: 245 }, (_, id) => ({ id: id + 1 }))
  const pager = createPagedOptions(async (_, page, size) => ({ data: { rows: rows.slice((page - 1) * size, page * size), total: rows.length } }), { keyOf: r => r.id })
  await pager.search('')
  while (pager.state.loaded < pager.state.total) await pager.more()
  assert.equal(pager.state.options.length, 245)
  assert.equal(pager.state.options.at(-1).id, 245)
})

test('an older search cannot overwrite newer results or clear its loading state', async () => {
  const pending = []
  const pager = createPagedOptions(() => new Promise(resolve => pending.push(resolve)), { keyOf: r => r.id })
  const older = pager.search('old')
  const newer = pager.search('new')
  pending[0]({ data: { rows: [{ id: 1 }], total: 1 } })
  await older
  assert.equal(pager.state.loading, true)
  assert.deepEqual(pager.state.options, [])
  pending[1]({ data: { rows: [{ id: 2 }], total: 1 } })
  await newer
  assert.deepEqual(pager.state.options, [{ id: 2 }])
  assert.equal(pager.state.keyword, 'new')
})

test('selection labels survive searches and retained values do not inflate pagination counts', async () => {
  const pager = createPagedOptions(async () => ({ data: { rows: [{ id: 2, name: 'new' }], total: 1 } }), { keyOf: r => r.id, selected: () => [1] })
  pager.remember([{ id: 1, name: 'selected' }, { id: 9, name: 'unselected' }])
  await pager.search('new')
  assert.deepEqual(pager.state.options.map(r => r.id), [1, 2])
  assert.equal(pager.state.loaded, 1)
  assert.equal(pager.state.total, 1)
})

test('a failed next page can be retried without losing existing results', async () => {
  let fail = true
  const pager = createPagedOptions(async (_, page) => {
    if (page === 2 && fail) { fail = false; throw new Error('offline') }
    return { data: { rows: [{ id: page }], total: 2 } }
  }, { keyOf: r => r.id })
  await pager.search()
  await pager.more()
  assert.equal(pager.state.error, true)
  assert.equal(pager.state.page, 1)
  assert.deepEqual(pager.state.options, [{ id: 1 }])
  await pager.more()
  assert.equal(pager.state.error, false)
  assert.deepEqual(pager.state.options, [{ id: 1 }, { id: 2 }])
})

test('cancel invalidates outstanding requests and duplicate loads are ignored', async () => {
  let resolve
  let calls = 0
  const pager = createPagedOptions(() => { calls++; return new Promise(r => { resolve = r }) }, { keyOf: r => r.id })
  const load = pager.search()
  await pager.more()
  assert.equal(calls, 1)
  pager.cancel()
  resolve({ data: { rows: [{ id: 1 }], total: 1 } })
  await load
  assert.deepEqual(pager.state.options, [])
  assert.equal(pager.state.loading, false)
})
