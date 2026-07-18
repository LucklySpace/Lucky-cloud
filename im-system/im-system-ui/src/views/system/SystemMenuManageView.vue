<template>
  <div class="admin-page">
    <PageHeader title="系统菜单" description="维护侧栏分组、菜单路由和权限点。" />
    <AdminTableSection>
      <AdminListToolbar>
        <el-button type="primary" :icon="Plus" @click="openCreate()">新增菜单</el-button>
      </AdminListToolbar>
      <AdminTablePanel :data="menus" v-loading="loading" stripe row-key="id" :tree-props="{ children: 'children' }">
      <el-table-column prop="name" label="名称" min-width="180" />
      <el-table-column prop="code" label="编码" min-width="180" />
      <el-table-column prop="menuType" label="类型" width="110">
        <template #default="{ row }"><el-tag size="small" :type="row.menuType === 'GROUP' ? 'info' : row.menuType === 'BUTTON' ? 'warning' : 'primary'">{{ row.menuType }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="routePath" label="路由" min-width="200" />
      <el-table-column prop="permission" label="权限点" min-width="160" />
      <el-table-column prop="sortOrder" label="排序" width="90" />
      <el-table-column prop="status" label="状态" width="90"><template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag></template></el-table-column>
      <el-table-column fixed="right" label="操作" width="210" :show-overflow-tooltip="false"><template #default="{ row }"><el-button v-if="canAddChild(row)" link type="primary" @click="openCreate(row)">新增子级</el-button><el-button link type="primary" @click="openEdit(row)">编辑</el-button><el-button link type="danger" @click="removeMenu(row)">删除</el-button></template></el-table-column>
    </AdminTablePanel>
    </AdminTableSection>
    <AdminFormDialog v-model="visible" :title="form.id ? '编辑菜单' : '新增菜单'" size="md" :loading="saving" @confirm="saveMenu">
      <el-form :model="form" label-position="top">
        <el-form-item label="父级">
          <el-select v-model="form.parentId" clearable filterable :disabled="form.menuType === 'GROUP'" :placeholder="parentPlaceholder">
            <el-option v-for="item in parentOptions" :key="item.id" :label="item.name" :value="item.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="类型"><el-select v-model="form.menuType"><el-option label="分组" value="GROUP" /><el-option label="菜单" value="MENU" /><el-option label="按钮" value="BUTTON" /></el-select></el-form-item>
        <el-form-item label="编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="路由"><el-input v-model="form.routePath" /></el-form-item>
        <el-form-item label="权限点"><el-input v-model="form.permission" /></el-form-item>
        <el-form-item label="图标"><el-input v-model="form.icon" /></el-form-item>
        <el-form-item label="分组"><el-input v-model="form.groupCode" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sortOrder" :min="0" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
    </AdminFormDialog>
  </div>
</template>
<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { menuApi, type MenuTreeNode, type MenuVO } from '@/api'
const menus = ref<MenuTreeNode[]>([])
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const form = reactive({ id: undefined as number | undefined, parentId: undefined as number | undefined, code: '', name: '', menuType: 'MENU', permission: '', routePath: '', icon: '', groupCode: '', scope: 'system', sortOrder: 0, status: 1 })
const flatMenus = computed(() => flatten(menus.value))
const parentOptions = computed(() => flatMenus.value.filter((item) => item.menuType === 'GROUP' && item.id !== form.id && !isDescendantOf(item.id, form.id)))
const parentPlaceholder = computed(() => form.menuType === 'GROUP' ? '分组为顶级节点' : '请选择父级分组')
function flatten(nodes: MenuTreeNode[]): MenuTreeNode[] { return nodes.flatMap((node) => [node, ...flatten(node.children || [])]) }
function findNode(nodes: MenuTreeNode[], id?: number): MenuTreeNode | undefined {
  if (!id) return undefined
  for (const node of nodes) {
    if (node.id === id) return node
    const found = findNode(node.children || [], id)
    if (found) return found
  }
  return undefined
}
function isDescendantOf(candidateId: number, ancestorId?: number): boolean {
  const ancestor = findNode(menus.value, ancestorId)
  return Boolean(ancestor && findNode(ancestor.children || [], candidateId))
}
function canAddChild(row: MenuVO) { return row.menuType === 'GROUP' }
async function loadData() { loading.value = true; try { menus.value = await menuApi.tree() } finally { loading.value = false } }
function openCreate(parent?: MenuVO) {
  if (parent && !canAddChild(parent)) {
    ElMessage.warning('只有分组可以新增子级')
    return
  }
  Object.assign(form, { id: undefined, parentId: parent?.id, code: '', name: '', menuType: parent ? 'MENU' : 'GROUP', permission: '', routePath: '', icon: '', groupCode: parent?.groupCode || parent?.code || '', scope: 'system', sortOrder: 0, status: 1 }); visible.value = true
}
function openEdit(row: MenuVO) { Object.assign(form, { id: row.id, parentId: row.parentId, code: row.code, name: row.name, menuType: row.menuType, permission: row.permission || '', routePath: row.routePath || '', icon: row.icon || '', groupCode: row.groupCode || '', scope: row.scope || 'system', sortOrder: row.sortOrder || 0, status: row.status ?? 1 }); visible.value = true }
function validateMenuForm() {
  if (form.menuType === 'GROUP') {
    form.parentId = undefined
    return true
  }
  const parent = parentOptions.value.find((item) => item.id === form.parentId)
  if (!parent) {
    ElMessage.warning(form.menuType === 'MENU' ? '菜单的父级必须是分组' : '父级必须是分组')
    return false
  }
  return true
}
async function saveMenu() { if (!validateMenuForm()) return; saving.value = true; try { if (form.id) await menuApi.update(form); else await menuApi.create(form as typeof form & { code: string; name: string }); ElMessage.success('保存成功'); visible.value = false; await loadData() } finally { saving.value = false } }
async function removeMenu(row: MenuVO) { await ElMessageBox.confirm(`确认删除菜单 ${row.name}？`, '删除菜单', { type: 'warning' }); await menuApi.remove(row.id); ElMessage.success('删除成功'); await loadData() }
watch(() => form.menuType, (type) => {
  if (type === 'GROUP') {
    form.parentId = undefined
    return
  }
  const parent = parentOptions.value.find((item) => item.id === form.parentId)
  if (!parent) form.parentId = undefined
})
onMounted(loadData)
</script>
