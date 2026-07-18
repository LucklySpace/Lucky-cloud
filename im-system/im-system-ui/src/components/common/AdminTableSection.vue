<template>
  <div
    class="admin-table-section"
    :class="{
      'admin-table-section--fill': fill,
      'admin-table-section--compact': compact,
      'admin-table-section--plain': plain
    }"
  >
    <header v-if="$slots.header || $slots.actions || title || description" class="admin-table-section__header">
      <slot name="header">
        <div class="admin-table-section__title-block">
          <h3 v-if="title" class="admin-table-section__title">{{ title }}</h3>
          <p v-if="description" class="admin-table-section__description">{{ description }}</p>
        </div>
      </slot>
      <div v-if="$slots.actions" class="admin-table-section__actions">
        <slot name="actions" />
      </div>
    </header>
    <div v-if="$slots.toolbar" class="admin-table-section__toolbar">
      <slot name="toolbar" />
    </div>
    <slot />
    <footer v-if="$slots.footer" class="admin-table-section__footer">
      <slot name="footer" />
    </footer>
  </div>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    /** 占满列表页剩余高度，表格区域内部滚动 */
    fill?: boolean
    /** 标准表格卡片标题 */
    title?: string
    /** 标准表格卡片说明 */
    description?: string
    /** 紧凑密度，适合弹窗或分栏区域 */
    compact?: boolean
    /** 去掉边框和背景，适合嵌套在其它卡片中 */
    plain?: boolean
  }>(),
  {
    fill: true,
    title: '',
    description: '',
    compact: false,
    plain: false
  }
)
</script>

<style scoped>
.admin-table-section {
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
  min-width: 0;
}

.admin-table-section--fill {
  flex: 1 1 0;
  min-height: 0;
  overflow: hidden;
}

.admin-table-section__header {
  display: flex;
  flex-shrink: 0;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 14px;
}

.admin-table-section__title-block {
  min-width: 0;
}

.admin-table-section__title {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.4;
}

.admin-table-section__description {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.5;
}

.admin-table-section__actions,
.admin-table-section__toolbar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  min-width: 0;
}

.admin-table-section__toolbar {
  justify-content: space-between;
  margin-bottom: 12px;
}

.admin-table-section__footer {
  flex-shrink: 0;
}

.admin-table-section--compact {
  padding: 12px;
}

.admin-table-section--compact .admin-table-section__header {
  margin-bottom: 10px;
}

.admin-table-section--plain {
  padding: 0;
  border: none;
  background: transparent;
  box-shadow: none;
}

@media (max-width: 768px) {
  .admin-table-section__header,
  .admin-table-section__toolbar {
    align-items: stretch;
    flex-direction: column;
  }

  .admin-table-section__actions,
  .admin-table-section__toolbar {
    justify-content: flex-start;
  }
}
</style>
