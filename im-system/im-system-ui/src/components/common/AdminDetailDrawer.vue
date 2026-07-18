<template>
  <el-dialog
    :model-value="modelValue"
    :width="resolvedWidth"
    :class="dialogClasses"
    append-to-body
    :destroy-on-close="destroyOnClose"
    :close-on-click-modal="closeOnClickModal"
    :close-on-press-escape="closeOnPressEscape"
    @update:model-value="emit('update:modelValue', $event)"
    @closed="emit('closed')"
  >
    <template #header>
      <slot name="header">
        <div class="admin-detail-dialog__title-block">
          <h3 class="admin-detail-dialog__title">{{ title }}</h3>
          <p v-if="subtitle" class="admin-detail-dialog__subtitle">{{ subtitle }}</p>
        </div>
      </slot>
    </template>

    <div class="admin-detail-dialog__body">
      <slot />
    </div>

    <template v-if="$slots.footer || showFooter" #footer>
      <slot name="footer">
        <div class="admin-detail-dialog__footer">
          <el-button @click="emit('update:modelValue', false)">{{ closeText }}</el-button>
        </div>
      </slot>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

type DialogSize = 'sm' | 'md' | 'lg' | 'xl'

const DIALOG_SIZE: Record<DialogSize, string> = {
  sm: '420px',
  md: '560px',
  lg: '720px',
  xl: 'min(920px, calc(100vw - 32px))'
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    title?: string
    subtitle?: string
    size?: DialogSize
    width?: string | number
    showFooter?: boolean
    closeText?: string
    destroyOnClose?: boolean
    closeOnClickModal?: boolean
    closeOnPressEscape?: boolean
  }>(),
  {
    title: '',
    subtitle: '',
    size: 'md',
    showFooter: false,
    closeText: '',
    destroyOnClose: true,
    closeOnClickModal: false,
    closeOnPressEscape: true
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  closed: []
}>()

const { t } = useI18n()

const resolvedWidth = computed(() => props.width || DIALOG_SIZE[props.size])
const closeText = computed(() => props.closeText || t('common.close'))
const dialogClasses = computed(() => ['admin-detail-dialog', `admin-detail-dialog--${props.size}`])
</script>

<style lang="scss">
.admin-detail-dialog.el-dialog {
  max-width: calc(100vw - 16px);
  background: var(--app-panel-bg);
}

.admin-detail-dialog .el-dialog__header {
  align-items: flex-start;
  margin-bottom: 0;
  padding: 16px 20px 14px;
  border-bottom: 1px solid var(--app-border-light);
}

.admin-detail-dialog .el-dialog__body {
  min-height: 0;
  padding: 0;
}

.admin-detail-dialog .el-dialog__footer {
  padding: 12px 20px 16px;
  border-top: 1px solid var(--app-border-light);
}

.admin-detail-dialog__title-block {
  min-width: 0;
  padding-right: 28px;
}

.admin-detail-dialog__title {
  margin: 0;
  color: var(--el-text-color-primary);
  font-size: 16px;
  font-weight: 700;
  line-height: 1.4;
}

.admin-detail-dialog__subtitle {
  margin: 4px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.5;
}

.admin-detail-dialog__body {
  max-height: min(70vh, 720px);
  min-height: 0;
  padding: 16px 20px;
  overflow: auto;
}

.admin-detail-dialog__footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>
