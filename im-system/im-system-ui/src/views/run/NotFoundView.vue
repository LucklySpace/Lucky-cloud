<template>
  <div class="admin-page not-found">
    <el-result icon="warning" title="404" :sub-title="t('notFound.subTitle')">
      <template #extra>
        <el-button type="primary" @click="$router.push({ name: 'Dashboard' })">{{ t('notFound.backHome') }}</el-button>
      </template>
    </el-result>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from 'vue-i18n'

const { t } = useI18n()
</script>
