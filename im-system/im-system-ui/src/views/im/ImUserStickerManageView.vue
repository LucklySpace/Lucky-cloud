<template>
  <div class="admin-page user-sticker-page">
    <PageHeader :title="t('page.im.userSticker.title')" :description="t('page.im.userSticker.description')" />
    <AdminMasterDetail master-width="50%">
      <template #master>
        <AdminCrudPanel
          ref="packPanel"
          :title="t('page.im.tabs.userStickerPacks')"
          :columns="packColumns"
          :loader="imAdminApi.sticker.userPacks"
          :form="packForm"
          :remove-handler="(row) => imAdminApi.sticker.userPackRemove(String(row.id))"
          :batch-remove-handler="(rows) => imAdminApi.sticker.userPackBatchRemove(rows.map((row) => String(row.id)))"
          :row-actions="packActions"
          :extra-params="packFilters"
          :page-size="20"
        >
          <template #toolbar>
            <el-select
              v-model="packFilter.userId"
              size="small"
              filterable
              remote
              clearable
              reserve-keyword
              class="user-sticker-page__filter"
              :placeholder="t('page.im.columns.user')"
              :remote-method="loadUserOptionsDebounced"
              :loading="userOptionsLoading"
              @visible-change="onUserFilterVisible"
              @change="reloadPacks"
            >
              <el-option v-for="opt in userOptions" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
            </el-select>
            <el-input
              v-model="packFilter.keyword"
              size="small"
              clearable
              class="user-sticker-page__keyword"
              :placeholder="t('page.im.columns.packName')"
              @input="reloadPacksDebounced"
              @clear="reloadPacks"
              @keyup.enter="reloadPacks"
            />
          </template>
        </AdminCrudPanel>
      </template>

      <template #detail>
        <AdminCrudPanel
          ref="itemPanel"
          :title="t('page.im.tabs.userStickers')"
          :columns="itemColumns"
          :loader="imAdminApi.sticker.userItems"
          :form="itemForm"
          :remove-handler="(row) => imAdminApi.sticker.userItemRemove(String(row.id))"
          :batch-remove-handler="(rows) => imAdminApi.sticker.userItemBatchRemove(rows.map((row) => String(row.id)))"
          :extra-params="itemFilters"
          :page-size="20"
        >
          <template #toolbar>
            <el-select
              v-model="itemFilter.userId"
              size="small"
              filterable
              remote
              clearable
              reserve-keyword
              class="user-sticker-page__filter"
              :placeholder="t('page.im.columns.user')"
              :remote-method="loadUserOptionsDebounced"
              :loading="userOptionsLoading"
              @visible-change="onUserFilterVisible"
              @change="reloadItems"
            >
              <el-option v-for="opt in userOptions" :key="String(opt.value)" :label="opt.label" :value="opt.value" />
            </el-select>
            <el-input
              v-model="itemFilter.keyword"
              size="small"
              clearable
              class="user-sticker-page__keyword"
              :placeholder="t('page.im.columns.stickerName')"
              @input="reloadItemsDebounced"
              @clear="reloadItems"
              @keyup.enter="reloadItems"
            />
          </template>
        </AdminCrudPanel>
      </template>
    </AdminMasterDetail>

    <AdminFormDialog
      v-model="packItems.visible"
      :title="packItems.title"
      size="table"
      body-mode="scroll"
      body-max-height="min(68vh, calc(100dvh - 190px))"
      :show-footer="false"
    >
      <div class="pack-items-dialog">
        <AdminTablePanel
          v-loading="packItems.loading"
          :data="packItems.rows"
          size="small"
          stripe
          row-key="id"
          class="pack-items-dialog__table"
        >
          <el-table-column prop="url" :label="t('page.im.columns.image')" width="88">
            <template #default="{ row }">
              <el-image
                :src="String(row.url || '')"
                :preview-src-list="row.url ? [String(row.url)] : []"
                preview-teleported
                fit="cover"
                class="pack-items-dialog__thumb"
              />
            </template>
          </el-table-column>
          <el-table-column prop="name" :label="t('page.im.columns.stickerName')" min-width="160" />
          <el-table-column prop="tags" :label="t('page.im.columns.tags')" min-width="160" />
          <el-table-column prop="contentType" :label="t('page.im.columns.type')" min-width="120" />
          <el-table-column prop="fileSize" :label="t('page.im.columns.size')" width="110">
            <template #default="{ row }">{{ formatBytes(row.fileSize) }}</template>
          </el-table-column>
          <el-table-column prop="sort" :label="t('page.im.columns.sort')" width="90" />
          <el-table-column prop="createTime" :label="t('page.im.columns.createdAt')" min-width="170">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
        </AdminTablePanel>
        <AdminTablePagination
          class="pack-items-dialog__pager"
          :page-num="packItems.pageNum"
          :page-size="packItems.pageSize"
          :total="packItems.total"
          :page-sizes="[10, 20, 50]"
          small
          justify="end"
          @page-change="changePackItemsPage"
          @size-change="changePackItemsSize"
        />
      </div>
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, reactive, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import PageHeader from '@/components/common/PageHeader.vue'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminCrudPanel from '@/components/common/AdminCrudPanel.vue'
import type { CrudColumn, CrudForm, CrudRowAction } from '@/features/admin-crud/types'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import { imAdminApi, type LookupOption } from '@/api'
import { formatBytes, formatDateTime } from '@/utils/format'
import { normalizePageResult } from '@/utils/pagination'

type Row = Record<string, any>

const { t } = useI18n()
const packPanel = ref<InstanceType<typeof AdminCrudPanel> | null>(null)
const itemPanel = ref<InstanceType<typeof AdminCrudPanel> | null>(null)

const userOptions = ref<LookupOption[]>([])
const userOptionsLoading = ref(false)
let userTimer: ReturnType<typeof setTimeout> | null = null
let packTimer: ReturnType<typeof setTimeout> | null = null
let itemTimer: ReturnType<typeof setTimeout> | null = null

const packFilter = reactive<{ userId?: string | number; keyword: string }>({ userId: undefined, keyword: '' })
const itemFilter = reactive<{ userId?: string | number; keyword: string }>({ userId: undefined, keyword: '' })
const packFilters = computed(() => ({ userId: packFilter.userId, keyword: packFilter.keyword }))
const itemFilters = computed(() => ({ userId: itemFilter.userId, keyword: itemFilter.keyword }))
const packItems = reactive({
  visible: false,
  loading: false,
  title: '',
  packId: '',
  rows: [] as Row[],
  pageNum: 1,
  pageSize: 20,
  total: 0
})

const packColumns: CrudColumn[] = [
  { prop: 'userId', label: t('page.im.columns.user'), type: 'user', width: 160 },
  { prop: 'packUrl', label: t('page.im.columns.cover'), type: 'image', width: 64 },
  { prop: 'packName', label: t('page.im.columns.packName'), width: 150 },
  { prop: 'packCode', label: t('page.im.columns.packCode'), width: 120 },
  { prop: 'sort', label: t('page.im.columns.sort'), width: 76 },
  { prop: 'createTime', label: t('page.im.columns.collectedAt'), type: 'datetime', width: 170 }
]

const itemColumns: CrudColumn[] = [
  { prop: 'userId', label: t('page.im.columns.user'), type: 'user', width: 160 },
  { prop: 'url', label: t('page.im.columns.image'), type: 'image', width: 64 },
  { prop: 'name', label: t('page.im.columns.stickerName'), width: 140 },
  { prop: 'contentType', label: t('page.im.columns.type'), width: 120 },
  { prop: 'fileSize', label: t('page.im.columns.size'), type: 'bytes', width: 90 },
  { prop: 'sort', label: t('page.im.columns.sort'), width: 76 },
  { prop: 'createTime', label: t('page.im.columns.collectedAt'), type: 'datetime', width: 170 }
]

const packForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  editable: false,
  createLabel: t('page.im.actions.createUserStickerPack'),
  fields: [
    { prop: 'userId', label: t('page.im.columns.user'), type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'packId', label: t('page.im.columns.pack'), type: 'remote-select', required: true, optionLoader: imAdminApi.sticker.packOptions },
    { prop: 'sort', label: t('page.im.columns.sort'), type: 'number', default: 0, min: 0 }
  ],
  save: imAdminApi.sticker.userPackSave
}

const packActions: CrudRowAction[] = [
  {
    key: 'items',
    label: t('page.im.actions.viewPackItems'),
    success: false,
    reload: false,
    handler: async (row) => openPackItems(row)
  }
]

const itemForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: t('page.im.actions.createUserSticker'),
  fields: [
    { prop: 'userId', label: t('page.im.columns.user'), type: 'remote-select', required: true, optionLoader: imAdminApi.user.options },
    { prop: 'name', label: t('page.im.columns.stickerName'), required: true },
    { prop: 'url', label: t('page.im.columns.image'), type: 'image', required: true },
    { prop: 'sort', label: t('page.im.columns.sort'), type: 'number', default: 0, min: 0 }
  ],
  save: imAdminApi.sticker.userItemSave
}

function reloadPacks() {
  packPanel.value?.reload()
}

function reloadItems() {
  itemPanel.value?.reload()
}

async function openPackItems(row: Row) {
  packItems.packId = String(row.packId || '')
  packItems.title = `${t('page.im.actions.viewPackItems')} · ${row.packName || row.packId || '-'}`
  packItems.pageNum = 1
  packItems.visible = true
  await loadPackItems()
}

async function loadPackItems() {
  if (!packItems.packId) return
  packItems.loading = true
  try {
    const result = await imAdminApi.sticker.items({
      pageNum: packItems.pageNum,
      pageSize: packItems.pageSize,
      packId: packItems.packId
    })
    const page = normalizePageResult(result as never, { pageNum: packItems.pageNum, pageSize: packItems.pageSize })
    packItems.rows = page.records as Row[]
    packItems.total = page.total
  } finally {
    packItems.loading = false
  }
}

function changePackItemsPage(pageNum: number) {
  packItems.pageNum = pageNum
  void loadPackItems()
}

function changePackItemsSize(pageSize: number) {
  packItems.pageNum = 1
  packItems.pageSize = pageSize
  void loadPackItems()
}

function reloadPacksDebounced() {
  if (packTimer) clearTimeout(packTimer)
  packTimer = setTimeout(reloadPacks, 360)
}

function reloadItemsDebounced() {
  if (itemTimer) clearTimeout(itemTimer)
  itemTimer = setTimeout(reloadItems, 360)
}

function loadUserOptionsDebounced(keyword = '') {
  if (userTimer) clearTimeout(userTimer)
  userTimer = setTimeout(() => void loadUserOptions(keyword), keyword ? 320 : 0)
}

async function loadUserOptions(keyword = '') {
  userOptionsLoading.value = true
  try {
    userOptions.value = await imAdminApi.user.options(keyword)
  } finally {
    userOptionsLoading.value = false
  }
}

function onUserFilterVisible(visible: boolean) {
  if (visible && !userOptions.value.length) {
    loadUserOptionsDebounced('')
  }
}

onBeforeUnmount(() => {
  if (userTimer) clearTimeout(userTimer)
  if (packTimer) clearTimeout(packTimer)
  if (itemTimer) clearTimeout(itemTimer)
})
</script>

<style scoped>
.user-sticker-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.user-sticker-page__filter {
  width: 180px;
}

.user-sticker-page__keyword {
  width: 180px;
}

.user-sticker-page :deep(.admin-crud-panel__title) {
  width: auto;
}

.user-sticker-page :deep(.admin-crud-panel__head) {
  align-items: stretch;
  flex-direction: column;
  gap: 8px;
}

.user-sticker-page :deep(.admin-crud-panel__tools) {
  width: 100%;
  justify-content: flex-start;
  flex-wrap: wrap;
}

.pack-items-dialog {
  display: flex;
  flex-direction: column;
  min-height: 420px;
}

.pack-items-dialog__table {
  flex: 1 1 auto;
  min-height: 0;
}

.pack-items-dialog__pager {
  flex-shrink: 0;
  margin-top: 10px;
}

.pack-items-dialog__thumb {
  width: 48px;
  height: 48px;
  border-radius: 6px;
  border: 1px solid var(--app-border-light);
  background: var(--el-fill-color-light);
}
</style>
