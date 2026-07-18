<template>
  <el-dialog v-model="visible" :title="title" width="560px" append-to-body class="user-profile-dialog">
    <div v-loading="loading" class="user-profile">
      <div v-if="user" class="user-profile__head">
        <el-avatar :size="52" :src="avatar" class="user-profile__avatar">{{ (user.userName || '?').slice(0, 1) }}</el-avatar>
        <div class="user-profile__title">
          <div class="user-profile__name">{{ user.userName || '未命名用户' }}</div>
          <div class="user-profile__id">用户 ID：{{ user.userId }}</div>
        </div>
      </div>
      <div v-if="user" class="user-profile__grid">
        <div class="user-profile__item">
          <span class="user-profile__label">昵称</span>
          <strong class="user-profile__value">{{ profile?.name || '-' }}</strong>
        </div>
        <div class="user-profile__item">
          <span class="user-profile__label">手机号</span>
          <strong class="user-profile__value">{{ user.mobile || '-' }}</strong>
        </div>
        <div class="user-profile__item">
          <span class="user-profile__label">邮箱</span>
          <strong class="user-profile__value">{{ user.email || '-' }}</strong>
        </div>
        <div class="user-profile__item">
          <span class="user-profile__label">状态</span>
          <strong class="user-profile__value">
            <el-tag :type="user.userStatus === 1 ? 'success' : 'info'" effect="light" round>
              {{ user.userStatus === 1 ? '正常' : '禁用' }}
            </el-tag>
          </strong>
        </div>
        <div class="user-profile__item user-profile__item--wide">
          <span class="user-profile__label">最近登录</span>
          <strong class="user-profile__value">{{ formatDateTime(user.lastLoginTime) }}</strong>
        </div>
      </div>
      <el-empty v-else-if="!loading" description="未找到该用户" :image-size="60" />
    </div>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { imAdminApi } from '@/api'
import { formatDateTime } from '@/utils/format'

type UserRow = {
  userId?: string | number
  userName?: string
  mobile?: string
  email?: string
  userStatus?: number
  lastLoginTime?: string
}
type ProfileRow = { name?: string; avatar?: string }

const props = defineProps<{ modelValue: boolean; userId?: string | number | null }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v)
})

const loading = ref(false)
const user = ref<UserRow | null>(null)
const profile = ref<ProfileRow | null>(null)

const title = computed(() => (user.value?.userName ? `用户资料 · ${user.value.userName}` : '用户资料'))
const avatar = computed(() => profile.value?.avatar || '')

watch(
  () => [props.modelValue, props.userId] as const,
  async ([open, id]) => {
    if (!open || id === null || id === undefined || id === '') return
    loading.value = true
    user.value = null
    profile.value = null
    try {
      const [u, p] = await Promise.allSettled([imAdminApi.user.detail(id), imAdminApi.user.profile(id)])
      if (u.status === 'fulfilled') user.value = u.value as UserRow
      if (p.status === 'fulfilled') profile.value = p.value as ProfileRow
    } finally {
      loading.value = false
    }
  }
)
</script>

<style scoped>
.user-profile-dialog :deep(.el-dialog__header) {
  padding: 18px 22px 14px;
  border-bottom: 1px solid var(--app-border-light, var(--el-border-color-lighter));
}

.user-profile-dialog :deep(.el-dialog__title) {
  font-size: 18px;
  font-weight: 700;
  color: var(--app-text, var(--el-text-color-primary));
}

.user-profile-dialog :deep(.el-dialog__body) {
  padding: 18px 22px 22px;
}

.user-profile {
  min-height: 180px;
}

.user-profile__head {
  display: flex;
  align-items: center;
  gap: 14px;
  margin-bottom: 16px;
  padding-bottom: 16px;
  border-bottom: 1px solid var(--app-border-light, var(--el-border-color-lighter));
}

.user-profile__avatar {
  flex-shrink: 0;
  font-size: 18px;
  font-weight: 700;
}

.user-profile__name {
  font-size: 18px;
  font-weight: 700;
  line-height: 1.3;
  color: var(--app-text, var(--el-text-color-primary));
}

.user-profile__id {
  margin-top: 4px;
  font-size: 13px;
  color: var(--app-text-secondary, var(--el-text-color-secondary));
}

.user-profile__grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.user-profile__item {
  min-width: 0;
  padding: 12px 14px;
  border: 1px solid var(--app-border-light, var(--el-border-color-lighter));
  border-radius: 8px;
  background: var(--el-fill-color-extra-light);
}

.user-profile__item--wide {
  grid-column: 1 / -1;
}

.user-profile__label {
  display: block;
  margin-bottom: 6px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}

.user-profile__value {
  display: block;
  min-height: 22px;
  overflow: hidden;
  color: var(--app-text, var(--el-text-color-primary));
  font-size: 15px;
  font-weight: 600;
  line-height: 1.45;
  text-overflow: ellipsis;
  white-space: nowrap;
}

@media (max-width: 768px) {
  .user-profile__grid {
    grid-template-columns: 1fr;
  }

  .user-profile__item--wide {
    grid-column: auto;
  }
}
</style>
