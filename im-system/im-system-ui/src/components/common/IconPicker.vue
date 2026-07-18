<template>
  <el-popover
    v-model:visible="popoverVisible"
    placement="bottom-start"
    :width="420"
    trigger="click"
    persistent
    popper-class="icon-picker-popover"
    :disabled="disabled"
    @show="onShow"
  >
    <template #reference>
      <div
        class="icon-picker__trigger"
        :class="{ 'is-disabled': disabled, 'is-empty': !modelValue }"
        role="button"
        tabindex="0"
      >
        <el-icon v-if="modelValue" class="icon-picker__selected">
          <component :is="resolveElementPlusIcon(modelValue)" />
        </el-icon>
        <span class="icon-picker__text">
          {{ modelValue || placeholder || t('page.menuManage.iconPlaceholder') }}
        </span>
        <el-icon v-if="modelValue && clearable && !disabled" class="icon-picker__clear" @click.stop="clear">
          <CircleClose />
        </el-icon>
      </div>
    </template>

    <div class="icon-picker__panel">
      <el-input
        v-model="keyword"
        :placeholder="t('page.menuManage.iconSearch')"
        clearable
        class="icon-picker__search"
      >
        <template #prefix>
          <el-icon><Search /></el-icon>
        </template>
      </el-input>
      <el-scrollbar max-height="280px" class="icon-picker__grid-wrap">
        <div class="icon-picker__grid">
          <button
            v-for="name in filteredIcons"
            :key="name"
            type="button"
            class="icon-picker__item"
            :class="{ 'is-active': modelValue === name }"
            :title="name"
            @click="select(name)"
          >
            <el-icon><component :is="resolveElementPlusIcon(name)" /></el-icon>
            <span>{{ name }}</span>
          </button>
        </div>
        <el-empty v-if="filteredIcons.length === 0" :description="t('common.noData')" :image-size="56" />
      </el-scrollbar>
    </div>
  </el-popover>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { useI18n } from 'vue-i18n'
import { CircleClose, Search } from '@element-plus/icons-vue'
import { ELEMENT_PLUS_ICON_NAMES, resolveElementPlusIcon } from '@/utils/element-plus-icons'

const props = withDefaults(
  defineProps<{
    modelValue?: string
    placeholder?: string
    disabled?: boolean
    clearable?: boolean
  }>(),
  {
    modelValue: '',
    disabled: false,
    clearable: true
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const { t } = useI18n()
const popoverVisible = ref(false)
const keyword = ref('')

const filteredIcons = computed(() => {
  const q = keyword.value.trim().toLowerCase()
  if (!q) {
    return ELEMENT_PLUS_ICON_NAMES
  }
  return ELEMENT_PLUS_ICON_NAMES.filter((name) => name.toLowerCase().includes(q))
})

function onShow() {
  keyword.value = ''
}

function select(name: string) {
  emit('update:modelValue', name)
  popoverVisible.value = false
}

function clear() {
  emit('update:modelValue', '')
}
</script>

<style scoped lang="scss">
.icon-picker__trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-height: 32px;
  padding: 0 11px;
  border: 1px solid var(--el-border-color);
  border-radius: var(--el-border-radius-base);
  background: var(--el-fill-color-blank);
  cursor: pointer;
  transition: border-color 0.2s;

  &:hover:not(.is-disabled) {
    border-color: var(--el-color-primary);
  }

  &.is-disabled {
    cursor: not-allowed;
    color: var(--el-text-color-placeholder);
    background: var(--el-fill-color-light);
  }

  &.is-empty .icon-picker__text {
    color: var(--el-text-color-placeholder);
  }
}

.icon-picker__selected {
  font-size: 18px;
  color: var(--el-color-primary);
}

.icon-picker__text {
  flex: 1;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
}

.icon-picker__clear {
  color: var(--el-text-color-secondary);

  &:hover {
    color: var(--el-color-danger);
  }
}

.icon-picker__search {
  margin-bottom: 12px;
}

.icon-picker__grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.icon-picker__item {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 8px 4px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  cursor: pointer;
  color: var(--el-text-color-regular);
  transition: all 0.15s;

  .el-icon {
    font-size: 18px;
  }

  span {
    width: 100%;
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    font-size: 11px;
    text-align: center;
  }

  &:hover {
    border-color: var(--el-border-color);
    background: var(--el-fill-color-light);
  }

  &.is-active {
    border-color: var(--el-color-primary-light-5);
    background: var(--el-color-primary-light-9);
    color: var(--el-color-primary);
  }
}
</style>
