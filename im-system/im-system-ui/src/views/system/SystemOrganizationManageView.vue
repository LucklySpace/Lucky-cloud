<template>
  <div class="admin-page">
    <PageHeader title="组织架构" description="维护后台组织层级、岗位体系和人员归属。" />

    <AdminQueryBar>
      <el-col :xs="24" :sm="12" :md="8">
        <el-input v-model="query.keyword" clearable placeholder="部门 / 岗位名称或编码" @keyup.enter="loadWorkspace" />
      </el-col>
      <el-col :xs="24" :sm="8" :md="5">
        <el-select v-model="query.status" clearable placeholder="全部状态">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
      </el-col>
      <el-col :xs="24" :md="8" class="admin-query-actions">
        <el-button type="primary" :icon="Search" @click="loadWorkspace">查询</el-button>
        <el-button :icon="RefreshLeft" @click="resetQuery">重置</el-button>
      </el-col>
    </AdminQueryBar>

    <div class="organization-workspace" v-loading="loading">
      <AdminTableSection class="organization-workspace__departments">
        <AdminListToolbar>
          <template #default>
            <div class="workspace-title">
              <span>部门树</span>
              <el-tag type="info" effect="plain">{{ departmentOptions.length }}</el-tag>
            </div>
            <el-button type="primary" :icon="Plus" @click="openDepartmentCreate">新增部门</el-button>
          </template>
        </AdminListToolbar>

        <el-tree
          v-if="departments.length"
          node-key="id"
          highlight-current
          default-expand-all
          :data="departments"
          :props="treeProps"
          :expand-on-click-node="false"
          @node-click="selectDepartment"
        >
          <template #default="{ data }">
            <div class="department-node">
              <div class="department-node__content">
                <span>{{ data.name }}</span>
                <small>{{ data.code }}</small>
                <el-tag :type="data.status === 1 ? 'success' : 'info'" size="small" effect="plain">
                  {{ data.status === 1 ? '启用' : '停用' }}
                </el-tag>
              </div>
              <div class="department-node__actions" @click.stop>
                <el-button link type="primary" @click="openDepartmentCreate(data.id)">新增下级</el-button>
                <el-button link type="primary" @click="openDepartmentEdit(data)">编辑</el-button>
                <el-button link type="danger" @click="removeDepartment(data)">删除</el-button>
              </div>
            </div>
          </template>
        </el-tree>
        <el-empty v-else description="暂无部门，请先创建根部门" />
      </AdminTableSection>

      <AdminTableSection class="organization-workspace__posts">
        <AdminListToolbar>
          <template #default>
            <div class="workspace-title">
              <span>{{ selectedDepartment ? `${selectedDepartment.name} · 岗位` : '全部岗位' }}</span>
              <el-tag type="info" effect="plain">{{ posts.length }}</el-tag>
            </div>
            <el-button type="primary" :icon="Plus" @click="openPostCreate">新增岗位</el-button>
          </template>
        </AdminListToolbar>

        <AdminTablePanel :data="posts" stripe row-key="id">
          <el-table-column prop="code" label="岗位编码" min-width="130" />
          <el-table-column prop="name" label="岗位名称" min-width="140" />
          <el-table-column label="所属部门" min-width="160">
            <template #default="{ row }">{{ departmentName(row.departmentId) }}</template>
          </el-table-column>
          <el-table-column prop="description" label="职责说明" min-width="200" show-overflow-tooltip />
          <el-table-column prop="sortOrder" label="排序" width="80" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column fixed="right" label="操作" width="120">
            <template #default="{ row }">
              <el-button link type="primary" @click="openPostEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="removePost(row)">删除</el-button>
            </template>
          </el-table-column>
        </AdminTablePanel>
      </AdminTableSection>
    </div>

    <AdminFormDialog
      v-model="departmentDialog.visible"
      :title="departmentDialog.form.id ? '编辑部门' : '新增部门'"
      size="md"
      :loading="departmentDialog.saving"
      @confirm="saveDepartment"
    >
      <el-form ref="departmentFormRef" :model="departmentDialog.form" :rules="departmentRules" label-position="top">
        <el-form-item label="上级部门" prop="parentId">
          <el-select v-model="departmentDialog.form.parentId" clearable filterable placeholder="根部门">
            <el-option
              v-for="option in availableParentOptions"
              :key="option.value"
              :label="option.label"
              :value="option.value"
              :disabled="option.disabled"
            />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="部门编码" prop="code"><el-input v-model="departmentDialog.form.code" maxlength="64" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="部门名称" prop="name"><el-input v-model="departmentDialog.form.name" maxlength="128" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="负责人用户 ID" prop="leaderUserId"><el-input-number v-model="departmentDialog.form.leaderUserId" :min="1" controls-position="right" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="联系电话" prop="phone"><el-input v-model="departmentDialog.form.phone" maxlength="32" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="联系邮箱" prop="email"><el-input v-model="departmentDialog.form.email" maxlength="128" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="排序" prop="sortOrder"><el-input-number v-model="departmentDialog.form.sortOrder" :min="0" controls-position="right" /></el-form-item></el-col>
          <el-col :span="6"><el-form-item label="状态" prop="status"><el-switch v-model="departmentDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
        </el-row>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog
      v-model="postDialog.visible"
      :title="postDialog.form.id ? '编辑岗位' : '新增岗位'"
      size="md"
      :loading="postDialog.saving"
      @confirm="savePost"
    >
      <el-form ref="postFormRef" :model="postDialog.form" :rules="postRules" label-position="top">
        <el-form-item label="所属部门" prop="departmentId">
          <el-select v-model="postDialog.form.departmentId" clearable filterable placeholder="通用岗位">
            <el-option v-for="option in departmentOptions" :key="option.value" :label="option.label" :value="option.value" :disabled="option.disabled" />
          </el-select>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="岗位编码" prop="code"><el-input v-model="postDialog.form.code" maxlength="64" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="岗位名称" prop="name"><el-input v-model="postDialog.form.name" maxlength="128" /></el-form-item></el-col>
          <el-col :span="18"><el-form-item label="职责说明" prop="description"><el-input v-model="postDialog.form.description" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item></el-col>
          <el-col :span="3"><el-form-item label="排序" prop="sortOrder"><el-input-number v-model="postDialog.form.sortOrder" :min="0" controls-position="right" /></el-form-item></el-col>
          <el-col :span="3"><el-form-item label="状态" prop="status"><el-switch v-model="postDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
        </el-row>
      </el-form>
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
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { organizationApi } from '@/features/system/organization/api'
import { findDepartment, flattenDepartments } from '@/features/system/organization/model'
import type { Department, DepartmentSave, Post, PostSave } from '@/features/system/organization/types'

const treeProps = { children: 'children', label: 'name' }
const query = reactive<{ keyword: string; status?: number }>({ keyword: '' })
const loading = ref(false)
const departments = ref<Department[]>([])
const posts = ref<Post[]>([])
const selectedDepartmentId = ref<number>()
const departmentFormRef = ref<FormInstance>()
const postFormRef = ref<FormInstance>()

const departmentDialog = reactive({
  visible: false,
  saving: false,
  form: emptyDepartmentForm()
})
const postDialog = reactive({
  visible: false,
  saving: false,
  form: emptyPostForm()
})

const departmentRules: FormRules<DepartmentSave> = {
  code: [{ required: true, message: '请输入部门编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入部门名称', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }]
}
const postRules: FormRules<PostSave> = {
  code: [{ required: true, message: '请输入岗位编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入岗位名称', trigger: 'blur' }]
}

const departmentOptions = computed(() => flattenDepartments(departments.value))
const selectedDepartment = computed(() => findDepartment(departments.value, selectedDepartmentId.value))
const availableParentOptions = computed(() => departmentOptions.value.filter((option) => option.value !== departmentDialog.form.id))

async function loadWorkspace() {
  loading.value = true
  try {
    departments.value = await organizationApi.departmentTree(query)
    await loadPosts()
  } finally {
    loading.value = false
  }
}

async function loadPosts() {
  posts.value = await organizationApi.posts({
    keyword: query.keyword || undefined,
    status: query.status,
    departmentId: selectedDepartmentId.value
  })
}

async function selectDepartment(department: Department) {
  selectedDepartmentId.value = department.id
  await loadPosts()
}

function resetQuery() {
  query.keyword = ''
  query.status = undefined
  selectedDepartmentId.value = undefined
  void loadWorkspace()
}

function openDepartmentCreate(parentId?: number) {
  Object.assign(departmentDialog.form, emptyDepartmentForm(), { parentId })
  departmentDialog.visible = true
}

function openDepartmentEdit(department: Department) {
  Object.assign(departmentDialog.form, {
    id: department.id,
    parentId: department.parentId,
    code: department.code,
    name: department.name,
    leaderUserId: department.leaderUserId,
    phone: department.phone || '',
    email: department.email || '',
    sortOrder: department.sortOrder,
    status: department.status
  })
  departmentDialog.visible = true
}

async function saveDepartment() {
  await departmentFormRef.value?.validate()
  departmentDialog.saving = true
  try {
    const payload = { ...departmentDialog.form }
    if (payload.id) await organizationApi.updateDepartment(payload as DepartmentSave & { id: number })
    else await organizationApi.createDepartment(payload)
    ElMessage.success('部门保存成功')
    departmentDialog.visible = false
    await loadWorkspace()
  } finally {
    departmentDialog.saving = false
  }
}

async function removeDepartment(department: Department) {
  await ElMessageBox.confirm(`确认删除部门“${department.name}”？`, '删除部门', { type: 'warning' })
  await organizationApi.removeDepartment(department.id)
  if (selectedDepartmentId.value === department.id) selectedDepartmentId.value = undefined
  ElMessage.success('部门已删除')
  await loadWorkspace()
}

function openPostCreate() {
  Object.assign(postDialog.form, emptyPostForm(), { departmentId: selectedDepartmentId.value })
  postDialog.visible = true
}

function openPostEdit(post: Post) {
  Object.assign(postDialog.form, {
    id: post.id,
    departmentId: post.departmentId,
    code: post.code,
    name: post.name,
    description: post.description || '',
    sortOrder: post.sortOrder,
    status: post.status
  })
  postDialog.visible = true
}

async function savePost() {
  await postFormRef.value?.validate()
  postDialog.saving = true
  try {
    const payload = { ...postDialog.form }
    if (payload.id) await organizationApi.updatePost(payload as PostSave & { id: number })
    else await organizationApi.createPost(payload)
    ElMessage.success('岗位保存成功')
    postDialog.visible = false
    await loadPosts()
  } finally {
    postDialog.saving = false
  }
}

async function removePost(post: Post) {
  await ElMessageBox.confirm(`确认删除岗位“${post.name}”？`, '删除岗位', { type: 'warning' })
  await organizationApi.removePost(post.id)
  ElMessage.success('岗位已删除')
  await loadPosts()
}

function departmentName(id?: number) {
  return id ? findDepartment(departments.value, id)?.name || `#${id}` : '通用岗位'
}

function emptyDepartmentForm(): DepartmentSave {
  return { code: '', name: '', phone: '', email: '', sortOrder: 0, status: 1 }
}

function emptyPostForm(): PostSave {
  return { code: '', name: '', description: '', sortOrder: 0, status: 1 }
}

onMounted(loadWorkspace)
</script>

<style scoped>
.organization-workspace {
  display: grid;
  grid-template-columns: minmax(340px, 0.8fr) minmax(620px, 1.6fr);
  gap: 16px;
  align-items: start;
}

.workspace-title {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-right: auto;
  font-weight: 600;
}

.department-node {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
  min-width: 0;
  padding-right: 8px;
}

.department-node__content {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.department-node__content small {
  color: var(--el-text-color-secondary);
}

.department-node__actions {
  display: none;
  white-space: nowrap;
}

.department-node:hover .department-node__actions {
  display: block;
}

:deep(.el-tree-node__content) {
  height: 42px;
}

@media (max-width: 1100px) {
  .organization-workspace {
    grid-template-columns: 1fr;
  }
}
</style>
