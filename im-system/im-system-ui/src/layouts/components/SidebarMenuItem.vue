<template>
  <el-sub-menu v-if="node.children && node.children.length" :index="node.id">
    <template #title>
      <el-icon><component :is="resolveIcon(node.icon)" /></el-icon>
      <span>{{ title }}</span>
    </template>
    <SidebarMenuItem
      v-for="child in node.children"
      :key="child.id"
      :node="child"
      @navigate="(target) => emit('navigate', target)"
    />
  </el-sub-menu>
  <el-menu-item v-else :index="node.routeName || node.id" @click="emit('navigate', node)">
    <el-icon v-if="node.icon"><component :is="resolveIcon(node.icon)" /></el-icon>
    <template #title>{{ title }}</template>
  </el-menu-item>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'
import type { SidebarMenuNode } from '@/router/dynamic-routes'
import { resolveMenuIcon } from '@/utils/menu-icons'

defineOptions({ name: 'SidebarMenuItem' })

const props = defineProps<{ node: SidebarMenuNode }>()
const emit = defineEmits<{ navigate: [node: SidebarMenuNode] }>()

const { t, te } = useI18n()

const title = computed(() =>
  props.node.titleKey && te(props.node.titleKey) ? t(props.node.titleKey) : props.node.title
)

function resolveIcon(name?: string) {
  return resolveMenuIcon(name) as never
}
</script>
