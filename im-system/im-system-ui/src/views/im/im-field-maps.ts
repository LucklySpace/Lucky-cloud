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

/** 群状态：-1=已删除 0=已封禁/停用 1=正常 2=已合并。 */
export const GROUP_STATUS: EnumMap = {
  '-1': { label: '已删除', type: 'danger' },
  0: { label: '已封禁', type: 'danger' },
  1: { label: '正常', type: 'success' },
  2: { label: '已合并', type: 'info' }
}

/** 群角色：0=普通成员 1=群主 2=群管理员。 */
export const GROUP_ROLE: EnumMap = {
  0: { label: '普通成员', type: 'info' },
  1: { label: '群主', type: 'warning' },
  2: { label: '群管理员', type: 'primary' }
}

/** 群成员状态：1=正常 2=已退出 3=已踢出 4=后台移除 5=已封禁。 */
export const GROUP_MEMBER_STATUS: EnumMap = {
  1: { label: '正常', type: 'success' },
  2: { label: '已退出', type: 'info' },
  3: { label: '已踢出', type: 'warning' },
  4: { label: '后台移除', type: 'danger' },
  5: { label: '已封禁', type: 'danger' }
}

/** 群权限布尔：1/true=允许，0/false=禁止。 */
export const GROUP_ALLOW_FLAG: EnumMap = {
  1: { label: '允许', type: 'success' },
  0: { label: '禁止', type: 'danger' },
  true: { label: '允许', type: 'success' },
  false: { label: '禁止', type: 'danger' }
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

/** 内容审核状态：0=待审核 1=通过 2=拒绝 3=忽略。 */
export const REVIEW_STATUS: EnumMap = {
  0: { label: '待审核', type: 'warning' },
  1: { label: '通过', type: 'success' },
  2: { label: '拒绝', type: 'danger' },
  3: { label: '已忽略', type: 'info' }
}

/** 内容审核风险等级：1=低 2=中 3=高 4=严重。 */
export const REVIEW_RISK_LEVEL: EnumMap = {
  1: { label: '低', type: 'info' },
  2: { label: '中', type: 'warning' },
  3: { label: '高', type: 'danger' },
  4: { label: '严重', type: 'danger' }
}

/** 内容审核处置动作：1=仅记录 2=拦截 3=替换 4=封禁。 */
export const REVIEW_ACTION_TYPE: EnumMap = {
  1: { label: '仅记录', type: 'info' },
  2: { label: '拦截', type: 'warning' },
  3: { label: '替换', type: 'primary' },
  4: { label: '封禁', type: 'danger' }
}

/** 内容审核类型：1=AI 2=图片 3=视频。 */
export const REVIEW_TYPE: EnumMap = {
  1: { label: 'AI 审核', type: 'primary' },
  2: { label: '图片审核', type: 'warning' },
  3: { label: '视频审核', type: 'danger' }
}

/** 内容类型：1=文本 2=图片 3=视频 4=语音 5=文件。 */
export const REVIEW_CONTENT_TYPE: EnumMap = {
  1: { label: '文本', type: 'info' },
  2: { label: '图片', type: 'warning' },
  3: { label: '视频', type: 'danger' },
  4: { label: '语音', type: 'primary' },
  5: { label: '文件', type: 'info' }
}

/** LiveKit 房间类型：1=会议 2=直播 3=屏幕共享。 */
export const LIVEKIT_ROOM_TYPE: EnumMap = {
  1: { label: '会议', type: 'primary' },
  2: { label: '直播', type: 'success' },
  3: { label: '屏幕共享', type: 'info' }
}

/** LiveKit 房间状态：0=未开始 1=进行中 2=已结束 3=异常。 */
export const LIVEKIT_ROOM_STATUS: EnumMap = {
  0: { label: '未开始', type: 'info' },
  1: { label: '进行中', type: 'success' },
  2: { label: '已结束', type: 'info' },
  3: { label: '异常', type: 'danger' }
}

/** LiveKit 录制状态：0=未录制 1=录制中 2=已完成 3=失败。 */
export const LIVEKIT_RECORDING_STATUS: EnumMap = {
  0: { label: '未录制', type: 'info' },
  1: { label: '录制中', type: 'primary' },
  2: { label: '已完成', type: 'success' },
  3: { label: '失败', type: 'danger' }
}

/** 风控处置动作：1=记录 2=验证码 3=限流 4=封禁。 */
export const RISK_ACTION_TYPE: EnumMap = {
  1: { label: '记录', type: 'info' },
  2: { label: '验证码', type: 'warning' },
  3: { label: '限流', type: 'primary' },
  4: { label: '封禁', type: 'danger' }
}

/** IP 规则类型：1=黑名单 2=白名单。 */
export const RISK_IP_TYPE: EnumMap = {
  1: { label: '黑名单', type: 'danger' },
  2: { label: '白名单', type: 'success' }
}

/** 用户封禁类型：1=登录 2=发言 3=建群 4=上传。 */
export const RISK_BAN_TYPE: EnumMap = {
  1: { label: '登录', type: 'danger' },
  2: { label: '发言', type: 'warning' },
  3: { label: '建群', type: 'primary' },
  4: { label: '上传', type: 'info' }
}

/** 在线风控决策场景，与 im-risk-rpc-api 保持一致。 */
export const RISK_SCENE: EnumMap = {
  LOGIN: { label: '登录', type: 'primary' },
  SMS_SEND: { label: '短信发送', type: 'warning' },
  MESSAGE_SEND: { label: '消息发送', type: 'primary' },
  FRIEND_REQUEST: { label: '好友申请', type: 'info' },
  GROUP_CREATE: { label: '创建群组', type: 'warning' },
  GROUP_INVITE: { label: '邀请入群', type: 'warning' },
  FILE_UPLOAD: { label: '文件上传', type: 'info' },
  CALL_START: { label: '发起通话', type: 'primary' },
  REPORT_SUBMIT: { label: '提交举报', type: 'warning' }
}

export const RISK_DIMENSION: EnumMap = {
  USER: { label: '用户' }, ACCOUNT: { label: '账号' }, DEVICE: { label: '设备' }, IP: { label: 'IP' },
  TARGET: { label: '目标' }, USER_TARGET: { label: '用户 + 目标' }, USER_CONTENT: { label: '用户 + 内容指纹' }
}

export const RISK_PROFILE_TYPE: EnumMap = {
  USER: { label: '账号' }, DEVICE: { label: '设备' }, IP: { label: 'IP' }, GROUP: { label: '群组' }
}

export const RISK_CASE_STATUS: EnumMap = {
  OPEN: { label: '待处理', type: 'warning' }, PROCESSING: { label: '处理中', type: 'primary' },
  RESOLVED: { label: '已结案', type: 'success' }, CLOSED: { label: '已关闭', type: 'info' }
}

export const RISK_APPEAL_STATUS: EnumMap = {
  NONE: { label: '未申诉', type: 'info' }, PENDING: { label: '待复核', type: 'warning' },
  APPROVED: { label: '申诉通过', type: 'success' }, REJECTED: { label: '申诉驳回', type: 'danger' },
  CANCELLED: { label: '已撤销', type: 'info' }
}

export const RISK_REPORT_STATUS: EnumMap = {
  PENDING: { label: '待处理', type: 'warning' }, PROCESSING: { label: '处理中', type: 'primary' },
  RESOLVED: { label: '违规成立', type: 'danger' }, REJECTED: { label: '举报不成立', type: 'info' }
}

/** 在线风控决策动作，按处置强度递增。 */
export const RISK_DECISION_ACTION: EnumMap = {
  ALLOW: { label: '放行', type: 'success' },
  RECORD: { label: '记录', type: 'info' },
  CHALLENGE: { label: '挑战验证', type: 'warning' },
  REVIEW: { label: '人工审核', type: 'warning' },
  THROTTLE: { label: '限流', type: 'warning' },
  REJECT: { label: '拒绝', type: 'danger' },
  BAN: { label: '封禁', type: 'danger' }
}

export const RISK_LEVEL: EnumMap = {
  NONE: { label: '无风险', type: 'success' },
  LOW: { label: '低', type: 'info' },
  MEDIUM: { label: '中', type: 'warning' },
  HIGH: { label: '高', type: 'danger' },
  CRITICAL: { label: '严重', type: 'danger' }
}

/** 短信发送状态。 */
export const SMS_SEND_STATUS: EnumMap = {
  ACCEPTED: { label: '已受理', type: 'info' },
  SENT: { label: '已发出', type: 'success' },
  FAILED: { label: '重试中', type: 'warning' },
  DEAD: { label: '失败', type: 'danger' },
  EXPIRED: { label: '已过期', type: 'info' }
}

/** 短信泳道。 */
export const SMS_LANE: EnumMap = {
  domestic: { label: '国内', type: 'primary' },
  international: { label: '国际', type: 'warning' }
}

/** 邮件发送状态（EMAIL 渠道同步 SMTP 投递、一次一行）。 */
export const EMAIL_SEND_STATUS: EnumMap = {
  SENT: { label: '已发出', type: 'success' },
  FAILED: { label: '失败', type: 'danger' }
}
