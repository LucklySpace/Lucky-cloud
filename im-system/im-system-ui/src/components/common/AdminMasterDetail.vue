<template>
  <div class="admin-master-detail">
    <section class="admin-master-detail__master" :style="{ flexBasis: masterWidth }">
      <slot name="master" />
    </section>
    <section class="admin-master-detail__detail">
      <slot name="detail" />
    </section>
  </div>
</template>

<script setup lang="ts">
withDefaults(defineProps<{ masterWidth?: string }>(), { masterWidth: '420px' })
</script>

<style scoped>
.admin-master-detail {
  display: flex;
  align-items: stretch;
  flex: 1 1 auto;
  gap: 0px;
  min-height: 0;
}

.admin-master-detail__master {
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  min-width: 0;
}

.admin-master-detail__detail {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-width: 0;
}

@media (max-width: 960px) {
  .admin-master-detail {
    flex-direction: column;
  }

  .admin-master-detail__master {
    flex-basis: auto !important;
  }
}
</style>
