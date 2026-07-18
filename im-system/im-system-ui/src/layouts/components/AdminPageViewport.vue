<template>
  <div class="admin-content__viewport" :class="{ 'admin-content__viewport--with-tabs': withTabs }">
    <RouterView v-if="routerViewAlive" v-slot="{ Component, route: currentRoute }">
      <div class="admin-page-switch-wrap" :class="pageSwitchClass">
        <KeepAlive :max="MAX_VISITED_TABS">
          <component
            :is="Component"
            v-if="Component && currentRoute.meta.keepAlive"
            :key="pageTransitionKey(currentRoute)"
            class="admin-page-view"
          />
        </KeepAlive>
        <component
          :is="Component"
          v-if="Component && !currentRoute.meta.keepAlive"
          :key="pageTransitionKey(currentRoute)"
          class="admin-page-view"
        />
      </div>
    </RouterView>
  </div>
</template>

<script setup lang="ts">
import type { RouteLocationNormalizedLoaded } from 'vue-router'
import { MAX_VISITED_TABS } from '@/layouts/types'

defineProps<{
  routerViewAlive: boolean
  pageSwitchClass: string
  withTabs: boolean
  pageTransitionKey: (route: RouteLocationNormalizedLoaded) => string
}>()
</script>

<style lang="scss" scoped>
.admin-content__viewport {
  display: flex;
  flex: 1;
  flex-direction: column;
  height: auto;
  min-height: 0;
  overflow: hidden;
}

.admin-page-switch-wrap {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

.admin-page-view {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-height: 0;
}

[class*='admin-page-switch-wrap--seq-'].admin-page-switch-wrap--fade-slide {
  animation: admin-page-fade-slide-in 0.28s cubic-bezier(0.4, 0, 0.2, 1);
}

@keyframes admin-page-fade-slide-in {
  from {
    opacity: 0;
    transform: translateX(12px);
  }

  to {
    opacity: 1;
    transform: translateX(0);
  }
}

@media (prefers-reduced-motion: reduce) {
  [class*='admin-page-switch-wrap--seq-'] {
    animation: none !important;
  }
}

.admin-content__viewport--with-tabs :deep(.admin-page > .admin-table-section:first-child),
.admin-content__viewport--with-tabs :deep(.admin-page > .page-card:first-child) {
  border-top-left-radius: 0;
  border-top-right-radius: 0;
}
</style>
