import request from '@/utils/request'

export function loginApi(data) {
  return request({
    url: '/user/login',
    method: 'post',
    data
  })
}

export function getUserInfoApi() {
  return request({
    url: '/user/info',
    method: 'get'
  })
}

export function logoutApi() {
  return request({
    url: '/user/logout',
    method: 'post',
    silent: true
  })
}

export function getProfileApi() {
  return request({
    url: '/user/profile',
    method: 'get'
  })
}

export function updateSelfProfileApi(data) {
  return request({
    url: '/user/self/profile',
    method: 'put',
    data
  })
}

export function updateSelfPasswordApi(data) {
  return request({
    url: '/user/self/password',
    method: 'put',
    data
  })
}
