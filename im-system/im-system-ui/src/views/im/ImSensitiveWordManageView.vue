<template>
  <div class="admin-page sensitive-page">
    <PageHeader title="敏感词管理" description="左侧维护敏感词分类，右侧维护所选分类下的敏感词；支持上传字典批量导入。" />
    <AdminMasterDetail>
      <template #master>
        <AdminCrudPanel
          title="敏感词分类"
          :columns="typeColumns"
          :loader="imAdminApi.sensitive.types"
          :form="typeForm"
          :remove-handler="(row) => imAdminApi.sensitive.typeRemove(String(row.id))"
          row-selectable
          :active-key="selectedType?.id"
          @select="onSelectType"
        />
      </template>
      <template #detail>
        <AdminCrudPanel
          ref="wordsPanel"
          title="敏感词"
          :columns="wordColumns"
          :loader="imAdminApi.sensitive.words"
          :form="wordForm"
          :remove-handler="(row) => imAdminApi.sensitive.wordRemove(String(row.id))"
          :extra-params="wordParams"
          :disabled="!selectedType"
          placeholder="请选择左侧分类"
        >
          <template #toolbar>
            <el-upload :show-file-list="false" :before-upload="importDictionary" accept=".txt,.csv" :disabled="!selectedType">
              <el-button size="small" :icon="Upload" :disabled="!selectedType">{{ t('common.import') }}字典</el-button>
            </el-upload>
          </template>
        </AdminCrudPanel>
      </template>
    </AdminMasterDetail>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Upload } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import PageHeader from '@/components/common/PageHeader.vue'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminCrudPanel from '@/components/common/AdminCrudPanel.vue'
import type { CrudColumn, CrudForm } from '@/features/admin-crud/types'
import { imAdminApi } from '@/api'
import { type EnumMap } from './im-field-maps'

type Row = Record<string, any>
const { t } = useI18n()

const MATCH_TYPE: EnumMap = { 1: { label: '精确', type: 'info' }, 2: { label: '模糊反规避', type: 'primary' } }
const ACTION_TYPE: EnumMap = { 1: { label: '拦截', type: 'danger' }, 2: { label: '替换', type: 'warning' }, 3: { label: '审核', type: 'primary' } }
const statusOptions = [{ label: '正常', value: 1 }, { label: '禁用', value: 0 }]
const matchOptions = [{ label: '精确', value: 1 }, { label: '模糊反规避（忽略空格/常见分隔符）', value: 2 }]
const actionOptions = [{ label: '拦截', value: 1 }, { label: '替换', value: 2 }, { label: '审核', value: 3 }]

const selectedType = ref<Row | null>(null)
const wordsPanel = ref<InstanceType<typeof AdminCrudPanel>>()
const wordParams = computed(() => ({ typeId: selectedType.value?.id }))

function onSelectType(row: Row) {
  selectedType.value = row
}

const typeColumns: CrudColumn[] = [
  { prop: 'typeName', label: '名称' },
  { prop: 'actionType', label: '处置', type: 'enum', map: ACTION_TYPE, width: 72 },
  {
    prop: 'status',
    label: '启用',
    type: 'switch',
    width: 70,
    toggle: (row, val) => imAdminApi.sensitive.typeSave({
      id: row.id,
      typeName: row.typeName,
      status: val ? 1 : 0
    })
  }
]
const typeForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '新增分类',
  fields: [
    { prop: 'typeCode', label: '编码', disabledOnEdit: true, hideOnCreate: true },
    { prop: 'typeName', label: '名称', required: true },
    { prop: 'actionType', label: '处置方式', type: 'select', default: 1, options: actionOptions },
    { prop: 'level', label: '级别', type: 'number', default: 1, min: 0 },
    { prop: 'description', label: '说明', type: 'textarea' },
    { prop: 'status', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
  ],
  save: imAdminApi.sensitive.typeSave
}

const wordColumns: CrudColumn[] = [
  { prop: 'word', label: '敏感词' },
  { prop: 'matchType', label: '匹配', type: 'enum', map: MATCH_TYPE, width: 108 },
  { prop: 'replaceWord', label: '替换词' },
  { prop: 'hitCount', label: '命中', width: 80 },
  {
    prop: 'status',
    label: '启用',
    type: 'switch',
    width: 70,
    toggle: (row, val) => imAdminApi.sensitive.wordSave({
      id: row.id,
      word: row.word,
      status: val ? 1 : 0
    })
  }
]
const wordForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '新增敏感词',
  fields: [
    { prop: 'word', label: '敏感词', required: true },
    { prop: 'matchType', label: '匹配方式', type: 'select', default: 1, options: matchOptions },
    { prop: 'replaceWord', label: '替换词' },
    { prop: 'status', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
  ],
  save: imAdminApi.sensitive.wordSave
}

async function importDictionary(file: File) {
  if (!selectedType.value) {
    ElMessage.warning('请先选择左侧分类')
    return false
  }
  const text = await file.text()
  const words = text
    .split(/\r?\n/)
    .flatMap((line) => line.split(','))
    .map((item) => item.trim())
    .filter(Boolean)
  if (!words.length) {
    ElMessage.warning('字典文件为空')
    return false
  }
  const count = await imAdminApi.sensitive.importWords({ typeId: selectedType.value.id, words })
  ElMessage.success(t('common.importSuccess', { count }))
  wordsPanel.value?.reload()
  return false
}
</script>

<style scoped>
.sensitive-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
</style>
