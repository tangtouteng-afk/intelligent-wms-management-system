import { reactive, ref } from 'vue'

// Share paging state and ignore responses from a page/filter that is no longer current.
export function usePagedTable(fetchPage, initialQuery = {}) {
  const query = reactive({ pageNum: 1, pageSize: 10, ...initialQuery })
  const rows = ref([])
  const total = ref(0)
  const loading = ref(false)
  let version = 0

  async function load() {
    const currentVersion = ++version
    const params = { ...query }
    loading.value = true
    try {
      const response = await fetchPage(params)
      if (currentVersion !== version) return
      const page = response.data || {}
      const items = page.rows || page.list || page.records || []
      total.value = Number(page.total ?? items.length)
      const lastPage = Math.max(1, Math.ceil(total.value / params.pageSize))
      if (params.pageNum > lastPage) {
        query.pageNum = lastPage
        return await load()
      }
      rows.value = items
    } catch (_) {
      if (currentVersion === version) { rows.value = []; total.value = 0 }
      // The request interceptor displays the API error.
    } finally {
      if (currentVersion === version) loading.value = false
    }
  }

  function reset(extra = {}) {
    version++
    Object.assign(query, extra, { pageNum: 1 })
    rows.value = []
    total.value = 0
    loading.value = false
  }

  function changeSize() {
    query.pageNum = 1
    return load()
  }
  return { query, rows, total, loading, load, reset, changeSize }
}
