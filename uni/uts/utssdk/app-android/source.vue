<template><view /></template>
<script lang="uts">
import BackdropMarker from 'com.sandrox.fluvetro.controls.BackdropMarker'

export default {
  name: 'fluvetro-source',
  props: {
    source: { type: String, default: '' },
    revision: { type: Number, default: 0 }
  },
  watch: {
    source: {
      handler(value: string, previous: string) { this.$el?.setSourceName(value) },
      immediate: false
    },
    revision: {
      handler(value: number, previous: number) { this.$el?.refresh() },
      immediate: false
    }
  },
  NVLoad(): BackdropMarker {
    return new BackdropMarker($androidContext!)
  },
  NVLoaded() { this.$el?.setSourceName(this.source) },
  NVBeforeUnload() { this.$el?.close() }
}
</script>
