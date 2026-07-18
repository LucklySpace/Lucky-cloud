import { createRouter, createWebHistory } from 'vue-router'
import { appConfig } from '@/config/app'
import { setupRouterGuards } from './guards'
import { routes } from './routes'

const router = createRouter({
  history: createWebHistory(appConfig.routeBase),
  routes,
  scrollBehavior() {
    return { top: 0 }
  }
})

setupRouterGuards(router)

export default router
