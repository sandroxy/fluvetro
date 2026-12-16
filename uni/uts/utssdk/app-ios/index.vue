<template><view /></template>
<script lang="uts">
import { GlassBinding, GlassControl } from 'Fluvetro'

export default {
  name: 'fluvetro-view',
  emits: ['glassevent'],
  data() { return { binding: null as GlassBinding | null } },
  props: { configuration: { type: String, default: '' } },
  watch: {
    configuration: {
      handler(value: string, previous: string) { this.binding?.configure(value) },
      immediate: false
    }
  },
  NVLoad(): GlassControl {
    const binding = new GlassBinding((kind: string, index: Int, status: string, message: string, height: Int) => {
      const detail: UTSJSONObject = { kind, index, status, message, height }
      // The classic iOS component passes its parameters directly to the Weex event.
      const event: UTSJSONObject = { detail: detail.toMap() }
      this.$emit('glassevent', event.toMap())
    })
    this.binding = binding
    return binding.view
  },
  NVLoaded() { this.binding?.configure(this.configuration) },
  NVBeforeUnload() {
    this.binding?.close()
    this.binding = null
  }
}
</script>
