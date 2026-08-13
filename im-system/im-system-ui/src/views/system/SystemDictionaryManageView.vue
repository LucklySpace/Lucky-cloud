<template>
  <div class="admin-page">
    <PageHeader title="数据字典" description="集中维护稳定枚举，避免前后端散落硬编码。" />

    <AdminQueryBar>
      <el-col :xs="24" :sm="12" :md="8">
        <el-input v-model="query.keyword" clearable placeholder="字典名称 / 编码" @keyup.enter="loadTypes" />
      </el-col>
      <el-col :xs="24" :sm="8" :md="5">
        <el-select v-model="query.status" clearable placeholder="全部状态">
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
      </el-col>
      <el-col :xs="24" :md="8" class="admin-query-actions">
        <el-button type="primary" :icon="Search" @click="loadTypes">查询</el-button>
        <el-button :icon="RefreshLeft" @click="resetQuery">重置</el-button>
      </el-col>
    </AdminQueryBar>

    <div class="dictionary-workspace">
      <AdminTableSection class="dictionary-workspace__types">
        <AdminListToolbar>
          <span class="workspace-title">字典类型 <el-tag type="info" effect="plain">{{ types.length }}</el-tag></span>
          <el-button type="primary" :icon="Plus" @click="openTypeCreate">新增字典</el-button>
        </AdminListToolbar>
        <AdminTablePanel
          :data="types"
          v-loading="typeLoading"
          row-key="id"
          highlight-current-row
          :row-class-name="typeRowClass"
          @row-click="selectType"
        >
          <el-table-column prop="name" label="字典名称" min-width="130" />
          <el-table-column prop="code" label="编码" min-width="150" show-overflow-tooltip />
          <el-table-column label="状态" width="72">
            <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
          </el-table-column>
          <el-table-column fixed="right" label="操作" width="112">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openTypeEdit(row)">编辑</el-button>
              <el-button link type="danger" :disabled="row.builtIn === 1" @click.stop="removeType(row)">删除</el-button>
            </template>
          </el-table-column>
        </AdminTablePanel>
      </AdminTableSection>

      <AdminTableSection class="dictionary-workspace__items">
        <AdminListToolbar>
          <span class="workspace-title">
            {{ selectedType ? `${selectedType.name} · 字典项` : '字典项' }}
            <el-tag type="info" effect="plain">{{ items.length }}</el-tag>
          </span>
          <el-input v-model="itemKeyword" clearable class="item-search" placeholder="标签 / 值" @keyup.enter="loadItems" />
          <el-button type="primary" :icon="Plus" :disabled="!selectedType" @click="openItemCreate">新增字典项</el-button>
        </AdminListToolbar>
        <AdminTablePanel :data="items" v-loading="itemLoading" row-key="id" stripe>
          <el-table-column prop="label" label="显示标签" min-width="130" />
          <el-table-column prop="value" label="字典值" min-width="130" />
          <el-table-column label="标签样式" width="100">
            <template #default="{ row }"><el-tag :type="tagType(row.tagType)" size="small">{{ row.tagType || 'default' }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="72" />
          <el-table-column label="默认" width="72">
            <template #default="{ row }"><el-tag v-if="row.defaultItem === 1" type="primary" size="small">默认</el-tag><span v-else>—</span></template>
          </el-table-column>
          <el-table-column label="状态" width="72">
            <template #default="{ row }"><el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">{{ row.status === 1 ? '启用' : '停用' }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="description" label="说明" min-width="180" show-overflow-tooltip />
          <el-table-column fixed="right" label="操作" width="112">
            <template #default="{ row }">
              <el-button link type="primary" @click="openItemEdit(row)">编辑</el-button>
              <el-button link type="danger" @click="removeItem(row)">删除</el-button>
            </template>
          </el-table-column>
        </AdminTablePanel>
        <el-empty v-if="!selectedType && !itemLoading" description="选择左侧字典后维护字典项" />
      </AdminTableSection>
    </div>

    <AdminFormDialog v-model="typeDialog.visible" :title="typeDialog.form.id ? '编辑字典' : '新增字典'" size="md" :loading="typeDialog.saving" @confirm="saveType">
      <el-form ref="typeFormRef" :model="typeDialog.form" :rules="typeRules" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="字典编码" prop="code"><el-input v-model="typeDialog.form.code" maxlength="64" :disabled="Boolean(typeDialog.form.id)" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="字典名称" prop="name"><el-input v-model="typeDialog.form.name" maxlength="128" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="说明" prop="description"><el-input v-model="typeDialog.form.description" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
        <el-form-item label="状态" prop="status"><el-switch v-model="typeDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item>
      </el-form>
    </AdminFormDialog>

    <AdminFormDialog v-model="itemDialog.visible" :title="itemDialog.form.id ? '编辑字典项' : '新增字典项'" size="md" :loading="itemDialog.saving" @confirm="saveItem">
      <el-form ref="itemFormRef" :model="itemDialog.form" :rules="itemRules" label-position="top">
        <el-row :gutter="16">
          <el-col :span="12"><el-form-item label="显示标签" prop="label"><el-input v-model="itemDialog.form.label" maxlength="128" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="字典值" prop="value"><el-input v-model="itemDialog.form.value" maxlength="128" /></el-form-item></el-col>
          <el-col :span="12">
            <el-form-item label="标签样式" prop="tagType">
              <el-select v-model="itemDialog.form.tagType" clearable>
                <el-option v-for="option in tagOptions" :key="option.value" :label="option.label" :value="option.value" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="6"><el-form-item label="排序" prop="sortOrder"><el-input-number v-model="itemDialog.form.sortOrder" :min="0" controls-position="right" /></el-form-item></el-col>
          <el-col :span="3"><el-form-item label="默认项" prop="defaultItem"><el-switch v-model="itemDialog.form.defaultItem" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
          <el-col :span="3"><el-form-item label="状态" prop="status"><el-switch v-model="itemDialog.form.status" :active-value="1" :inactive-value="0" /></el-form-item></el-col>
        </el-row>
        <el-form-item label="说明" prop="description"><el-input v-model="itemDialog.form.description" type="textarea" :rows="3" maxlength="500" show-word-limit /></el-form-item>
      </el-form>
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules, type TagProps } from 'element-plus'
import { Plus, RefreshLeft, Search } from '@element-plus/icons-vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminListToolbar from '@/components/common/AdminListToolbar.vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { dictionaryApi } from '@/features/system/dictionary/api'
import type { DictionaryItem, DictionaryItemSave, DictionaryType, DictionaryTypeSave } from '@/features/system/dictionary/types'

const tagOptions = [
  { label: '默认', value: '' },
  { label: '主色', value: 'primary' },
  { label: '成功', value: 'success' },
  { label: '警告', value: 'warning' },
  { label: '危险', value: 'danger' },
  { label: '信息', value: 'info' }
]
const query = reactive<{ keyword: string; status?: number }>({ keyword: '' })
const types = ref<DictionaryType[]>([])
const items = ref<DictionaryItem[]>([])
const selectedTypeId = ref<number>()
const itemKeyword = ref('')
const typeLoading = ref(false)
const itemLoading = ref(false)
const typeFormRef = ref<FormInstance>()
const itemFormRef = ref<FormInstance>()
const typeDialog = reactive({ visible: false, saving: false, form: emptyTypeForm() })
const itemDialog = reactive({ visible: false, saving: false, form: emptyItemForm(0) })

const typeRules: FormRules<DictionaryTypeSave> = {
  code: [{ required: true, message: '请输入字典编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入字典名称', trigger: 'blur' }]
}
const itemRules: FormRules<DictionaryItemSave> = {
  label: [{ required: true, message: '请输入显示标签', trigger: 'blur' }],
  value: [{ required: true, message: '请输入字典值', trigger: 'blur' }]
}
const selectedType = computed(() => types.value.find((type) => type.id === selectedTypeId.value))

async function loadTypes() {
  typeLoading.value = true
  try {
    types.value = await dictionaryApi.types(query)
    if (selectedTypeId.value && !types.value.some((type) => type.id === selectedTypeId.value)) {
      selectedTypeId.value = undefined
      items.value = []
    }
  } finally {
    typeLoading.value = false
  }
}

async function loadItems() {
  if (!selectedTypeId.value) {
    items.value = []
    return
  }
  itemLoading.value = true
  try {
    items.value = await dictionaryApi.items({ typeId: selectedTypeId.value, keyword: itemKeyword.value || undefined })
  } finally {
    itemLoading.value = false
  }
}

async function selectType(type: DictionaryType) {
  selectedTypeId.value = type.id
  await loadItems()
}

function resetQuery() {
  query.keyword = ''
  query.status = undefined
  void loadTypes()
}

function openTypeCreate() {
  Object.assign(typeDialog.form, emptyTypeForm())
  typeDialog.visible = true
}

function openTypeEdit(type: DictionaryType) {
  Object.assign(typeDialog.form, { id: type.id, code: type.code, name: type.name, description: type.description || '', status: type.status })
  typeDialog.visible = true
}

async function saveType() {
  await typeFormRef.value?.validate()
  typeDialog.saving = true
  try {
    const payload = { ...typeDialog.form }
    const saved = payload.id
      ? await dictionaryApi.updateType(payload as DictionaryTypeSave & { id: number })
      : await dictionaryApi.createType(payload)
    selectedTypeId.value = saved.id
    ElMessage.success('字典保存成功')
    typeDialog.visible = false
    await loadTypes()
    await loadItems()
  } finally {
    typeDialog.saving = false
  }
}

async function removeType(type: DictionaryType) {
  await ElMessageBox.confirm(`确认删除字典“${type.name}”？`, '删除字典', { type: 'warning' })
  await dictionaryApi.removeType(type.id)
  if (selectedTypeId.value === type.id) {
    selectedTypeId.value = undefined
    items.value = []
  }
  ElMessage.success('字典已删除')
  await loadTypes()
}

function openItemCreate() {
  if (!selectedTypeId.value) return
  Object.assign(itemDialog.form, emptyItemForm(selectedTypeId.value))
  itemDialog.visible = true
}

function openItemEdit(item: DictionaryItem) {
  Object.assign(itemDialog.form, {
    id: item.id,
    typeId: item.typeId,
    label: item.label,
    value: item.value,
    description: item.description || '',
    tagType: item.tagType || '',
    sortOrder: item.sortOrder,
    defaultItem: item.defaultItem,
    status: item.status
  })
  itemDialog.visible = true
}

async function saveItem() {
  await itemFormRef.value?.validate()
  itemDialog.saving = true
  try {
    const payload = { ...itemDialog.form }
    if (payload.id) await dictionaryApi.updateItem(payload as DictionaryItemSave & { id: number })
    else await dictionaryApi.createItem(payload)
    ElMessage.success('字典项保存成功')
    itemDialog.visible = false
    await loadItems()
  } finally {
    itemDialog.saving = false
  }
}

async function removeItem(item: DictionaryItem) {
  await ElMessageBox.confirm(`确认删除字典项“${item.label}”？`, '删除字典项', { type: 'warning' })
  await dictionaryApi.removeItem(item.id)
  ElMessage.success('字典项已删除')
  await loadItems()
}

function tagType(value?: string): TagProps['type'] {
  return tagOptions.some((option) => option.value === value) ? (value as TagProps['type']) : 'info'
}

function typeRowClass({ row }: { row: DictionaryType }) {
  return row.id === selectedTypeId.value ? 'is-selected-row' : ''
}

function emptyTypeForm(): DictionaryTypeSave {
  return { code: '', name: '', description: '', status: 1 }
}

function emptyItemForm(typeId: number): DictionaryItemSave {
  return { typeId, label: '', value: '', description: '', tagType: '', sortOrder: 0, defaultItem: 0, status: 1 }
}

onMounted(loadTypes)
</script>

<style scoped>
.dictionary-workspace {
  display: grid;
  grid-template-columns: minmax(400px, 0.85fr) minmax(680px, 1.55fr);
  gap: 16px;
  align-items: start;
}

.workspace-title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-right: auto;
  font-weight: 600;
}

.item-search {
  width: 180px;
}

:deep(.is-selected-row > td.el-table__cell) {
  background: var(--el-color-primary-light-9) !important;
}

@media (max-width: 1180px) {
  .dictionary-workspace {
    grid-template-columns: 1fr;
  }
}
</style>
