<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'
import { STATUS_ON_OFF } from './im-field-maps'

const statusOptions = [
  { label: '正常', value: 1 },
  { label: '禁用', value: 0 }
]

const config: ImAdminPageConfig = {
  title: 'IM 用户管理',
  description: '管理 IM 账号、资料、状态与登录令牌。',
  tabs: [
    {
      key: 'users',
      label: '用户列表',
      filters: [
        { key: 'keyword', label: '用户ID / 用户名 / 手机' },
        { key: 'status', label: '状态', type: 'select', options: statusOptions }
      ],
      columns: [
        { prop: 'userId', label: '用户ID', width: 160 },
        { prop: 'userName', label: '用户名' },
        { prop: 'mobile', label: '手机号' },
        { prop: 'email', label: '邮箱' },
        { prop: 'userStatus', label: '状态', type: 'enum', map: STATUS_ON_OFF },
        { prop: 'createTime', label: '创建时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.user.page,
      form: {
        idProp: 'userId',
        fields: [
          { prop: 'userName', label: '用户名', required: true },
          { prop: 'mobile', label: '手机号' },
          { prop: 'email', label: '邮箱' },
          { prop: 'userStatus', label: '状态', type: 'select', required: true, default: 1, options: statusOptions }
        ],
        save: imAdminApi.user.update
      },
      removeHandler: (row) => imAdminApi.user.remove(String(row.userId)),
      rowActions: [
        {
          key: 'profile',
          label: '保存资料',
          form: [
            { prop: 'nickname', label: '昵称' },
            { prop: 'avatar', label: '头像URL' }
          ],
          prefill: (row) => ({ nickname: row.nickname, avatar: row.avatar }),
          handler: (row, payload) => imAdminApi.user.updateProfile({ userId: row.userId, ...(payload || {}) })
        },
        { key: 'disable', label: '禁用账号', confirm: '确认禁用该用户？', handler: (row) => imAdminApi.user.status({ userId: row.userId, status: 0 }) },
        { key: 'enable', label: '启用账号', confirm: '确认启用该用户？', handler: (row) => imAdminApi.user.status({ userId: row.userId, status: 1 }) }
      ]
    },
    {
      key: 'tokens',
      label: '登录令牌',
      filters: [{ key: 'userId', label: '用户ID' }, { key: 'deviceId', label: '设备ID' }],
      columns: [
        { prop: 'tokenId', label: '令牌ID', width: 160 },
        { prop: 'userId', label: '用户ID', width: 160 },
        { prop: 'deviceId', label: '设备ID' },
        { prop: 'clientIp', label: '客户端IP' },
        { prop: 'issuedAt', label: '签发时间', type: 'datetime', width: 180 },
        { prop: 'accessExpiresAt', label: '过期时间', type: 'datetime', width: 180 },
        { prop: 'revokedAt', label: '撤销时间', type: 'datetime', width: 180 }
      ],
      loader: imAdminApi.user.tokens,
      rowActions: [{ key: 'revoke', label: '撤销令牌', confirm: '确认撤销该令牌？', handler: (row) => imAdminApi.user.revokeToken({ id: row.tokenId }) }]
    }
  ]
}
</script>
