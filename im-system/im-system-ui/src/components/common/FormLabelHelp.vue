<template>
  <span class="form-label-help">
    {{ label }}
    <el-tooltip
      v-if="hint"
      :content="hint"
      placement="top"
      :show-after="200"
      popper-class="page-title__tooltip"
    >
      <button type="button" class="page-title__help" :aria-label="t('common.fieldHelp')" @click.prevent>
        <el-icon :size="14"><QuestionFilled /></el-icon>
      </button>
    </el-tooltip>
  </span>
</template>

<script setup lang="ts">
import { QuestionFilled } from '@element-plus/icons-vue'
import { useI18n } from 'vue-i18n'

defineProps<{
  label: string
  hint?: string
}>()

const { t } = useI18n()
</script>
