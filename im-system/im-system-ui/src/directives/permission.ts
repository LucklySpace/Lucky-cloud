import type { App, Directive, DirectiveBinding } from 'vue'
import { watch } from 'vue'
import { useAuthStore } from '@/stores/auth'

export type PermissionBinding = string | string[]

type PermissionElement = HTMLElement & {
  __permissionHidden?: boolean
  __permissionComment?: Comment
  __permissionStopWatch?: () => void
}

function resolveAllowed(binding: DirectiveBinding<PermissionBinding | undefined>): boolean {
  const value = binding.value
  if (!value) {
    return true
  }
  const authStore = useAuthStore()
  const codes = Array.isArray(value) ? value : [value]
  if (binding.modifiers.all) {
    return codes.every((code) => authStore.hasPermission(code))
  }
  return codes.some((code) => authStore.hasPermission(code))
}

function hideElement(el: PermissionElement) {
  if (el.__permissionHidden) {
    return
  }
  const parent = el.parentNode
  if (!parent) {
    return
  }
  const comment = document.createComment('v-permission')
  parent.replaceChild(comment, el)
  el.__permissionComment = comment
  el.__permissionHidden = true
}

function showElement(el: PermissionElement) {
  if (!el.__permissionHidden) {
    return
  }
  const comment = el.__permissionComment
  if (!comment?.parentNode) {
    el.__permissionHidden = false
    el.__permissionComment = undefined
    return
  }
  comment.parentNode.replaceChild(el, comment)
  el.__permissionHidden = false
  el.__permissionComment = undefined
}

function applyPermission(el: PermissionElement, binding: DirectiveBinding<PermissionBinding | undefined>) {
  if (resolveAllowed(binding)) {
    showElement(el)
  } else {
    hideElement(el)
  }
}

const permissionDirective: Directive<PermissionElement, PermissionBinding | undefined> = {
  mounted(el, binding) {
    applyPermission(el, binding)
    const authStore = useAuthStore()
    el.__permissionStopWatch = watch(
      () => [authStore.profile.permissions, authStore.token] as const,
      () => applyPermission(el, binding),
      { deep: true }
    )
  },
  updated(el, binding) {
    applyPermission(el, binding)
  },
  unmounted(el) {
    el.__permissionStopWatch?.()
    el.__permissionStopWatch = undefined
    if (el.__permissionHidden && el.__permissionComment?.parentNode) {
      el.__permissionComment.parentNode.removeChild(el.__permissionComment)
    }
    el.__permissionHidden = undefined
    el.__permissionComment = undefined
  }
}

export function registerPermissionDirective(app: App) {
  app.directive('permission', permissionDirective)
}
