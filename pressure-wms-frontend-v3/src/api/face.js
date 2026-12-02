import request from '@/utils/request'

export const faceStatusApi = () => request({ url: '/face/status', method: 'get', silent: true })
export const startLivenessApi = signal => request({ url: '/face/challenge', method: 'post', silent: true, signal })
export const faceLoginApi = (image, options = {}) =>
  request({
    url: '/face/login',
    method: 'post',
    data: { image, challengeId: options.challengeId },
    silent: options.silent ?? true,
    signal: options.signal
  })
export const faceRegisterApi = (image, note) => request({ url: '/face/register', method: 'post', data: { image, note } })
export const faceVerifyApi = image => request({ url: '/face/verify', method: 'post', data: { image } })
export const faceRecordsApi = () => request({ url: '/face/records', method: 'get' })
export const faceUpdateApi = data => request({ url: '/face/update', method: 'post', data })
export const faceDeleteApi = id => request({ url: '/face/delete', method: 'post', data: id === undefined ? { all: true } : { id } })
