<template>
  <el-popover
    v-model:visible="popoverVisible"
    placement="top-start"
    :width="560"
    trigger="click"
    persistent
    teleported
    :offset="8"
    :show-arrow="false"
    :popper-options="popperOptions"
    popper-class="cron-picker-popover"
    :disabled="disabled"
    @show="onShow"
  >
    <template #reference>
      <el-input
        :model-value="modelValue"
        readonly
        :disabled="disabled"
        :placeholder="placeholder || t('page.schedulerManage.cronPickerPlaceholder')"
        class="cron-picker__input"
        :class="{ 'is-disabled': disabled }"
      >
        <template #suffix>
          <el-icon class="cron-picker__icon"><Clock /></el-icon>
        </template>
      </el-input>
    </template>

    <div class="cron-picker__panel">
      <div>
        <div class="cron-picker__title">{{ t('page.schedulerManage.cronPickerTitle') }}</div>
      </div>
      <CronEditor :key="editorKey" v-model="draft" />
      <div class="cron-picker__footer">
        <el-button size="small" @click="cancel">{{ t('common.cancel') }}</el-button>
        <el-button size="small" type="primary" :disabled="!draft.trim() || !!draftError" @click="confirm">
          {{ t('common.confirm') }}
        </el-button>
      </div>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { Clock } from '@element-plus/icons-vue'
import CronEditor from '@/components/common/CronEditor.vue'
import { isValidQuartzCron } from '@/utils/cron'

const props = withDefaults(
  defineProps<{
    modelValue?: string
    placeholder?: string
    disabled?: boolean
  }>(),
  {
    modelValue: '',
    disabled: false
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const { t } = useI18n()

const popoverVisible = ref(false)
const draft = ref('')
const editorKey = ref(0)
const popperOptions = {
  strategy: 'fixed',
  modifiers: [
    {
      name: 'preventOverflow',
      options: {
        boundary: 'viewport',
        padding: 12
      }
    },
    {
      name: 'flip',
      options: {
        fallbackPlacements: ['top-start']
      }
    }
  ]
}

const draftError = computed(() => {
  if (!draft.value.trim()) return t('page.schedulerManage.cronInvalid')
  return isValidQuartzCron(draft.value) ? '' : t('page.schedulerManage.cronInvalid')
})

function onShow() {
  draft.value = props.modelValue || '0 0/15 * * * ?'
  editorKey.value += 1
}

function confirm() {
  if (draftError.value) return
  emit('update:modelValue', draft.value.trim())
  popoverVisible.value = false
}

function cancel() {
  popoverVisible.value = false
}
</script>

<style scoped lang="scss">
.cron-picker__input {
  width: 100%;
}

.cron-picker__input :deep(.el-input__wrapper) {
  cursor: pointer;
}

.cron-picker__input :deep(.el-input__inner) {
  cursor: pointer;
}

.cron-picker__input.is-disabled :deep(.el-input__wrapper) {
  cursor: not-allowed;
}

.cron-picker__icon {
  color: var(--app-text-tertiary);
}

.cron-picker__panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: min(560px, calc(100vh - 96px));
  overflow-y: auto;
  overscroll-behavior: contain;
}

.cron-picker__title {
  color: var(--app-text);
  font-size: 14px;
  font-weight: 600;
  line-height: 1.4;
}

.cron-picker__footer {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  padding-top: 10px;
  border-top: 1px solid var(--app-border-light);
}

.cron-picker__footer :deep(.el-button) {
  height: 32px;
  min-height: 32px;
  padding: 8px 15px;
  font-size: 14px;
  line-height: 1;
}
</style>

<style lang="scss">
.cron-picker-popover.el-popover.el-popper {
  width: min(560px, calc(100vw - 32px)) !important;
  padding: 12px 14px;
  overflow: hidden;
}

.cron-picker-popover .cron-editor {
  gap: 10px;
}

.cron-picker-popover .cron-editor__modes .el-radio-button__inner {
  padding: 0 12px;
}

.cron-picker-popover .el-select__popper,
.cron-picker-popover .el-picker__popper {
  z-index: calc(var(--el-index-popper) + 1);
}

@media (max-width: 768px) {
  .cron-picker-popover.el-popover.el-popper {
    width: calc(100vw - 24px) !important;
  }
}
</style>
