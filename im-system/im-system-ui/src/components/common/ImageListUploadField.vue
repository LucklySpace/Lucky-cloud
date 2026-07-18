<template>
  <div class="image-list-upload">
    <div class="image-list-upload__head">
      <el-upload
        :show-file-list="false"
        :before-upload="handlePick"
        :multiple="true"
        :accept="accept"
        class="image-list-upload__trigger"
      >
        <el-button type="primary" :icon="UploadFilled">选择图片</el-button>
      </el-upload>
      <span class="image-list-upload__hint">支持 jpg / png / gif，单张 ≤ {{ maxSizeMb }}MB，保存时统一上传，可拖拽排序</span>
    </div>

    <transition-group v-if="items.length" tag="ul" name="fade" class="image-list-upload__list">
      <li
        v-for="(item, index) in items"
        :key="item.uid"
        class="image-list-upload__item"
        :class="{ 'is-dragging': dragIndex === index, 'is-over': overIndex === index }"
        @dragenter.prevent="overIndex = index"
        @dragover.prevent
        @drop="onDrop(index)"
      >
        <span
          class="image-list-upload__handle"
          draggable="true"
          title="拖拽排序"
          @dragstart="onDragStart(index)"
          @dragend="onDragEnd"
        >
          <el-icon><Rank /></el-icon>
        </span>

        <span class="image-list-upload__index">{{ index + 1 }}</span>

        <el-image
          :src="item.url"
          :preview-src-list="[item.url]"
          preview-teleported
          fit="cover"
          class="image-list-upload__thumb"
        >
          <template #error><el-icon><Picture /></el-icon></template>
        </el-image>

        <el-input
          :model-value="item.name"
          placeholder="表情名称"
          maxlength="30"
          class="image-list-upload__name"
          @update:model-value="(val: string) => rename(index, val)"
        />

        <el-button
          class="image-list-upload__remove"
          link
          type="danger"
          :icon="Close"
          @click="removeAt(index)"
        />
      </li>
    </transition-group>

    <div v-else class="image-list-upload__empty">
      <el-icon><PictureFilled /></el-icon>
      <span>还没有图片，点击上方按钮上传</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onBeforeUnmount, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Close, Picture, PictureFilled, Rank, UploadFilled } from '@element-plus/icons-vue'

// url：已上传的远程地址，或未上传时的本地预览(blob:) 地址；file：待上传的本地文件（保存时才上传）。
export type UploadImageItem = { uid: string; url: string; name: string; file?: File }

const props = withDefaults(
  defineProps<{ modelValue?: UploadImageItem[]; accept?: string; maxSizeMb?: number }>(),
  { accept: 'image/*', maxSizeMb: 5 }
)
const emit = defineEmits<{ 'update:modelValue': [value: UploadImageItem[]] }>()

const items = ref<UploadImageItem[]>(props.modelValue ? [...props.modelValue] : [])
const dragIndex = ref(-1)
const overIndex = ref(-1)
// 本组件创建的 blob 预览地址，卸载/删除时回收，避免内存泄漏
const objectUrls = new Set<string>()

function sync() {
  emit('update:modelValue', [...items.value])
}

function baseName(fileName: string) {
  const dot = fileName.lastIndexOf('.')
  return dot > 0 ? fileName.slice(0, dot) : fileName
}

function revoke(url?: string) {
  if (url && objectUrls.has(url)) {
    URL.revokeObjectURL(url)
    objectUrls.delete(url)
  }
}

// 仅做本地预览与暂存，不上传；真正上传延迟到父级「保存」时执行。
function handlePick(file: File) {
  if (file.size > props.maxSizeMb * 1024 * 1024) {
    ElMessage.error(`「${file.name}」超过 ${props.maxSizeMb}MB`)
    return false
  }
  // 防重：同名且同大小的文件不重复加入
  if (items.value.some((i) => i.file && i.file.name === file.name && i.file.size === file.size)) {
    ElMessage.warning(`「${file.name}」已在列表中，已跳过`)
    return false
  }
  const preview = URL.createObjectURL(file)
  objectUrls.add(preview)
  items.value.push({
    uid: `${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    url: preview,
    name: baseName(file.name),
    file
  })
  sync()
  return false
}

onBeforeUnmount(() => {
  objectUrls.forEach((url) => URL.revokeObjectURL(url))
  objectUrls.clear()
})

function rename(index: number, value: string) {
  const target = items.value[index]
  if (target) {
    target.name = value
    sync()
  }
}

function removeAt(index: number) {
  const [removed] = items.value.splice(index, 1)
  revoke(removed?.url)
  sync()
}

function onDragStart(index: number) {
  dragIndex.value = index
}

function onDragEnd() {
  dragIndex.value = -1
  overIndex.value = -1
}

function onDrop(index: number) {
  const from = dragIndex.value
  if (from < 0 || from === index) {
    onDragEnd()
    return
  }
  const list = [...items.value]
  const [moved] = list.splice(from, 1)
  list.splice(index, 0, moved)
  items.value = list
  sync()
  onDragEnd()
}
</script>

<style scoped>
.image-list-upload {
  display: flex;
  flex-direction: column;
  gap: 12px;
  width: 100%;
}

.image-list-upload__head {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-wrap: wrap;
}

.image-list-upload__hint {
  font-size: 12px;
  color: var(--app-text-tertiary, var(--el-text-color-secondary));
}

.image-list-upload__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 46vh;
  overflow-y: auto;
}

.image-list-upload__item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border: 1px solid var(--app-border-light, var(--el-border-color-lighter));
  border-radius: 10px;
  background: var(--el-bg-color);
  transition: border-color 0.15s, box-shadow 0.15s, transform 0.15s;
}

.image-list-upload__item.is-over {
  border-color: var(--el-color-primary);
  box-shadow: 0 0 0 2px var(--el-color-primary-light-8);
}

.image-list-upload__item.is-dragging {
  opacity: 0.5;
}

.image-list-upload__handle {
  display: flex;
  align-items: center;
  color: var(--app-text-tertiary, var(--el-text-color-placeholder));
  cursor: grab;
}

.image-list-upload__handle:active {
  cursor: grabbing;
}

.image-list-upload__index {
  width: 18px;
  text-align: center;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
  color: var(--el-text-color-secondary);
}

.image-list-upload__thumb {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  border-radius: 8px;
  border: 1px solid var(--app-border-light, var(--el-border-color-lighter));
  background: var(--el-fill-color-light);
  cursor: zoom-in;
}

.image-list-upload__thumb :deep(.el-image__error) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--app-text-tertiary, var(--el-text-color-placeholder));
}

.image-list-upload__name {
  flex: 1 1 auto;
  min-width: 0;
}

.image-list-upload__remove {
  flex-shrink: 0;
}

.image-list-upload__empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 28px 0;
  border: 1px dashed var(--app-border-light, var(--el-border-color));
  border-radius: 10px;
  color: var(--app-text-tertiary, var(--el-text-color-placeholder));
  font-size: 13px;
}

.image-list-upload__empty .el-icon {
  font-size: 28px;
}

.fade-move {
  transition: transform 0.2s ease;
}
</style>
