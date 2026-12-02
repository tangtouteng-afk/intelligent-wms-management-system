import test from 'node:test'
import assert from 'node:assert/strict'
import { filterRoutesByPermission } from '../src/utils/permissionFilter.js'

test('filterRoutesByPermission rewrites parent redirect when default child is filtered out', () => {
  const routes = [
    {
      path: '/purchase',
      redirect: '/purchase/order',
      meta: { title: '采购' },
      children: [
        { path: 'order', meta: { permission: 'purchase:order:view' } },
        { path: 'inbound', meta: { permission: 'purchase:inbound:view' } }
      ]
    }
  ]

  const filtered = filterRoutesByPermission(routes, p => p === 'purchase:inbound:view')
  assert.equal(filtered.length, 1)
  assert.equal(filtered[0].children.length, 1)
  assert.equal(filtered[0].redirect, '/purchase/inbound')
})

test('filterRoutesByPermission drops parent group when all children are unauthorized', () => {
  const routes = [
    {
      path: '/basic',
      redirect: '/basic/user',
      meta: { title: '基础数据' },
      children: [{ path: 'user', meta: { permission: 'basic:user:view' } }]
    }
  ]

  const filtered = filterRoutesByPermission(routes, () => false)
  assert.equal(filtered.length, 0)
})
