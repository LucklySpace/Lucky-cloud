<template>
  <div class="admin-layout">
    <AdminSidebar :mobile-open="mobileNavigationOpen" @navigate="closeMobileNavigation" />
    <button
      v-if="mobileNavigationOpen"
      type="button"
      class="admin-navigation-mask"
      aria-label="关闭导航"
      @click="closeMobileNavigation"
    />

    <div class="admin-main">
      <AdminHeader @toggle-navigation="toggleNavigation" @user-command="onUserCommand" />

      <main class="admin-content" :class="{ 'admin-content--with-tabs': showTabsBar }">
        <AdminPageTabs
          v-if="showTabsBar"
          :visited-tabs="visitedTabs"
          :active-tab-key="activeTabKey"
          :context-menu="tabContextMenu"
          :context-has-left-tabs="contextHasLeftTabs"
          :context-has-right-tabs="contextHasRightTabs"
          :tab-label="tabLabel"
          @tab-change="onVisitedTabChange"
          @tab-remove="closeVisitedTab"
          @show-context-menu="showTabContextMenu"
          @hide-context-menu="hideTabContextMenu"
          @context-command="runTabContextCommand"
        />

        <AdminPageViewport
          :router-view-alive="routerViewAlive"
          :page-switch-class="pageSwitchClass"
          :with-tabs="showTabsBar"
          :page-transition-key="pageTransitionKey"
        />
      </main>
    </div>

    <ChangePasswordDialog ref="changePasswordDialogRef" v-model:visible="changePasswordVisible" />
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useRouter } from 'vue-router'
import { appConfig } from '@/config/app'
import AdminHeader from '@/layouts/components/AdminHeader.vue'
import AdminPageTabs from '@/layouts/components/AdminPageTabs.vue'
import AdminPageViewport from '@/layouts/components/AdminPageViewport.vue'
import AdminSidebar from '@/layouts/components/AdminSidebar.vue'
import ChangePasswordDialog from '@/layouts/components/ChangePasswordDialog.vue'
import { usePageSwitchAnim } from '@/composables/usePageSwitchAnim'
import { useVisitedTabs } from '@/composables/useVisitedTabs'
import { useAppStore } from '@/stores/app'
import { useAuthStore } from '@/stores/auth'
import { useRouteStore } from '@/stores/route'

const router = useRouter()
const route = useRoute()
const appStore = useAppStore()
const authStore = useAuthStore()
const routeStore = useRouteStore()

const {
  visitedTabs,
  routerViewAlive,
  tabContextMenu,
  activeTabKey,
  contextHasLeftTabs,
  contextHasRightTabs,
  showTabsBar,
  pageTransitionKey,
  tabLabel,
  onVisitedTabChange,
  closeVisitedTab,
  showTabContextMenu,
  hideTabContextMenu,
  runTabContextCommand
} = useVisitedTabs()

const { pageSwitchClass } = usePageSwitchAnim(activeTabKey)

const changePasswordVisible = ref(false)
const changePasswordDialogRef = ref<InstanceType<typeof ChangePasswordDialog>>()
const mobileNavigationOpen = ref(false)
let mobileMediaQuery: MediaQueryList | undefined

onMounted(() => {
  mobileMediaQuery = window.matchMedia('(max-width: 768px)')
  mobileMediaQuery.addEventListener('change', handleMobileMediaChange)
  if (authStore.isAuthenticated && !appConfig.enableMockAuth) {
    void authStore.refreshProfile().catch(() => undefined)
  }
  document.addEventListener('click', hideTabContextMenu)
  document.addEventListener('scroll', hideTabContextMenu, true)
})

onUnmounted(() => {
  mobileMediaQuery?.removeEventListener('change', handleMobileMediaChange)
  document.removeEventListener('click', hideTabContextMenu)
  document.removeEventListener('scroll', hideTabContextMenu, true)
})

watch(() => route.fullPath, () => closeMobileNavigation())

function toggleNavigation() {
  if (mobileMediaQuery?.matches) {
    mobileNavigationOpen.value = !mobileNavigationOpen.value
    return
  }
  appStore.toggleSidebar()
}

function closeMobileNavigation() {
  mobileNavigationOpen.value = false
}

function handleMobileMediaChange(event: MediaQueryListEvent) {
  if (!event.matches) {
    closeMobileNavigation()
  }
}

function onUserCommand(command: string) {
  if (command === 'change-password') {
    changePasswordDialogRef.value?.resetForm()
    changePasswordVisible.value = true
    return
  }
  if (command === 'logout') {
    authStore.logout()
    routeStore.resetMenus(router)
    void router.replace({ name: 'Login' })
  }
}
</script>

<style lang="scss" scoped>
.admin-layout {
  display: flex;
  width: 100%;
  height: 100%;
  overflow: hidden;
}

.admin-navigation-mask { display: none; }

.admin-main {
  display: flex;
  flex: 1;
  flex-direction: column;
  min-width: 0;
  overflow: hidden;
}

.admin-content {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
  padding: var(--app-content-padding);
  overflow: hidden;
  background: var(--app-bg);
}

@media (max-width: 768px) {
  .admin-navigation-mask {
    position: fixed;
    z-index: 1090;
    inset: 0;
    display: block;
    padding: 0;
    border: 0;
    background: rgba(15, 23, 42, 0.42);
    backdrop-filter: blur(1px);
  }

  .admin-content { padding: 0; }
}
</style>
