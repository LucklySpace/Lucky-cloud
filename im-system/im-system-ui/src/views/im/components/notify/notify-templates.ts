import type { AdminRecord } from '@/api'
import { imAdminApi } from '@/api'
import type { TabConfig } from '@/features/im/admin-data/types'
import { ENABLED_FLAG } from '@/views/im/im-field-maps'

export type NotifyChannel = 'PUSH' | 'SMS' | 'EMAIL' | 'INBOX'

const CATEGORY_OPTIONS = ['MESSAGE', 'AT_MESSAGE', 'CALL', 'FRIEND', 'GROUP', 'SYSTEM', 'BUSINESS', 'SECURITY', 'CUSTOM'].map(
  (value) => ({ label: value, value })
)
const CONTENT_TYPE_OPTIONS = ['TEXT', 'HTML'].map((value) => ({ label: value, value }))

/**
 * 「通知模板」tab（按渠道过滤）：SMS/EMAIL 管理页与推送页共用同一套模板 CRUD（表在 im_push_template，
 * 键 (templateCode, channel, locale)），这里只是把渠道固定并挂上「预览 / 测试发送」行操作。
 */
export function buildTemplateTab(
  channel: NotifyChannel,
  hooks: { onPreview: (row: AdminRecord) => void; onTestSend: (row: AdminRecord) => void }
): TabConfig {
  const isEmail = channel === 'EMAIL'
  return {
    key: 'templates',
    label: '模板',
    filters: [
      { key: 'templateCode', label: '模板编码' },
      { key: 'locale', label: '语言' }
    ],
    columns: [
      { prop: 'templateCode', label: '模板编码', width: 170 },
      { prop: 'locale', label: '语言', width: 90 },
      { prop: 'category', label: '分类', width: 110 },
      ...(channel === 'SMS' ? [] : [{ prop: 'titleTemplate', label: isEmail ? '主题' : '标题', width: 180 }]),
      { prop: 'bodyTemplate', label: '正文', width: 260 },
      ...(isEmail ? [{ prop: 'contentType', label: '正文类型', width: 90 }] : []),
      { prop: 'variables', label: '变量', width: 150 },
      { prop: 'status', label: '状态', type: 'enum', map: ENABLED_FLAG, width: 80 },
      { prop: 'updateTime', label: '更新时间', type: 'datetime', width: 170 }
    ],
    loader: (query) => imAdminApi.push.templates({ ...query, channel }),
    form: {
      idProp: 'id',
      creatable: true,
      createLabel: '新建模板',
      fields: [
        { prop: 'templateCode', label: '模板编码', required: true, placeholder: 'verify.code', disabledOnEdit: true },
        { prop: 'locale', label: '语言', required: true, default: 'zh-CN', placeholder: 'zh-CN' },
        { prop: 'category', label: '分类', type: 'select', required: true, default: 'SYSTEM', options: CATEGORY_OPTIONS },
        ...(channel === 'SMS'
          ? []
          : [{ prop: 'titleTemplate', label: isEmail ? '主题' : '标题', placeholder: '支持 {key} 占位符' }]),
        { prop: 'bodyTemplate', label: '正文', type: 'textarea' as const, required: true, placeholder: '支持 {key} / ${key} / {{key}} 占位符' },
        ...(isEmail
          ? [{ prop: 'contentType', label: '正文类型', type: 'select' as const, default: 'TEXT', options: CONTENT_TYPE_OPTIONS }]
          : []),
        { prop: 'variables', label: '变量清单', placeholder: '["code","minutes"]' },
        { prop: 'previewSensitive', label: '敏感预览', type: 'switch' as const, default: false },
        { prop: 'status', label: '启用', type: 'switch' as const, default: true }
      ],
      save: (payload) =>
        imAdminApi.push.templateSave({
          ...payload,
          channel,
          contentType: payload.contentType || 'TEXT',
          status: payload.status === false || payload.status === 0 ? 0 : 1
        })
    },
    removeHandler: (row) => imAdminApi.push.templateRemove(String(row.id)),
    rowActions: [
      { key: 'preview', label: '预览', handler: async (row) => hooks.onPreview(row) },
      { key: 'testSend', label: '测试发送', handler: async (row) => hooks.onTestSend(row) }
    ]
  }
}
