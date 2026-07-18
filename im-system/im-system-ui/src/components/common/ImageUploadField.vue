<template>
  <div class="image-upload-field">
    <el-input v-model="inner" :placeholder="placeholder || t('common.uploadHint')" clearable @update:model-value="emitUpdate">
      <template #append>
        <el-upload :show-file-list="false" :before-upload="handleUpload" accept="image/*">
          <el-button :loading="uploading" :icon="UploadFilled">{{ t('common.upload') }}</el-button>
        </el-upload>
      </template>
    </el-input>
    <el-image
      v-if="inner"
      :src="inner"
      :preview-src-list="[inner]"
      preview-teleported
      fit="cover"
      class="image-upload-field__preview"
    >
      <template #error><el-icon><Picture /></el-icon></template>
    </el-image>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { Picture, UploadFilled } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'
import { uploadImageFile } from '@/utils/oss'

const props = defineProps<{ modelValue?: string; placeholder?: string }>()
const emit = defineEmits<{ 'update:modelValue': [value: string] }>()
const { t } = useI18n()

const inner = ref(props.modelValue || '')
const uploading = ref(false)

watch(
  () => props.modelValue,
  (value) => {
    inner.value = value || ''
  }
)

function emitUpdate() {
  emit('update:modelValue', inner.value)
}

async function handleUpload(file: File) {
  uploading.value = true
  try {
    const url = await uploadImageFile(file)
    if (url) {
      inner.value = url
      emitUpdate()
      ElMessage.success(t('common.uploadSuccess'))
    } else {
      ElMessage.error(t('common.uploadNoUrl'))
    }
  } catch {
    ElMessage.error(t('common.uploadFailed'))
  } finally {
    uploading.value = false
  }
  return false
}
</script>

<style scoped>
.image-upload-field {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
}

.image-upload-field__preview {
  width: 72px;
  height: 72px;
  border-radius: 8px;
  border: 1px solid var(--app-border-light);
  background: var(--el-fill-color-light);
  cursor: zoom-in;
}

.image-upload-field__preview :deep(.el-image__error) {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 100%;
  height: 100%;
  color: var(--app-text-tertiary);
}
</style>
