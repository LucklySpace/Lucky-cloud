<template>
  <div class="admin-page">
    <PageHeader title="系统用户" description="统一维护后台账号、组织归属、岗位与角色授权。" />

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
      <el-table-column label="部门" min-width="150">
        <template #default="{ row }">{{ departmentName(row.departmentId) }}</template>
      </el-table-column>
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
      <el-form ref="userFormRef" :model="form" :rules="userRules" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="用户名" prop="username"><el-input v-model="form.username" maxlength="64" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="邮箱" prop="email"><el-input v-model="form.email" maxlength="128" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="昵称"><el-input v-model="form.nickname" /></el-form-item>
        <el-form-item label="所属部门" prop="departmentId">
          <el-select v-model="form.departmentId" clearable filterable placeholder="未分配部门" @change="normalizeSelectedPosts">
            <el-option v-for="option in departmentOptions" :key="option.value" :label="option.label" :value="option.value" :disabled="option.disabled" />
          </el-select>
        </el-form-item>
        <el-form-item label="岗位" prop="postIds">
          <el-select v-model="form.postIds" multiple filterable clearable collapse-tags collapse-tags-tooltip placeholder="可分配多个岗位">
            <el-option v-for="post in eligiblePosts" :key="post.id" :label="`${post.name}（${post.code}）`" :value="post.id" :disabled="post.status !== 1" />
          </el-select>
        </el-form-item>
        <el-form-item label="密码" prop="password"><el-input v-model="form.password" type="password" show-password :placeholder="form.id ? '不修改请留空' : '至少 6 位'" /></el-form-item>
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
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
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
import { organizationApi } from '@/features/system/organization/api'
import { findDepartment, flattenDepartments } from '@/features/system/organization/model'
import type { Department, Post } from '@/features/system/organization/types'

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
const departments = ref<Department[]>([])
const posts = ref<Post[]>([])
const userFormRef = ref<FormInstance>()
const form = reactive({
  id: undefined as number | undefined,
  username: '',
  email: '',
  nickname: '',
  password: '',
  departmentId: undefined as number | undefined,
  postIds: [] as number[],
  status: 1
})
const userRules: FormRules = {
  username: [{ required: true, message: '请输入用户名', trigger: 'blur' }],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { type: 'email', message: '邮箱格式不正确', trigger: 'blur' }
  ],
  password: [{ validator: validatePassword, trigger: 'blur' }]
}
const departmentOptions = computed(() => flattenDepartments(departments.value))
const eligiblePosts = computed(() => posts.value.filter((post) =>
  post.departmentId == null || post.departmentId === form.departmentId
))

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
  Object.assign(form, { id: undefined, username: '', email: '', nickname: '', password: '', departmentId: undefined, postIds: [], status: 1 })
  formVisible.value = true
}

async function openEdit(row: UserVO) {
  const detail = await userApi.detail(row.id)
  Object.assign(form, {
    id: row.id,
    username: row.username,
    email: row.email,
    nickname: row.nickname,
    password: '',
    departmentId: detail.organization?.departmentId,
    postIds: detail.organization?.postIds || [],
    status: row.status
  })
  formVisible.value = true
}

async function saveUser() {
  await userFormRef.value?.validate()
  saving.value = true
  try {
    const payload = { ...form, password: form.password || undefined }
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

async function loadOrganizationCatalog() {
  const [departmentTree, postRecords] = await Promise.all([
    organizationApi.departmentTree(),
    organizationApi.posts()
  ])
  departments.value = departmentTree
  posts.value = postRecords
}

function normalizeSelectedPosts() {
  const allowed = new Set(eligiblePosts.value.map((post) => post.id))
  form.postIds = form.postIds.filter((postId) => allowed.has(postId))
}

function departmentName(departmentId?: number) {
  return departmentId ? findDepartment(departments.value, departmentId)?.name || `#${departmentId}` : '未分配'
}

function validatePassword(_rule: unknown, value: string, callback: (error?: Error) => void) {
  if (!form.id && !value) {
    callback(new Error('新建用户必须设置密码'))
    return
  }
  if (value && value.length < 6) {
    callback(new Error('密码至少 6 位'))
    return
  }
  callback()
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

onMounted(() => Promise.all([loadData(), loadOrganizationCatalog()]))
</script>
