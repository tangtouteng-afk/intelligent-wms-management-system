/**
 * Filter dynamic routes by permission checker and rewrite parent redirects
 * when the default child route is filtered out.
 *
 * @param {Array} routes
 * @param {Function|{hasPermission: Function}} permissionChecker
 * @returns {Array}
 */
export function filterRoutesByPermission(routes, permissionChecker) {
  const hasPermission =
    typeof permissionChecker === 'function'
      ? permissionChecker
      : perm => permissionChecker.hasPermission(perm)

  const result = []
  for (const route of routes) {
    if (route.meta?.permission && !hasPermission(route.meta.permission)) {
      continue
    }
    const copy = { ...route }
    if (Array.isArray(route.children)) {
      copy.children = filterRoutesByPermission(route.children, hasPermission)
      if (!copy.meta?.hidden && copy.children.length === 0) {
        continue
      }
      if (copy.redirect && copy.children.length > 0) {
        const basePath = copy.path.endsWith('/') ? copy.path.slice(0, -1) : copy.path
        const allowedPaths = copy.children.map(c =>
          c.path.startsWith('/') ? c.path : `${basePath}/${c.path}`
        )
        if (!allowedPaths.includes(copy.redirect)) {
          copy.redirect = allowedPaths[0]
        }
      }
    }
    result.push(copy)
  }
  return result
}
