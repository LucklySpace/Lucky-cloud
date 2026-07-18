<template>
  <el-tree
    ref="treeRef"
    class="permission-tree-picker"
    :data="treeData"
    node-key="id"
    show-checkbox
    default-expand-all
    :props="{ label: 'label', children: 'children' }"
    @check="emitCheckedPermissions"
  >
    <template #default="{ data }">
      <span class="permission-tree-picker__node">
        <span>{{ data.label }}</span>
        <el-tag v-if="data.permission" size="small" type="info">{{ data.permission }}</el-tag>
      </span>
    </template>
  </el-tree>
</template>

<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import type { ElTree } from 'element-plus'
import type { MenuTreeNode } from '@/api'

interface PickerNode {
  id: string
  label: string
  permission?: string
  children: PickerNode[]
}

const props = defineProps<{
  modelValue: string[]
  nodes: MenuTreeNode[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: string[]]
}>()

const treeRef = ref<InstanceType<typeof ElTree>>()

const treeData = computed(() => buildPickerTree(props.nodes || []))

function buildPickerTree(nodes: MenuTreeNode[]): PickerNode[] {
  return nodes
    .filter((node) => node.status !== 0)
    .map((node) => ({
      id: String(node.id),
      label: node.name,
      permission: node.permission || undefined,
      children: buildPickerTree(node.children || [])
    }))
    .filter((node) => node.permission || node.children.length > 0)
}

function collectPermissionNodes(nodes: PickerNode[], granted: Set<string>, checkedKeys: string[]) {
  for (const node of nodes) {
    if (node.permission && granted.has(node.permission)) {
      checkedKeys.push(node.id)
    }
    collectPermissionNodes(node.children, granted, checkedKeys)
  }
}

async function syncChecked() {
  await nextTick()
  const granted = new Set(props.modelValue || [])
  const checkedKeys: string[] = []
  collectPermissionNodes(treeData.value, granted, checkedKeys)
  treeRef.value?.setCheckedKeys(checkedKeys, false)
}

function collectCheckedPermissions(nodes: PickerNode[], checkedKeys: Set<string>, permissions: string[]) {
  for (const node of nodes) {
    if (node.permission && checkedKeys.has(node.id)) {
      permissions.push(node.permission)
    }
    collectCheckedPermissions(node.children, checkedKeys, permissions)
  }
}

function emitCheckedPermissions() {
  const checkedKeys = new Set((treeRef.value?.getCheckedKeys(false) || []).map(String))
  const permissions: string[] = []
  collectCheckedPermissions(treeData.value, checkedKeys, permissions)
  emit('update:modelValue', Array.from(new Set(permissions)))
}

watch(() => props.modelValue, () => void syncChecked(), { deep: true, immediate: true })
watch(treeData, () => void syncChecked(), { deep: true })
</script>

<style scoped lang="scss">
.permission-tree-picker {
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 6px;
  padding: 8px;
  max-height: 360px;
  overflow: auto;
}

.permission-tree-picker__node {
  display: inline-flex;
  align-items: center;
  gap: 8px;
}
</style>
