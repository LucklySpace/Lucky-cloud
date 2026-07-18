<template>
  <div class="admin-page">
    <PageHeader title="登录记录" description="后台账号登录设备、浏览器、IP 与最近登录统计。" />

    <AdminTableSection>
      <AdminQueryBar>
        <el-col :xs="24" :sm="12" :md="8" :lg="7">
          <el-input v-model="query.keyword" clearable placeholder="用户ID / IP / 设备 / 浏览器" @keyup.enter="loadData" />
        </el-col>
        <el-col :xs="24" :lg="6" class="admin-query-actions">
          <el-button type="primary" :icon="Search" @click="loadData">查询</el-button>
          <el-button :icon="RefreshLeft" @click="reset">重置</el-button>
        </el-col>
      </AdminQueryBar>

      <AdminTablePanel :data="records" v-loading="loading" stripe>
        <el-table-column prop="userId" label="用户ID" width="110" />
        <el-table-column prop="deviceType" label="设备" width="100">
          <template #default="{ row }">
            <el-tag size="small" effect="plain">{{ row.deviceType || '-' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="osName" label="系统" width="120" />
        <el-table-column prop="browserName" label="浏览器" width="120" />
        <el-table-column prop="clientIp" label="最近 IP" width="150" />
        <el-table-column prop="loginCount" label="次数" width="90" />
        <el-table-column prop="lastLoginAt" label="最近登录" min-width="180">
          <template #default="{ row }">{{ formatDateTime(row.lastLoginAt) }}</template>
        </el-table-column>
        <el-table-column prop="firstLoginAt" label="首次登录" min-width="180">
          <template #default="{ row }">{{ formatDateTime(row.firstLoginAt) }}</template>
        </el-table-column>
        <el-table-column prop="userAgent" label="User-Agent" min-width="260" show-overflow-tooltip />
      </AdminTablePanel>

      <AdminTablePagination
        :page-num="page.pageNum"
        :page-size="page.pageSize"
        :total="page.total"
        @page-change="changePage"
        @size-change="changeSize"
      />
    </AdminTableSection>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { RefreshLeft, Search } from '@element-plus/icons-vue'
import AdminQueryBar from '@/components/common/AdminQueryBar.vue'
import AdminTablePanel from '@/components/common/AdminTablePanel.vue'
import AdminTablePagination from '@/components/common/AdminTablePagination.vue'
import AdminTableSection from '@/components/common/AdminTableSection.vue'
import PageHeader from '@/components/common/PageHeader.vue'
import { userApi, type LoginDeviceVO } from '@/api'
import { formatDateTime } from '@/utils/format'
import { normalizePageQuery, normalizePageResult } from '@/utils/pagination'

const query = reactive({ keyword: '' })
const page = reactive({ pageNum: 1, pageSize: 20, total: 0 })
const records = ref<LoginDeviceVO[]>([])
const loading = ref(false)

async function loadData() {
  loading.value = true
  try {
    const result = await userApi.loginDevices({ pageNum: page.pageNum, pageSize: page.pageSize, keyword: query.keyword })
    const normalized = normalizePageResult(result, page)
    records.value = normalized.records
    page.total = normalized.total
  } finally {
    loading.value = false
  }
}

function reset() {
  query.keyword = ''
  page.pageNum = 1
  void loadData()
}

function changePage(value: number) {
  page.pageNum = value
  void loadData()
}

function changeSize(value: number) {
  const next = normalizePageQuery(1, value)
  page.pageNum = next.pageNum
  page.pageSize = next.pageSize
  void loadData()
}

onMounted(loadData)
</script>
