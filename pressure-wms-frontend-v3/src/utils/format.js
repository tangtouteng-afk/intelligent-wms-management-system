export function formatDateTime(val) {
  if (!val) return '-'
  return String(val).replace('T', ' ').slice(0, 19)
}
