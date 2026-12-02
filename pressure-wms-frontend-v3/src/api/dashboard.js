import request from '@/utils/request'

export function getDashboardStatsApi() {
  return request({
    url: '/dashboard/stats',
    method: 'get'
  })
}
