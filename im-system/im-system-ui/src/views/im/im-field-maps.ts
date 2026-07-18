/**
 * IM 管理列表的枚举字典：value → { label, 标签色 }。
 * 单一口径，与后端状态码对齐；view config 的 enum 列直接引用，避免各页散落硬编码。
 */
export type TagType = 'success' | 'warning' | 'danger' | 'info' | 'primary'
export type EnumMap = Record<string | number, { label: string; type?: TagType }>

/** 通用启停状态：1=正常 0=禁用（用户/群/成员）。 */
export const STATUS_ON_OFF: EnumMap = {
  1: { label: '正常', type: 'success' },
  0: { label: '禁用', type: 'danger' }
}

/** 审批状态：0=待处理 1=已通过 2=已拒绝（入群申请 / 好友申请）。 */
export const APPLY_STATUS: EnumMap = {
  0: { label: '待处理', type: 'warning' },
  1: { label: '已通过', type: 'success' },
  2: { label: '已拒绝', type: 'danger' }
}

/** 启用开关：布尔 / 1·0（表情包 enabled）。 */
export const ENABLED_FLAG: EnumMap = {
  true: { label: '启用', type: 'success' },
  false: { label: '停用', type: 'info' },
  1: { label: '启用', type: 'success' },
  0: { label: '停用', type: 'info' }
}

/** 会话/通话类型：1=单聊 2=群聊。 */
export const CHAT_TYPE: EnumMap = {
  1: { label: '单聊', type: 'info' },
  2: { label: '群聊', type: 'primary' }
}

/** 通话状态：0=已完成 1=未接通 2=异常结束。 */
export const CALL_STATUS: EnumMap = {
  0: { label: '已完成', type: 'success' },
  1: { label: '未接通', type: 'warning' },
  2: { label: '异常结束', type: 'danger' }
}

/** 系统公告状态：1=已发布 0=已下线。 */
export const NOTICE_STATUS: EnumMap = {
  1: { label: '已发布', type: 'success' },
  0: { label: '已下线', type: 'info' }
}

/** 已读状态：1=已读 0=未读（送达回执 / 系统消息）。 */
export const READ_STATUS: EnumMap = {
  1: { label: '已读', type: 'success' },
  0: { label: '未读', type: 'info' }
}

/** 好友关系状态：1=正常 0=已解除 2=已拉黑。 */
export const RELATION_STATUS: EnumMap = {
  1: { label: '正常', type: 'success' },
  0: { label: '已解除', type: 'info' },
  2: { label: '已拉黑', type: 'danger' }
}

/** 群禁言状态：1=禁言中 0=已解除。 */
export const FORBID_STATUS: EnumMap = {
  1: { label: '禁言中', type: 'warning' },
  0: { label: '已解除', type: 'success' }
}

/** 设备状态：1=正常 0=禁用。 */
export const DEVICE_STATUS: EnumMap = {
  1: { label: '正常', type: 'success' },
  0: { label: '禁用', type: 'danger' }
}

/** 会话状态：1=正常 0=关闭 2=异常。 */
export const SESSION_STATUS: EnumMap = {
  1: { label: '正常', type: 'success' },
  0: { label: '已关闭', type: 'info' },
  2: { label: '异常', type: 'danger' }
}

/** 离线消息投递状态：0=待投递 1=已投递 2=投递失败 3=已过期。 */
export const OFFLINE_DELIVERY_STATUS: EnumMap = {
  0: { label: '待投递', type: 'warning' },
  1: { label: '已投递', type: 'success' },
  2: { label: '投递失败', type: 'danger' },
  3: { label: '已过期', type: 'info' }
}

/** Outbox 状态：0=待投递 1=已确认 2=失败 3=死信。 */
export const OUTBOX_STATUS: EnumMap = {
  0: { label: '待投递', type: 'warning' },
  1: { label: '已确认', type: 'success' },
  2: { label: '失败', type: 'danger' },
  3: { label: '死信', type: 'danger' }
}

/** OSS 文件完成状态：1=已完成 0=上传中。 */
export const OSS_FINISH_FLAG: EnumMap = {
  1: { label: '已完成', type: 'success' },
  0: { label: '上传中', type: 'warning' }
}

/** OSS 图片缩略图：true/1=有 false/0=无。 */
export const THUMBNAIL_FLAG: EnumMap = {
  true: { label: '有', type: 'success' },
  false: { label: '无', type: 'info' },
  1: { label: '有', type: 'success' },
  0: { label: '无', type: 'info' }
}

export const PUSH_DEVICE_STATUS: EnumMap = {
  1: { label: '启用', type: 'success' },
  0: { label: '禁用', type: 'info' },
  '-1': { label: '失效', type: 'danger' }
}

export const PUSH_TASK_STATUS: EnumMap = {
  PENDING: { label: '待投递', type: 'warning' },
  DISPATCHING: { label: '投递中', type: 'primary' },
  SENT: { label: '已发送', type: 'success' },
  PARTIAL_SENT: { label: '部分成功', type: 'warning' },
  SKIPPED: { label: '已跳过', type: 'info' },
  FAILED: { label: '失败', type: 'danger' },
  CANCELED: { label: '已取消', type: 'info' }
}

export const PUSH_ATTEMPT_STATUS: EnumMap = {
  SENT: { label: '成功', type: 'success' },
  SKIPPED: { label: '跳过', type: 'info' },
  FAILED: { label: '失败', type: 'danger' },
  INVALID_TOKEN: { label: 'Token 失效', type: 'danger' }
}

export const PUSH_PRIORITY: EnumMap = {
  HIGH: { label: '高', type: 'danger' },
  NORMAL: { label: '普通', type: 'info' }
}
