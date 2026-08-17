<template>
  <header class="admin-header">
    <div class="admin-header__left">
      <el-button class="admin-header__toggle" text aria-label="切换导航" @click="emit('toggle-navigation')">
        <el-icon :size="18">
          <component :is="appStore.sidebarCollapsed ? Expand : Fold" />
        </el-icon>
      </el-button>
      <el-breadcrumb separator="/">
        <el-breadcrumb-item :to="{ name: DASHBOARD_ROUTE_NAME }">{{ t('app.home') }}</el-breadcrumb-item>
        <el-breadcrumb-item v-if="activeGroupTitle">{{ activeGroupTitle }}</el-breadcrumb-item>
        <el-breadcrumb-item v-if="activeRouteTitle">{{ activeRouteTitle }}</el-breadcrumb-item>
      </el-breadcrumb>
    </div>

    <div class="admin-header__right">
      <el-dropdown trigger="click" popper-class="admin-header-locale-popper" @command="changeLocale">
        <span class="admin-header__icon-trigger">
          <el-tooltip :content="currentLocaleLabel" placement="bottom">
            <el-button class="admin-header__icon-btn" text :aria-label="currentLocaleLabel">
              <span class="admin-header__lang-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <circle cx="12" cy="12" r="9" />
                  <path d="M3 12h18" />
                  <path d="M12 3c2.5 2.8 4 5.9 4 9s-1.5 6.2-4 9c-2.5-2.8-4-5.9-4-9s1.5-6.2 4-9z" />
                </svg>
              </span>
            </el-button>
          </el-tooltip>
        </span>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item
              v-for="item in LOCALE_OPTIONS"
              :key="item.value"
              :command="item.value"
              :class="{ 'is-active': appStore.locale === item.value }"
            >
              {{ t(item.labelKey) }}
            </el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
      <el-tooltip
        :content="appStore.themeMode === 'light' ? t('app.themeLight') : t('app.themeDark')"
        placement="bottom"
      >
        <el-button class="admin-header__icon-btn admin-header__theme-btn" text @click="toggleTheme">
          <el-icon :size="18" class="admin-header__theme-icon">
            <transition name="theme-icon" mode="out-in">
              <component :is="appStore.themeMode === 'light' ? Moon : Sunny" :key="appStore.themeMode" />
            </transition>
          </el-icon>
        </el-button>
      </el-tooltip>
      <el-dropdown trigger="click" @command="(command: string) => emit('user-command', command)">
        <div class="admin-header__user">
          <el-avatar :size="28" class="admin-header__avatar">{{ avatarText }}</el-avatar>
          <span class="admin-header__nickname">{{ authStore.profile.nickname }}</span>
          <el-icon class="el-icon--right"><ArrowDown /></el-icon>
        </div>
        <template #dropdown>
          <el-dropdown-menu>
            <el-dropdown-item command="change-password">{{ t('layout.changePassword') }}</el-dropdown-item>
            <el-dropdown-item divided command="logout">{{ t('page.login.logout') }}</el-dropdown-item>
          </el-dropdown-menu>
        </template>
      </el-dropdown>
    </div>
  </header>
</template>

<script setup lang="ts">
import { ArrowDown, Expand, Fold, Moon, Sunny } from '@element-plus/icons-vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import { useRoute } from 'vue-router'
import { LOCALE_OPTIONS, type AppLocale } from '@/config/app'
import { DASHBOARD_ROUTE_NAME } from '@/router/routes'
import { useAppStore } from '@/stores/app'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'
import { translateTitle } from '@/utils/i18n-title'

const emit = defineEmits<{
  'toggle-navigation': []
  'user-command': [command: string]
}>()

const { t } = useI18n()
const route = useRoute()
const appStore = useAppStore()
const authStore = useAuthStore()
const routeStore = useRouteStore()

const activeGroupTitle = computed(() => {
  const current = routeStore.findVisibleMenuByName(route.name)
  const group = routeStore.menuGroups.find((g) => g.id === current?.meta?.group)
  if (!group) return ''
  return translateTitle(t, group.titleKey, group.title || '')
})

const activeRouteTitle = computed(() => {
  return translateTitle(
    t,
    typeof route.meta.titleKey === 'string' ? route.meta.titleKey : undefined,
    typeof route.meta.title === 'string' ? route.meta.title : ''
  )
})

const avatarText = computed(() => {
  const name = authStore.profile.nickname || t('layout.defaultUser')
  return name.slice(0, 1).toUpperCase()
})

const currentLocaleLabel = computed(() => {
  const option = LOCALE_OPTIONS.find((item) => item.value === appStore.locale)
  return option ? t(option.labelKey) : appStore.locale
})

function changeLocale(locale: AppLocale) {
  appStore.setLocale(locale)
}

function toggleTheme(event: MouseEvent) {
  appStore.setThemeMode(appStore.themeMode === 'light' ? 'dark' : 'light', event)
}
</script>

<style lang="scss" scoped>
.admin-header {
  display: flex;
  flex-shrink: 0;
  align-items: center;
  justify-content: space-between;
  height: var(--app-header-height);
  padding: 0 20px;
  background: var(--app-panel-bg);
  border-bottom: 1px solid var(--app-border);
}

.admin-header__left,
.admin-header__right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.admin-header__icon-trigger {
  display: inline-flex;
}

.admin-header__lang-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  color: var(--app-text-secondary);
}

.admin-header__toggle,
.admin-header__icon-btn {
  width: 32px;
  height: 32px;
  padding: 0;
  border-radius: 999px;
}

.admin-header__icon-btn:hover .admin-header__lang-icon {
  color: var(--app-primary);
}

.admin-header__theme-btn {
  overflow: hidden;
}

.admin-header__theme-icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.admin-header__theme-icon :deep(.theme-icon-enter-active),
.admin-header__theme-icon :deep(.theme-icon-leave-active) {
  transition: opacity 0.22s ease, transform 0.38s cubic-bezier(0.4, 0, 0.2, 1);
}

.admin-header__theme-icon :deep(.theme-icon-enter-from) {
  opacity: 0;
  transform: rotate(-120deg) scale(0.55);
}

.admin-header__theme-icon :deep(.theme-icon-leave-to) {
  opacity: 0;
  transform: rotate(120deg) scale(0.55);
}

.admin-header__user {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 4px;
  padding-left: 12px;
  border-left: 1px solid var(--app-border-light);
}

.admin-header__avatar {
  background: var(--app-primary);
  color: #fff;
  font-size: 13px;
}

.admin-header__nickname {
  max-width: 120px;
  overflow: hidden;
  color: var(--app-text);
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

:deep(.el-breadcrumb__inner) {
  font-weight: normal;
  color: var(--app-text-secondary);
}

:deep(.el-breadcrumb__item:last-child .el-breadcrumb__inner) {
  color: var(--app-text);
  font-weight: 500;
}

@media (max-width: 768px) {
  .admin-header {
    height: 48px;
    padding: 0 10px;
  }

  .admin-header__left { min-width: 0; }
  .admin-header__left :deep(.el-breadcrumb__item:not(:last-child)) { display: none; }
  .admin-header__left :deep(.el-breadcrumb__inner) {
    display: block;
    max-width: 132px;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }

  .admin-header__right { gap: 2px; }
  .admin-header__nickname { display: none; }
  .admin-header__user {
    gap: 2px;
    margin-left: 2px;
    padding-left: 8px;
  }
}
</style>

<style lang="scss">
.admin-header-locale-popper.el-popper {
  border: 1px solid var(--app-border-light);
  border-radius: 10px;
  box-shadow: 0 8px 24px rgba(15, 23, 42, 0.08);
}

.admin-header-locale-popper .el-dropdown-menu {
  padding: 6px;
}

.admin-header-locale-popper .el-dropdown-menu__item {
  min-width: 112px;
  border-radius: 6px;
  font-size: 14px;
  line-height: 1.4;
}

.admin-header-locale-popper .el-dropdown-menu__item.is-active {
  color: var(--app-primary);
  font-weight: 600;
  background: var(--app-primary-soft);
}

.admin-header-locale-popper .el-dropdown-menu__item:not(.is-disabled):hover {
  color: var(--app-text);
  background: var(--app-bg);
}
</style>
