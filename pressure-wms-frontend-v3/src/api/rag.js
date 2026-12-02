import request from '@/utils/request'

const AI_TIMEOUT = 240000

export const ragStatusApi = () => request({ url: '/rag/status', method: 'get' })
export const ragDocumentsApi = () => request({ url: '/rag/documents', method: 'get' })
export const ragUploadApi = data => request({ url: '/rag/upload', method: 'post', timeout: AI_TIMEOUT, data })
export const ragDownloadApi = id => request({ url: '/rag/download', method: 'post', data: { id } })
export const ragUpdateApi = data => request({ url: '/rag/update', method: 'post', timeout: AI_TIMEOUT, data })
export const ragDeleteApi = id => request({ url: '/rag/delete', method: 'post', data: { id } })
export const ragReindexApi = id => request({ url: '/rag/reindex', method: 'post', timeout: AI_TIMEOUT, data: { id } })

export const ragChatApi = data => request({ url: '/rag/chat', method: 'post', timeout: AI_TIMEOUT, data })
export const ragHistoryApi = sessionId => request({ url: '/rag/history', method: 'get', params: { sessionId } })
export const ragSessionsApi = (q, limit = 50) => request({ url: '/rag/sessions', method: 'get', params: { q: q || undefined, limit } })
export const ragClearHistoryApi = sessionId => request({ url: '/rag/history/clear', method: 'post', data: { sessionId } })

export const graphStatusApi = () => request({ url: '/graph/status', method: 'get' })
export const graphSubgraphApi = (keyword, depth) => request({ url: '/graph/subgraph', method: 'get', params: { keyword, depth } })
export const graphRebuildApi = () => request({ url: '/graph/rebuild', method: 'post', timeout: AI_TIMEOUT })

export const workflowStatusApi = () => request({ url: '/workflow/status', method: 'get' })
export const workflowRunApi = data => request({ url: '/workflow/run', method: 'post', timeout: AI_TIMEOUT, data })
