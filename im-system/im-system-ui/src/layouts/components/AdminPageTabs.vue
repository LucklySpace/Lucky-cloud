<template>
  <div class="admin-tabs-bar" @click="emit('hide-context-menu')">
    <el-tabs
      :model-value="activeTabKey"
      class="admin-page-tabs"
      @tab-change="(name) => emit('tab-change', name)"
      @tab-remove="(name) => emit('tab-remove', name)"
    >
      <el-tab-pane
        v-for="item in visitedTabs"
        :key="item.key"
        :name="item.key"
        :closable="visitedTabs.length > 1"
      >
        <template #label>
          <span class="admin-page-tabs__label" @contextmenu.prevent.stop="emit('show-context-menu', $event, item)">
            {{ tabLabel(item) }}
          </span>
        </template>
      </el-tab-pane>
    </el-tabs>
    <Teleport to="body">
      <ul
        v-if="contextMenu.visible"
        class="admin-tab-context-menu"
        :style="{ left: `${contextMenu.left}px`, top: `${contextMenu.top}px` }"
        @click.stop
      >
        <li @click="emit('context-command', 'reload')">{{ t('common.refresh') }}</li>
        <li :class="{ 'is-disabled': visitedTabs.length <= 1 }" @click="emit('context-command', 'closeCurrent')">
          {{ t('common.close') }}
        </li>
        <li :class="{ 'is-disabled': visitedTabs.length <= 1 }" @click="emit('context-command', 'closeOthers')">
          {{ t('common.closeOthers') }}
        </li>
        <li :class="{ 'is-disabled': !contextHasLeftTabs }" @click="emit('context-command', 'closeLeft')">
          {{ t('common.closeLeft') }}
        </li>
        <li :class="{ 'is-disabled': !contextHasRightTabs }" @click="emit('context-command', 'closeRight')">
          {{ t('common.closeRight') }}
        </li>
        <li :class="{ 'is-disabled': visitedTabs.length <= 1 }" @click="emit('context-command', 'closeAll')">
          {{ t('common.closeAll') }}
        </li>
      </ul>
    </Teleport>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n'
import type { VisitedTab } from '@/layouts/types'

defineProps<{
  visitedTabs: VisitedTab[]
  activeTabKey: string
  contextMenu: {
    visible: boolean
    left: number
    top: number
    tabFullPath: string
  }
  contextHasLeftTabs: boolean
  contextHasRightTabs: boolean
  tabLabel: (item: VisitedTab) => string
}>()

const emit = defineEmits<{
  'tab-change': [name: string | number]
  'tab-remove': [name: string | number]
  'show-context-menu': [event: MouseEvent, item: VisitedTab]
  'hide-context-menu': []
  'context-command': [command: string]
}>()

const { t } = useI18n()
</script>

<style lang="scss" scoped>
.admin-tabs-bar {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  gap: 8px;
  height: 42px;
  min-width: 0;
  margin-bottom: -1px;
  padding: 0 16px;
  border: 1px solid var(--app-border-light);
  border-bottom: none;
  border-radius: var(--app-radius-lg) var(--app-radius-lg) 0 0;
  background: var(--app-panel-bg);
}

.admin-page-tabs {
  flex: 1;
  height: 42px;
  min-width: 0;
  --el-tabs-header-height: 42px;
}

.admin-page-tabs :deep(.el-tabs__header) {
  height: 42px;
  margin: 0;
  border-bottom: none;
}

.admin-page-tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.admin-page-tabs :deep(.el-tabs__nav) {
  border: none;
}

.admin-page-tabs :deep(.el-tabs__active-bar) {
  transition:
    transform 0.28s cubic-bezier(0.4, 0, 0.2, 1),
    width 0.28s cubic-bezier(0.4, 0, 0.2, 1);
}

.admin-page-tabs :deep(.el-tabs__item) {
  position: relative;
  height: 42px;
  max-width: 188px;
  margin-right: 6px;
  padding: 0 14px;
  border: none;
  border-radius: 0;
  background: transparent;
  color: var(--app-text-secondary);
  font-size: 13px;
  font-weight: 500;
  line-height: 42px;
  box-shadow: none;
  transition: color 0.15s ease, background-color 0.15s ease;
}

.admin-page-tabs :deep(.el-tabs__item:first-child) {
  border-left: none;
}

.admin-page-tabs :deep(.el-tabs__item:hover) {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.admin-page-tabs :deep(.el-tabs__item.is-active) {
  background: transparent;
  color: var(--app-primary);
  font-weight: 600;
}

.admin-page-tabs :deep(.el-tabs__item .is-icon-close) {
  width: 13px;
  height: 13px;
  margin-left: 5px;
  color: currentColor;
  opacity: 0.42;
}

.admin-page-tabs :deep(.el-tabs__item .is-icon-close:hover) {
  background: transparent;
  opacity: 1;
}

.admin-page-tabs__label {
  display: inline-block;
  max-width: 142px;
  overflow: hidden;
  text-overflow: ellipsis;
  vertical-align: top;
  white-space: nowrap;
}

.admin-tab-context-menu {
  position: fixed;
  z-index: 3000;
  min-width: 132px;
  margin: 0;
  padding: 6px;
  border: 1px solid var(--app-border-light);
  border-radius: 6px;
  background: var(--app-panel-bg);
  box-shadow: var(--app-shadow);
  color: var(--app-text);
  font-size: 13px;
  list-style: none;
}

.admin-tab-context-menu li {
  height: 30px;
  padding: 0 10px;
  border-radius: 4px;
  line-height: 30px;
  cursor: pointer;
  user-select: none;
}

.admin-tab-context-menu li:hover {
  background: var(--app-primary-soft);
  color: var(--app-primary);
}

.admin-tab-context-menu li.is-disabled {
  color: var(--app-text-tertiary);
  cursor: not-allowed;
}

.admin-tab-context-menu li.is-disabled:hover {
  background: transparent;
  color: var(--app-text-tertiary);
}

@media (prefers-reduced-motion: reduce) {
  .admin-page-tabs :deep(.el-tabs__active-bar) {
    transition: none;
  }
}

@media (max-width: 768px) {
  .admin-tabs-bar {
    height: 38px;
    padding: 0 8px;
    border-right: 0;
    border-left: 0;
    border-radius: 0;
  }

  .admin-page-tabs,
  .admin-page-tabs :deep(.el-tabs__header),
  .admin-page-tabs :deep(.el-tabs__item) {
    height: 38px;
    line-height: 38px;
    --el-tabs-header-height: 38px;
  }

  .admin-page-tabs :deep(.el-tabs__item) {
    max-width: 132px;
    margin-right: 2px;
    padding: 0 10px;
    font-size: 12px;
  }

  .admin-page-tabs__label { max-width: 96px; }
}
</style>
