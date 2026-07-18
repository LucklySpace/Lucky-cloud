<template>
  <div
    class="admin-table-query"
    :class="{
      'admin-table-query--collapsed': collapsible && !expanded,
      'admin-table-query--card': card,
      'admin-table-query--compact': compact
    }"
  >
    <div v-if="collapsible" class="admin-table-query__head">
      <span class="admin-table-query__title">{{ title || t('common.filters') }}</span>
      <el-button text class="admin-table-query__toggle" @click="expanded = !expanded">
        {{ expanded ? t('common.collapse') : t('common.expand') }}
        <el-icon class="el-icon--right">
          <ArrowUp v-if="expanded" />
          <ArrowDown v-else />
        </el-icon>
      </el-button>
    </div>
    <el-collapse-transition>
      <el-row v-show="!collapsible || expanded" :gutter="16" align="middle" class="admin-table-query__row">
        <slot />
      </el-row>
    </el-collapse-transition>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ArrowDown, ArrowUp } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'

const props = withDefaults(
  defineProps<{
    collapsible?: boolean
    defaultExpanded?: boolean
    title?: string
    card?: boolean
    compact?: boolean
  }>(),
  {
    collapsible: true,
    defaultExpanded: false,
    title: '',
    card: false,
    compact: false
  }
)

const expanded = ref(props.defaultExpanded)
const { t } = useI18n()

watch(
  () => props.defaultExpanded,
  (value) => {
    expanded.value = value
  }
)
</script>

<style scoped>
.admin-table-query {
  flex-shrink: 0;
  min-width: 0;
  margin-bottom: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid var(--app-border-light);
}

.admin-table-query--card {
  padding: 12px;
  border: 1px solid var(--app-border-light);
  border-radius: var(--app-radius-lg);
  background: var(--app-panel-bg);
}

.admin-table-query__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-height: 22px;
  margin-bottom: 8px;
}

.admin-table-query__title {
  font-size: 12px;
  font-weight: 600;
  color: var(--app-text-secondary);
}

.admin-table-query__toggle {
  min-height: 22px !important;
  padding: 0 2px !important;
  color: var(--el-text-color-secondary);
  font-size: 12px !important;
  font-weight: 500 !important;
}

.admin-table-query__toggle :deep(.el-icon--right) {
  margin-left: 4px;
}

.admin-table-query__row {
  row-gap: 10px;
}

.admin-table-query :deep(.el-input),
.admin-table-query :deep(.el-select),
.admin-table-query :deep(.el-date-editor) {
  width: 100%;
}

.admin-table-query :deep(.el-input__wrapper),
.admin-table-query :deep(.el-select__wrapper) {
  min-height: 32px;
  border-radius: 4px;
  box-shadow: 0 0 0 1px var(--el-border-color) inset;
}

.admin-table-query :deep(.el-button) {
  min-height: 32px;
  padding-right: 15px;
  padding-left: 15px;
  font-size: 14px;
  font-weight: 500;
}

.admin-table-query :deep(.admin-query-actions) {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.admin-table-query--compact {
  margin-bottom: 10px;
  padding-bottom: 10px;
}

.admin-table-query--compact :deep(.el-input__wrapper),
.admin-table-query--compact :deep(.el-select__wrapper) {
  min-height: 30px;
}

.admin-table-query--compact :deep(.el-button) {
  min-height: 30px;
}

.admin-table-query--collapsed {
  margin-bottom: 6px;
  padding-bottom: 4px;
}

.admin-table-query--collapsed .admin-table-query__head {
  margin-bottom: 0;
}

@media (max-width: 768px) {
  .admin-table-query :deep(.admin-query-actions) {
    justify-content: flex-end;
  }
}
</style>
