import { computed, ref } from 'vue'
import { getStorageListApi, getLocationListApi } from '@/api/basicData'

export function useWarehouseCatalog(form) {
  const storages = ref([])
  const allLocations = ref([])
  const locations = computed(() => allLocations.value.filter(l => l.status !== 0
    && String(l.storageId) === String(form.storageId)))

  async function loadWarehouses() {
    const [s, l] = await Promise.all([getStorageListApi(), getLocationListApi()])
    storages.value = (s.data || []).filter(item => item.status !== 0)
    allLocations.value = l.data || []
  }

  function onStorageChange() {
    const valid = new Set(locations.value.map(l => String(l.locationId)))
    form.details.forEach(d => {
      if (!valid.has(String(d.locationId))) d.locationId = null
      if (d.productIds) d.productIds = []
    })
  }

  return { storages, locations, loadWarehouses, onStorageChange }
}
