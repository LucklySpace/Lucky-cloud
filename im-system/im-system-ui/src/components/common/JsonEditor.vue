<template>
  <el-input
    v-model="content"
    type="textarea"
    :rows="rows"
    class="code-font"
    :placeholder="placeholder"
    :readonly="readonly"
    @input="emitValue"
  />
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    modelValue?: string
    rows?: number
    placeholder?: string
    readonly?: boolean
  }>(),
  {
    modelValue: '{}',
    rows: 6,
    placeholder: '{}',
    readonly: false
  }
)

const emit = defineEmits<{
  'update:modelValue': [value: string]
}>()

const content = ref(props.modelValue)

watch(
  () => props.modelValue,
  (value) => {
    content.value = value || '{}'
  }
)

function emitValue() {
  emit('update:modelValue', content.value)
}
</script>
