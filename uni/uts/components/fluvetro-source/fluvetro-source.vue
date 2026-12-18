<template>
  <fluvetro-native-source />
</template>
<script>
import { installGlassComponents } from '@/uni_modules/Sandrox-Fluvetro'
installGlassComponents()
// The single native root inherits the page's attributes, styles and listeners.
export default { name: 'fluvetro-source' }
</script>
