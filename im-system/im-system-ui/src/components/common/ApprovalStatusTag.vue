<template>
  <el-tag :type="tagType" size="small" effect="light">
    {{ label }}
  </el-tag>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

const props = defineProps<{
  status?: string | null
}>()

const { t } = useI18n()

const normalized = computed(() => String(props.status || '').trim().toUpperCase())

const tagType = computed(() => {
  switch (normalized.value) {
    case 'APPROVED':
      return 'success'
    case 'REJECTED':
      return 'danger'
    case 'TIMEOUT':
      return 'warning'
    case 'PENDING':
      return 'info'
    default:
      return 'info'
  }
})

const label = computed(() => {
  const key = `page.approvalManage.status.${normalized.value}`
  const text = t(key)
  return text === key ? normalized.value || '-' : text
})
</script>
