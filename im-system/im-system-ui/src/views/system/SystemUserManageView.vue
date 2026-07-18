<template>
  <div class="admin-page">
    <PageHeader title="系统用户" description="后台账号、状态和角色授权。" />

    <AdminTableSection>
      <AdminQueryBar>
        <el-col :xs="24" :sm="12" :md="8" :lg="7">
          <el-input v-model="query.keyword" clearable placeholder="用户名 / 邮箱 / 昵称" @keyup.enter="loadData" />
        </el-col>
        <el-col :xs="24" :lg="6" class="admin-query-actions">
          <el-button type="primary" :icon="Search" @click="loadData">查询</el-button>
          <el-button :icon="RefreshLeft" @click="reset">重置</el-button>
        </el-col>
      </AdminQueryBar>

      <AdminListToolbar>
        <el-button type="primary" :icon="Plus" @click="openCreate">新增用户</el-button>
      </AdminListToolbar>

      <AdminTablePanel :data="records" v-loading="loading" stripe>
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column prop="username" label="用户名" min-width="140" />
      <el-table-column prop="email" label="邮箱" min-width="220" />
      <el-table-column prop="nickname" label="昵称" min-width="140" />
      <el-table-column prop="status" label="状态" width="100">
        <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'danger'">{{ row.status === 1 ? '启用' : '禁用' }}</el-tag></template>
      </el-table-column>
      <el-table-column prop="createdAt" label="创建时间" min-width="180" />
      <el-table-column fixed="right" label="操作" width="230">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="primary" @click="openRoles(row)">角色</el-button>
          <el-button link type="danger" @click="removeUser(row)">删除</el-button>
        </template>
      </el-table-column>
    </AdminTablePanel>

      <AdminTablePagination :page-num="page.pageNum" :page-size="page.pageSize" :total="page.total" @page-change="changePage" @size-change="changeSize" />
    </AdminTableSection>

    <AdminFormDialog v-model="formVisible" :title="form.id ? '编辑用户' : '新增用户'" size="md" :loading="saving" @confirm="saveUser">
      <el-form :model="form" label-position="top">
        <el-form-item label="用户名"><el-input v-model="form.username" /></el-form-item>
        <el-form-item label="邮箱"><el-input v-model="form.email" /></el-form-item>
        <el-form-item label="昵称"><el-input v-model="form.nickname" /></el-form-item>
        <el-form-item label="密码"><el-input v-model="form.password" type="password" show-password :placeholder="form.id ? '不修改请留空' : '至少 6 位'" /></el-form-item>
        <el-form-item label="状态"><el-switch v-model="form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="roleVisible" title="分配角色" size="md" :loading="saving" @confirm="saveRoles">
      <el-checkbox-group v-model="roleIds">
        <el-checkbox v-for="role in allRoles" :key="role.id" :label="role.id">{{ role.name }}（{{ role.code }}）</el-checkbox>
      </el-checkbox-group>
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
import { roleApi, userApi, type RoleVO, type UserVO } from '@/api'
import { normalizePageQuery, normalizePageResult } from '@/utils/pagination'

const query = reactive({ keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const records = ref<UserVO[]>([])
const loading = ref(false)
const saving = ref(false)
const formVisible = ref(false)
const roleVisible = ref(false)
const allRoles = ref<RoleVO[]>([])
const roleIds = ref<number[]>([])
const currentUserId = ref<number>()
const form = reactive({ id: undefined as number | undefined, username: '', email: '', nickname: '', password: '', status: 1 })

async function loadData() {
  loading.value = true
  try {
    const result = await userApi.page({ pageNum: page.pageNum, pageSize: page.pageSize, keyword: query.keyword })
    const normalized = normalizePageResult(result, page)
    records.value = normalized.records
    page.total = normalized.total
  } finally {
    loading.value = false
  }
}

function reset() {
  query.keyword = ''
  page.pageNum = 1
  void loadData()
}

function openCreate() {
  Object.assign(form, { id: undefined, username: '', email: '', nickname: '', password: '', status: 1 })
  formVisible.value = true
}

function openEdit(row: UserVO) {
  Object.assign(form, { id: row.id, username: row.username, email: row.email, nickname: row.nickname, password: '', status: row.status })
  formVisible.value = true
}

async function saveUser() {
  saving.value = true
  try {
    const payload = { ...form }
    if (!payload.password) {
      delete payload.password
    }
    if (payload.id) {
      await userApi.update(payload)
    } else {
      await userApi.create(payload)
    }
    ElMessage.success('保存成功')
    formVisible.value = false
    await loadData()
  } finally {
    saving.value = false
  }
}

async function openRoles(row: UserVO) {
  currentUserId.value = row.id
  const [rolesPage, detail] = await Promise.all([
    roleApi.page({ pageNum: 1, pageSize: 200 }),
    userApi.detail(row.id)
  ])
  allRoles.value = normalizePageResult(rolesPage, { pageNum: 1, pageSize: 200 }).records
  roleIds.value = detail.roles.map((role) => role.id)
  roleVisible.value = true
}

async function saveRoles() {
  if (!currentUserId.value) return
  saving.value = true
  try {
    await userApi.assignRoles({ userId: currentUserId.value, roleIds: roleIds.value })
    ElMessage.success('授权成功')
    roleVisible.value = false
  } finally {
    saving.value = false
  }
}

async function removeUser(row: UserVO) {
  await ElMessageBox.confirm(`确认删除用户 ${row.username}？`, '删除用户', { type: 'warning' })
  await userApi.remove(row.id)
  ElMessage.success('删除成功')
  await loadData()
}

function changePage(value: number) {
  page.pageNum = value
  void loadData()
}

function changeSize(value: number) {
  const next = normalizePageQuery(1, value)
  page.pageNum = next.pageNum
  page.pageSize = next.pageSize
  void loadData()
}

onMounted(loadData)
</script>
