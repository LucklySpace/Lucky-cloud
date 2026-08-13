<template>
  <div class="admin-page sticker-page">
    <PageHeader title="表情管理" description="左侧维护表情包，右侧维护所选包内的表情项；支持批量上传、命名与拖拽排序。" />
    <AdminMasterDetail>
      <template #master>
        <AdminCrudPanel
          title="表情包"
          :columns="packColumns"
          :loader="imAdminApi.sticker.packs"
          :form="packForm"
          :remove-handler="(row) => imAdminApi.sticker.packRemove(String(row.id))"
          :batch-remove-handler="(rows) => imAdminApi.sticker.packBatchRemove(rows.map((row) => String(row.id)))"
          row-selectable
          :active-key="selectedPack?.id"
          @select="onSelectPack"
        />
      </template>
      <template #detail>
        <AdminCrudPanel
          ref="itemPanel"
          title="表情项"
          :columns="itemColumns"
          :loader="imAdminApi.sticker.items"
          :form="itemForm"
          :remove-handler="(row) => imAdminApi.sticker.itemRemove(String(row.id))"
          :batch-remove-handler="(rows) => imAdminApi.sticker.itemBatchRemove(rows.map((row) => String(row.id)))"
          :extra-params="itemParams"
          :disabled="!selectedPack"
          placeholder="请选择左侧表情包"
        >
          <template #toolbar>
            <el-button type="primary" size="small" :icon="UploadFilled" :disabled="!selectedPack" @click="openBatch">
              批量上传
            </el-button>
          </template>
        </AdminCrudPanel>
      </template>
    </AdminMasterDetail>

    <AdminFormDialog
      v-model="batch.visible"
      :title="`批量上传表情${selectedPack ? ` · ${selectedPack.name}` : ''}`"
      size="lg"
      :loading="batch.submitting"
      :confirm-disabled="!batch.items.length"
      @confirm="submitBatch"
    >
      <ImageListUploadField v-model="batch.items" />
    </AdminFormDialog>
  </div>
</template>

<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { UploadFilled } from '@element-plus/icons-vue'
import PageHeader from '@/components/common/PageHeader.vue'
import AdminMasterDetail from '@/components/common/AdminMasterDetail.vue'
import AdminFormDialog from '@/components/common/AdminFormDialog.vue'
import AdminCrudPanel from '@/components/common/AdminCrudPanel.vue'
import type { CrudColumn, CrudForm } from '@/features/admin-crud/types'
import ImageListUploadField, { type UploadImageItem } from '@/components/common/ImageListUploadField.vue'
import { imAdminApi } from '@/api'
import { uploadImageFile } from '@/utils/oss'

type Row = Record<string, any>
const selectedPack = ref<Row | null>(null)
const itemParams = computed(() => ({ packId: selectedPack.value?.id }))
const itemPanel = ref<InstanceType<typeof AdminCrudPanel> | null>(null)

function onSelectPack(row: Row) {
  selectedPack.value = row
}

const packColumns: CrudColumn[] = [
  { prop: 'url', label: '封面', type: 'image', width: 56 },
  { prop: 'name', label: '名称' },
  {
    prop: 'enabled',
    label: '启用',
    type: 'switch',
    width: 80,
    toggle: (row, val) => imAdminApi.sticker.packSave({ id: row.id, enabled: val })
  }
]
const packForm: CrudForm = {
  idProp: 'id',
  creatable: true,
  createLabel: '新增表情包',
  fields: [
    { prop: 'code', label: '编码', disabledOnEdit: true, hideOnCreate: true },
    { prop: 'name', label: '名称', required: true },
    { prop: 'description', label: '描述', type: 'textarea' },
    { prop: 'url', label: '封面', type: 'image' },
    { prop: 'enabled', label: '启用', type: 'switch', default: true }
  ],
  save: imAdminApi.sticker.packSave
}

const itemColumns: CrudColumn[] = [
  { prop: 'url', label: '图片', type: 'image', width: 64 },
  { prop: 'name', label: '名称' },
  { prop: 'sort', label: '排序', width: 80 },
  { prop: 'contentType', label: '类型' },
  { prop: 'createTime', label: '创建时间', type: 'datetime', width: 170 }
]
// 单项编辑：批量上传走独立弹窗，这里 creatable=false，仅保留行内「编辑」修改名称/图片/排序。
const itemForm: CrudForm = {
  idProp: 'id',
  creatable: false,
  fields: [
    { prop: 'name', label: '名称', required: true },
    { prop: 'url', label: '图片', type: 'image' },
    { prop: 'sort', label: '排序', type: 'number', default: 0, min: 0 }
  ],
  save: imAdminApi.sticker.itemSave
}

const batch = reactive({
  visible: false,
  submitting: false,
  items: [] as UploadImageItem[]
})

function openBatch() {
  if (!selectedPack.value) return
  batch.items = []
  batch.visible = true
}

async function submitBatch() {
  if (!selectedPack.value || !batch.items.length) return
  const packId = selectedPack.value.id
  batch.submitting = true
  try {
    // 阶段一：把本地待传文件真正上传到 OSS，全部成功后再落库，避免半落库。
    // 防重：内容哈希做对象键→相同内容得到相同 URL，同批按 URL 去重，只落一条。
    const resolved: Array<{ url: string; name: string }> = []
    const seen = new Set<string>()
    let index = 0
    let skipped = 0
    for (const item of batch.items) {
      index += 1
      const name = item.name?.trim() || `表情${index}`
      let url = item.url
      if (item.file) {
        // 对象键按 packId 分组：sticker/{packId}/items/...
        url = await uploadImageFile(item.file, `sticker/${packId}/items`)
        if (!url) {
          ElMessage.error(`「${name}」上传未返回地址，请重试`)
          return
        }
      }
      if (seen.has(url)) {
        skipped += 1
        continue
      }
      seen.add(url)
      resolved.push({ url, name })
    }
    // 阶段二：按列表顺序逐条落库，index 作为 sort。
    for (let i = 0; i < resolved.length; i += 1) {
      await imAdminApi.sticker.itemSave({ packId, url: resolved[i].url, name: resolved[i].name, sort: i + 1 })
    }
    ElMessage.success(`成功新增 ${resolved.length} 个表情${skipped ? `，跳过 ${skipped} 个重复` : ''}`)
    batch.visible = false
    itemPanel.value?.reload()
  } finally {
    batch.submitting = false
  }
}
</script>

<style scoped>
.sticker-page {
  display: flex;
  flex-direction: column;
  min-height: 0;
}
</style>
