<template>
  <div class="admin-page">
    <PageHeader title="系统角色" description="角色编码、权限点与菜单权限树。" />
    <AdminTableSection>
      <AdminQueryBar>
        <el-col :xs="24" :sm="12" :md="8" :lg="7"><el-input v-model="query.keyword" clearable placeholder="角色编码 / 名称" @keyup.enter="loadData" /></el-col>
        <el-col :xs="24" :lg="6" class="admin-query-actions"><el-button type="primary" :icon="Search" @click="loadData">查询</el-button><el-button :icon="RefreshLeft" @click="reset">重置</el-button></el-col>
      </AdminQueryBar>
      <AdminListToolbar>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增角色</el-button>
      </AdminListToolbar>
      <AdminTablePanel :data="records" v-loading="loading" stripe>
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column prop="code" label="编码" min-width="160" />
      <el-table-column prop="name" label="名称" min-width="160" />
      <el-table-column prop="builtIn" label="内置" width="100"><template #default="{ row }"><el-tag :type="row.builtIn === 1 ? 'warning' : 'info'">{{ row.builtIn === 1 ? '是' : '否' }}</el-tag></template></el-table-column>
      <el-table-column prop="createdAt" label="创建时间" min-width="180" />
      <el-table-column fixed="right" label="操作" width="170" :show-overflow-tooltip="false"><template #default="{ row }"><el-button link type="primary" @click="openEdit(row)">编辑</el-button><el-button link type="danger" @click="removeRole(row)">删除</el-button></template></el-table-column>
    </AdminTablePanel>
    <AdminTablePagination :page-num="page.pageNum" :page-size="page.pageSize" :total="page.total" @page-change="changePage" @size-change="changeSize" />
    </AdminTableSection>
    <AdminFormDialog v-model="visible" :title="form.id ? '编辑角色' : '新增角色'" size="xl" :loading="saving" @confirm="saveRole">
      <el-form :model="form" label-position="top">
        <el-form-item label="编码"><el-input v-model="form.code" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.name" /></el-form-item>
        <el-form-item label="内置"><el-switch v-model="form.builtIn" :active-value="1" :inactive-value="0" /></el-form-item>
        <el-form-item label="权限树"><PermissionTreePicker v-model="form.permissions" :nodes="menus" /></el-form-item>
      </el-form>
    </AdminFormDialog>
  </div>
</template>
<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, RefreshLeft, Search } from '@element-plus/icons-vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import PermissionTreePicker from '@/components/system/PermissionTreePicker.vue'
import { menuApi, roleApi, type MenuTreeNode, type RoleVO } from '@/api'
import { normalizePageQuery, normalizePageResult } from '@/utils/pagination'
const query = reactive({ keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const records = ref<RoleVO[]>([])
const menus = ref<MenuTreeNode[]>([])
const loading = ref(false)
const saving = ref(false)
const visible = ref(false)
const form = reactive({ id: undefined as number | undefined, code: '', name: '', permissions: [] as string[], builtIn: 0 })
function permissionsOf(role: RoleVO) { return Array.isArray(role.permissions) ? role.permissions : JSON.parse(String(role.permissions || '[]')) as string[] }
async function loadData() { loading.value = true; try { const result = await roleApi.page({ pageNum: page.pageNum, pageSize: page.pageSize, keyword: query.keyword }); const normalized = normalizePageResult(result, page); records.value = normalized.records; page.total = normalized.total } finally { loading.value = false } }
function reset() { query.keyword = ''; page.pageNum = 1; void loadData() }
async function ensureMenus() { if (!menus.value.length) menus.value = await menuApi.tree() }
async function openCreate() { await ensureMenus(); Object.assign(form, { id: undefined, code: '', name: '', permissions: [], builtIn: 0 }); visible.value = true }
async function openEdit(row: RoleVO) { await ensureMenus(); Object.assign(form, { id: row.id, code: row.code, name: row.name, permissions: permissionsOf(row), builtIn: row.builtIn || 0 }); visible.value = true }
async function saveRole() { saving.value = true; try { if (form.id) await roleApi.update(form); else await roleApi.create(form as typeof form & { code: string }); ElMessage.success('保存成功'); visible.value = false; await loadData() } finally { saving.value = false } }
async function removeRole(row: RoleVO) { await ElMessageBox.confirm(`确认删除角色 ${row.name}？`, '删除角色', { type: 'warning' }); await roleApi.remove(row.id); ElMessage.success('删除成功'); await loadData() }
function changePage(value: number) { page.pageNum = value; void loadData() }
function changeSize(value: number) { const next = normalizePageQuery(1, value); page.pageNum = next.pageNum; page.pageSize = next.pageSize; void loadData() }
onMounted(loadData)
</script>
