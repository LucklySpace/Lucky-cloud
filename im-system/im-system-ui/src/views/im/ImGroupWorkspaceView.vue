<template>
  <div class="admin-page group-workspace">
    <PageHeader title="群管理" description="左侧选择群，右侧查看与管理该群的概览、成员、公告、申请、禁言、日志等。" />
    <AdminMasterDetail master-width="420px">
      <template #master>
        <AdminCrudPanel
          title="群列表"
          :columns="columns"
          :loader="imAdminApi.group.page"
          :form="form"
          :extra-params="extraParams"
          row-selectable
          :active-key="selectedGroup?.groupId"
          @select="openGroup"
        >
          <template #toolbar>
            <el-input
              v-model="keyword"
              placeholder="群ID / 群名"
              clearable
              size="small"
              class="group-workspace__search"
              @keyup.enter="applyKeyword"
              @clear="applyKeyword"
            >
              <template #append><el-button :icon="Search" @click="applyKeyword" /></template>
            </el-input>
          </template>
        </AdminCrudPanel>
      </template>
      <template #detail>
        <GroupDetailView v-if="selectedGroup" :key="String(selectedGroup.groupId)" :group="selectedGroup" @back="selectedGroup = null" />
        <AdminTableSection v-else class="group-workspace__empty">
          <el-empty description="请选择左侧群查看详情" :image-size="90" />
        </AdminTableSection>
      </template>
    </AdminMasterDetail>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { Search } from '@element-plus/icons-vue'
import PageHeader from '@/components/common/PageHeader.vue'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import AdminCrudPanel from '@/components/common/AdminCrudPanel.vue'
import type { CrudColumn, CrudForm } from '@/features/admin-crud/types'
import GroupDetailView from './components/GroupDetailView.vue'
import { imAdminApi } from '@/api'

type Row = Record<string, any>
const selectedGroup = ref<Row | null>(null)
const keyword = ref('')
const extraParams = reactive<{ keyword?: string }>({})

function applyKeyword() {
  extraParams.keyword = keyword.value || undefined
}

function openGroup(row: Row) {
  selectedGroup.value = row
}

const statusOptions = [{ label: '正常', value: 1 }, { label: '禁用', value: 0 }]

const columns: CrudColumn[] = [
  { prop: 'groupName', label: '群名称' },
  { prop: 'memberCount', label: '成员', width: 64 },
  {
    prop: 'groupStatus',
    label: '状态',
    type: 'switch',
    width: 76,
    toggle: (row, enabled) => imAdminApi.group.status({ id: row.groupId, status: enabled ? 1 : 0 })
  }
]
const form: CrudForm = {
  idProp: 'groupId',
  fields: [
    { prop: 'groupName', label: '群名称', required: true },
    { prop: 'groupStatus', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
  ],
  save: imAdminApi.group.update
}
</script>

<style scoped>
.group-workspace {
  display: flex;
  flex-direction: column;
  height: 100%;
  min-height: 0;
  overflow: hidden;
}

.group-workspace :deep(.admin-master-detail),
.group-workspace :deep(.admin-master-detail__master),
.group-workspace :deep(.admin-master-detail__detail) {
  min-height: 0;
  overflow: hidden;
}

.group-workspace__search {
  width: 180px;
}

.group-workspace__empty {
  align-items: center;
  justify-content: center;
}
</style>
