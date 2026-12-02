<template>
  <div class="tpl-map">
    <div v-for="(row, index) in rows" :key="index" class="tpl-row">
      <el-input v-model="row.code" placeholder="通知模板 code，如 verify.code" style="width: 200px" @input="emitRows" />
      <el-input v-model="row.value" :placeholder="valuePlaceholder" style="width: 200px" @input="emitRows" />
      <el-input v-if="withParams" v-model="row.params" placeholder="参数变量顺序，如 code,minutes" style="width: 220px" @input="emitRows" />
      <el-button link type="danger" @click="remove(index)">删除</el-button>
    </div>
    <el-button link type="primary" @click="add">+ 添加映射（{{ valueLabel }}）</el-button>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'

/** 通知模板 code → 厂商模板 映射编辑（阿里云：模板 code；腾讯云：模板 ID + 参数变量顺序）。 */
type Row = { code: string; value: string; params?: string }
const props = defineProps<{ modelValue: Row[]; valueLabel: string; valuePlaceholder?: string; withParams?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [rows: Row[]] }>()
const rows = ref<Row[]>([...props.modelValue])
watch(() => props.modelValue, (v) => { rows.value = [...v] })
function emitRows() { emit('update:modelValue', rows.value) }
function add() { rows.value.push({ code: '', value: '', params: props.withParams ? 'code,minutes' : undefined }); emitRows() }
function remove(i: number) { rows.value.splice(i, 1); emitRows() }
</script>

<style scoped>
.tpl-map { display: flex; flex-direction: column; gap: 6px; width: 100%; }
.tpl-row { display: flex; gap: 8px; align-items: center; }
</style>
