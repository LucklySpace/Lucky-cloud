<template>
  <div class="executor-panel" v-loading="loading">
    <div class="panel-head">
      <span class="hint">执行器 = 任务里出现过的 appName；在线实例来自 Dubbo 注册中心目录（执行器以自身应用名作 group 暴露 JobHandlerService），无需手工注册。</span>
      <el-button size="small" circle :icon="Refresh" @click="load" />
    </div>
    <el-table :data="rows" size="small" stripe>
      <el-table-column prop="appName" label="执行器(appName)" width="200" />
      <el-table-column label="在线实例" min-width="320">
        <template #default="{ row }">
          <template v-if="!row.discoverable"><el-tag type="warning" size="small">目录不可用</el-tag></template>
          <template v-else-if="row.addresses?.length">
            <el-tag v-for="a in row.addresses" :key="a" size="small" type="success" effect="plain" class="addr">{{ a }}</el-tag>
          </template>
          <el-tag v-else type="info" size="small">无在线实例</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="实例数" width="90"><template #default="{ row }">{{ row.addresses?.length ?? 0 }}</template></el-table-column>
      <el-table-column prop="taskCount" label="任务数" width="90" />
      <el-table-column prop="runningTaskCount" label="运行中" width="90" />
    </el-table>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import { imAdminApi } from '@/api'

interface ExecutorRow { appName: string; addresses: string[]; taskCount: number; runningTaskCount: number; discoverable: boolean }
const loading = ref(false)
const rows = ref<ExecutorRow[]>([])
async function load() {
  loading.value = true
  try {
    rows.value = (await imAdminApi.quartz.executors()) as unknown as ExecutorRow[]
  } finally {
    loading.value = false
  }
}
defineExpose({ reload: load })
onMounted(load)
</script>

<style scoped>
.executor-panel { display: flex; flex-direction: column; gap: 10px; }
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.hint { font-size: 12px; color: var(--el-text-color-secondary); }
.addr { margin: 2px 6px 2px 0; }
</style>
