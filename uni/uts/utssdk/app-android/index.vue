<template><view /></template>
<script lang="uts">
import GlassControl from 'com.sandrox.fluvetro.controls.GlassControl'

export default {
  name: 'fluvetro-view',
  emits: ['glassevent'],
  props: {
    configuration: { type: String, default: '' }
  },
  watch: {
    configuration: {
      handler(value: string, previous: string) {
        if (value.length == 0) this.$el?.clear()
        else this.$el?.configure(value)
      },
      immediate: false
    }
  },
  NVLoad(): GlassControl {
    const control = new GlassControl($androidContext!)
    control.setListener((kind: string, index: Int, status: string, message: string, height: Int) => {
      this.$emit('glassevent', { kind: kind, index: index, status: status, message: message, height: height })
    })
    return control
  },
  NVLoaded() {
    if (this.configuration.length > 0) this.$el?.configure(this.configuration)
  },
  NVBeforeUnload() {
    this.$el?.close()
  }
}
</script>
