<template>
  <el-tag :type="Number(status) === 1 ? 'success' : 'info'" size="small" effect="light">
    {{ Number(status) === 1 ? t('common.enabled') : t('common.disabled') }}
  </el-tag>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n'

defineProps<{
  status?: number
}>()

const { t } = useI18n()
</script>
