<template>
  <el-card shadow="never" class="admin-metric-card">
    <el-statistic :title="title" :value="value" :precision="precision">
      <template v-if="prefix" #prefix>{{ prefix }}</template>
    </el-statistic>
  </el-card>
</template>

<script setup lang="ts">
defineProps<{
  title: string
  value: number | string
  precision?: number
  prefix?: string
}>()
</script>

<style scoped>
.admin-metric-card :deep(.el-card__body) {
  padding: 10px 16px;
  display: flex;
  align-items: center;
}

.admin-metric-card :deep(.el-statistic__head) {
  margin-bottom: 4px;
  font-size: 13px;
}

.admin-metric-card :deep(.el-statistic__content),
.admin-metric-card :deep(.el-statistic__number),
.admin-metric-card :deep(.el-statistic__prefix) {
  font-size: 22px;
  font-weight: 700;
  line-height: 1.2;
}
</style>
