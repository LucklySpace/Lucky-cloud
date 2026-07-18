<template>
  <div class="admin-list-toolbar">
    <div v-if="$slots.meta" class="admin-list-toolbar__meta">
      <slot name="meta" />
    </div>
    <div class="admin-list-toolbar__actions">
      <slot />
    </div>
  </div>
</template>

<style scoped>
.admin-list-toolbar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  min-width: 0;
  margin-bottom: 12px;
}

.admin-list-toolbar__meta {
  min-width: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}

.admin-list-toolbar__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-left: auto;
  min-width: 0;
}

.admin-list-toolbar__actions :deep(.el-button) {
  min-height: 32px;
  min-width: 72px;
  padding-right: 15px;
  padding-left: 15px;
  font-size: 14px;
  font-weight: 600;
}

@media (max-width: 768px) {
  .admin-list-toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .admin-list-toolbar__actions {
    justify-content: flex-start;
  }
}
</style>
