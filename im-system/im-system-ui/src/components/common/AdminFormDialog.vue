<!--
  管理后台通用表单弹窗：按内容自适应高度，超出视口时内容区滚动；支持尺寸/密度/滚动模式预设。
-->
<template>
  <el-dialog
    :model-value="modelValue"
    :title="titleHint ? undefined : title"
    :width="resolvedWidth"
    :class="dialogClasses"
    :style="dialogStyle"
    align-center
    append-to-body
    :destroy-on-close="destroyOnClose"
    :close-on-click-modal="closeOnClickModal"
    :close-on-press-escape="closeOnPressEscape"
    lock-scroll
    @update:model-value="onVisibleChange"
    @closed="emit('closed')"
  >
    <template v-if="titleHint" #header>
      <div class="admin-form-dialog__title-row">
        <span class="el-dialog__title">{{ title }}</span>
        <el-tooltip
          :content="titleHint"
          placement="top"
          :show-after="200"
          popper-class="page-title__tooltip"
        >
          <button type="button" class="page-title__help" :aria-label="t('common.fieldHelp')" @click.prevent>
            <el-icon :size="14"><QuestionFilled /></el-icon>
          </button>
        </el-tooltip>
      </div>
    </template>

    <div class="admin-form-dialog__scroll">
      <slot />
    </div>

    <template v-if="showFooter" #footer>
      <slot name="footer">
        <div class="admin-form-dialog__footer">
          <el-button @click="handleCancel">{{ cancelLabel }}</el-button>
          <el-button v-if="showConfirm" type="primary" :loading="loading" :disabled="confirmDisabled" @click="emit('confirm')">
            {{ confirmLabel }}
          </el-button>
        </div>
      </slot>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { QuestionFilled } from '@element-plus/icons-vue'
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

/** 预设宽度：小表单 / 标准 / 宽表单 / 大表单 / 表格类 */
export type AdminDialogSize = 'sm' | 'md' | 'lg' | 'xl' | 'table'

/** 内容区布局：fit 随内容增高；scroll 固定可滚动视口（表格/大段 JSON） */
export type AdminDialogBodyMode = 'fit' | 'scroll'

/** 视觉密度 */
export type AdminDialogDensity = 'default' | 'compact'

const SIZE_WIDTH: Record<AdminDialogSize, string> = {
  sm: '480px',
  md: '640px',
  lg: '760px',
  xl: '880px',
  table: 'min(960px, calc(100vw - 32px))'
}

/** scroll 模式下内容区最大高度（仅上限，不撑满） */
const SIZE_SCROLL_MAX: Record<AdminDialogSize, string> = {
  sm: 'min(50vh, calc(100dvh - 200px))',
  md: 'min(58vh, calc(100dvh - 200px))',
  lg: 'min(65vh, calc(100dvh - 200px))',
  xl: 'min(70vh, calc(100dvh - 200px))',
  table: 'min(72vh, calc(100dvh - 180px))'
}

const props = withDefaults(
  defineProps<{
    modelValue: boolean
    title: string
    /** 标题旁问号提示（如表单级说明） */
    titleHint?: string
    /** 固定宽度，优先级高于 size */
    width?: string | number
    size?: AdminDialogSize
    /** 内容区布局；未指定时 sm/md 为 fit，lg/xl/table 为 scroll */
    bodyMode?: AdminDialogBodyMode
    /** scroll 模式内容区 max-height，覆盖 size 预设 */
    bodyMaxHeight?: string
    density?: AdminDialogDensity
    /** @deprecated 使用 density="compact" */
    compact?: boolean
    loading?: boolean
    /** 禁用确认按钮（如内容未就绪时） */
    confirmDisabled?: boolean
    showFooter?: boolean
    showConfirm?: boolean
    confirmText?: string
    cancelText?: string
    destroyOnClose?: boolean
    closeOnClickModal?: boolean
    closeOnPressEscape?: boolean
  }>(),
  {
    size: 'md',
    density: undefined,
    compact: false,
    loading: false,
    showFooter: true,
    showConfirm: true,
    destroyOnClose: true,
    closeOnClickModal: false,
    closeOnPressEscape: true
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  confirm: []
  closed: []
}>()

const { t } = useI18n()

const resolvedDensity = computed<AdminDialogDensity>(() => {
  if (props.compact) return 'compact'
  if (props.density) return props.density
  if (props.size === 'sm') return 'compact'
  return 'default'
})

const resolvedBodyMode = computed<AdminDialogBodyMode>(() => {
  if (props.bodyMode) return props.bodyMode
  if (props.size === 'sm' || props.size === 'md') return 'fit'
  return 'scroll'
})

const resolvedWidth = computed(() => {
  if (props.width != null && props.width !== '') {
    return props.width
  }
  return SIZE_WIDTH[props.size]
})

const dialogClasses = computed(() => [
  'admin-form-dialog',
  `admin-form-dialog--${props.size}`,
  `admin-form-dialog--${resolvedBodyMode.value}`,
  `admin-form-dialog--${resolvedDensity.value}`
])

const dialogStyle = computed(() => {
  const scrollMax =
    props.bodyMaxHeight ??
    (resolvedBodyMode.value === 'scroll' ? SIZE_SCROLL_MAX[props.size] : undefined)
  return scrollMax ? { '--admin-dialog-scroll-max-h': scrollMax } : undefined
})

const confirmLabel = computed(() => props.confirmText || t('common.save'))
const cancelLabel = computed(() => props.cancelText || t('common.cancel'))

function onVisibleChange(value: boolean) {
  emit('update:modelValue', value)
}

function handleCancel() {
  emit('update:modelValue', false)
}
</script>

<style lang="scss" scoped>
.admin-form-dialog__footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}
</style>

<style lang="scss">
/* overlay：align-center 时 EP 为 display:flex，需居中且禁止子项纵向拉伸 */
.el-overlay-dialog:has(.admin-form-dialog) {
  display: flex !important;
  align-items: center;
  justify-content: center;
  padding: var(--admin-dialog-margin, 24px);
  box-sizing: border-box;
}

.admin-form-dialog.el-dialog {
  --admin-dialog-chrome-h: 132px;
  display: flex;
  flex-direction: column;
  align-self: center;
  height: auto;
  max-height: min(90vh, calc(100dvh - var(--admin-dialog-margin, 24px) * 2));
  margin: 0 auto !important;
  padding: 0;
  width: min(var(--el-dialog-width, 640px), calc(100vw - 32px)) !important;
  overflow: hidden;
}

.admin-form-dialog .el-dialog__header {
  flex-shrink: 0;
  margin-right: 0;
  padding: 16px 20px 12px;
  border-bottom: 1px solid var(--app-border-light);
}

.admin-form-dialog .el-dialog__title {
  font-size: 16px;
  font-weight: 600;
  line-height: 1.4;
}

.admin-form-dialog__title-row {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding-right: 32px;
}

/* 高于 index.scss 中 .el-dialog:not(.is-fullscreen) .el-dialog__body { overflow: auto }，避免与内层 __scroll 双滚动条 */
.el-dialog.admin-form-dialog:not(.is-fullscreen) .el-dialog__body {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-height: 0;
  padding: 16px 20px;
  overflow: hidden;
}

.admin-form-dialog .el-dialog__footer {
  flex-shrink: 0;
  padding: 12px 20px 16px;
  border-top: 1px solid var(--app-border-light);
}

.admin-form-dialog__scroll {
  flex: 1 1 auto;
  min-height: 0;
  overflow-x: hidden;
  overflow-y: auto;
  overscroll-behavior: contain;
}

/* fit：高度随内容；接近视口上限时仅本层滚动 */
.admin-form-dialog--fit .admin-form-dialog__scroll {
  flex: 0 1 auto;
  max-height: min(
    calc(90vh - var(--admin-dialog-chrome-h)),
    calc(100dvh - var(--admin-dialog-margin, 24px) * 2 - var(--admin-dialog-chrome-h))
  );
}

/* scroll：长表单 / 表格类弹窗，内容区有明确上限 */
.admin-form-dialog--scroll .admin-form-dialog__scroll {
  max-height: var(--admin-dialog-scroll-max-h, min(65vh, calc(100dvh - 200px)));
}

.admin-form-dialog--compact .el-dialog__header {
  padding: 12px 16px 8px;
}

.admin-form-dialog--compact .el-dialog__body {
  padding: 10px 16px 12px;
}

.admin-form-dialog--compact .el-dialog__footer {
  padding: 8px 16px 12px;
}

.admin-form-dialog--compact .admin-form-dialog__scroll .el-form-item {
  margin-bottom: 10px;
}

.admin-form-dialog__scroll::-webkit-scrollbar {
  width: 6px;
}

.admin-form-dialog__scroll::-webkit-scrollbar-thumb {
  border-radius: 3px;
  background: var(--app-border);
}

.admin-form-dialog__scroll .el-checkbox-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px 16px;
  max-width: 100%;
}

@media (max-width: 768px) {
  .el-overlay-dialog:has(.admin-form-dialog) {
    padding: 12px;
  }

  .admin-form-dialog.el-dialog {
    max-height: min(92vh, calc(100dvh - 24px));
  }
}
</style>
