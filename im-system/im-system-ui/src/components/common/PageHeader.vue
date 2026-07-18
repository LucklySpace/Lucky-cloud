<template>
  <slot />
</template>

<script setup lang="ts">
defineProps<{
  title?: string
  description?: string
  titleKey?: string
  descriptionKey?: string
}>()
</script>
