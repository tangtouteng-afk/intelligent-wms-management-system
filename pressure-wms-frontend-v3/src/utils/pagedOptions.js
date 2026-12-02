export const newOptionsState = () => ({ options: [], keyword: '', page: 0, loaded: 0, total: 0, loading: false, error: false })

// A new search invalidates older responses; selected records survive searches and page changes.
export function createPagedOptions(fetchPage, { state = newOptionsState(), keyOf, selected = () => [], pageSize = 30 }) {
  let version = 0
  const merge = rows => [...new Map(rows.map(row => [String(keyOf(row)), row])).values()]
  const retained = () => {
    const keys = new Set(selected().map(String))
    return state.options.filter(row => keys.has(String(keyOf(row))))
  }
  async function load(page, currentVersion) {
    state.loading = true
    state.error = false
    try {
      const response = await fetchPage(state.keyword, page, pageSize)
      if (currentVersion !== version) return
      const data = response.data || {}
      const rows = data.rows || data.list || data.records || []
      state.options = merge([...(page === 1 ? retained() : state.options), ...rows])
      state.page = page
      state.loaded = (page === 1 ? 0 : state.loaded) + rows.length
      state.total = Number(data.total ?? state.loaded)
    } catch (_) {
      if (currentVersion === version) state.error = true
    } finally {
      if (currentVersion === version) state.loading = false
    }
  }
  return {
    state,
    search(keyword = '') {
      version++
      state.keyword = keyword.trim()
      state.options = retained()
      state.page = state.loaded = state.total = 0
      return load(1, version)
    },
    more() {
      if (state.loading || (state.page > 0 && state.loaded >= state.total)) return
      return load(state.page + 1, version)
    },
    remember(rows) { state.options = merge([...state.options, ...rows]) },
    cancel() { version++; state.loading = false }
  }
}
