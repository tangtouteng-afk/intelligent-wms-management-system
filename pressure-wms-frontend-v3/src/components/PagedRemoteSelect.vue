<template>
  <el-select
    :model-value="modelValue" filterable remote :remote-method="search" :loading="state.loading"
    :multiple="multiple" :clearable="clearable" :allow-create="allowCreate" :disabled="disabled"
    :placeholder="placeholder" style="width: 100%" @visible-change="onVisible"
    @update:model-value="$emit('update:modelValue', $event)" @change="change"
  >
    <el-option v-for="item in state.options" :key="String(item[key])" :value="item[key]" :label="label(item)" />
    <template #footer>
      <div class="options-footer" @mousedown.prevent>
        <el-button v-if="state.error" link type="warning" @click.stop="retry">加载失败，点击重试</el-button>
        <el-button v-else-if="state.loaded < state.total" link type="primary" :loading="state.loading" @click.stop="pager.more()">加载更多（{{ state.loaded }}/{{ state.total }}）</el-button>
        <span v-else>输入关键词搜索{{ state.page ? ` · 共 ${state.total} 项` : '' }}</span>
      </div>
    </template>
  </el-select>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, watch } from 'vue'
import { optionSources } from '@/api/optionSources'
import { createPagedOptions, newOptionsState } from '@/utils/pagedOptions'
const props = defineProps({
  modelValue: { type: [String, Number, Array], default: null },
  source: { type: String, required: true },
  query: { type: Object, default: () => ({}) },
  valueKey: { type: String, default: '' },
  multiple: Boolean, allowCreate: Boolean, disabled: Boolean,
  clearable: { type: Boolean, default: true },
  placeholder: { type: String, default: '输入关键词搜索或加载更多' }
})
const emit = defineEmits(['update:modelValue', 'change'])
const source = computed(() => optionSources[props.source])
const key = computed(() => props.valueKey || source.value.key)
const state = reactive(newOptionsState())
const selected = () => (Array.isArray(props.modelValue) ? props.modelValue : [props.modelValue]).filter(v => v !== null && v !== undefined && v !== '')
const pager = createPagedOptions((keyword, page, size) => source.value.page(keyword, page, size, props.query), {
  state, keyOf: item => item[key.value], selected
})
const label = item => props.valueKey ? String(item[key.value]) : source.value.label(item)
let timer
let visible = false
let hydrationVersion = 0
function search(keyword) {
  clearTimeout(timer)
  pager.cancel()
  timer = setTimeout(() => pager.search(keyword), 250)
}
function onVisible(open) {
  visible = open
  if (open && !state.loading && state.page === 0) { clearTimeout(timer); pager.search('') }
}
function retry() {
  if (state.page) pager.more()
  else pager.search(state.keyword)
}
function change(value) {
  const values = Array.isArray(value) ? value : [value]
  const items = values.map(v => state.options.find(item => String(item[key.value]) === String(v))).filter(Boolean)
  emit('change', value, props.multiple ? items : items[0])
}
watch(() => props.modelValue, async () => {
  const version = ++hydrationVersion
  const missing = selected().filter(v => !state.options.some(item => String(item[key.value]) === String(v)))
  if (props.valueKey) {
    pager.remember(missing.map(v => ({ [key.value]: v })))
    return
  }
  const rows = await Promise.all(missing.map(v => source.value.byId(v).then(res => res.data).catch(() => null)))
  if (version === hydrationVersion) pager.remember(rows.filter(Boolean))
}, { immediate: true, deep: true })
watch(() => JSON.stringify(props.query), () => {
  clearTimeout(timer)
  pager.cancel()
  if (visible) pager.search('')
})
onBeforeUnmount(() => { clearTimeout(timer); pager.cancel(); hydrationVersion++ })
</script>

<style scoped>
.options-footer { text-align: center; font-size: 12px; color: #909399; }
</style>
