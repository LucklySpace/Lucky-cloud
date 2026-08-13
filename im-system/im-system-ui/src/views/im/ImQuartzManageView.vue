<template><ImAdminDataView :config="config" /></template>
<script setup lang="ts">
import ImAdminDataView from './components/ImAdminDataView.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi } from '@/api'

/**
 * 分布式任务调度管理(对标 xxl-job admin 的信息架构):
 * - 任务:定义列表 + 新建/编辑 + 生命周期操作(启动/停止/暂停/恢复/执行一次);
 * - 调度日志:每次触发一行,含重试轮次/耗时/执行节点/异常。
 * 状态机与定义校验在 im-quartz 服务端强约束,此处仅呈现与触达。
 */

/** 枚举 code 映射(与 im-quartz-rpc-api 的 @JsonValue code 逐码对齐,勿改序号) */
const SCHEDULE_TYPE = { 0: 'CRON', 1: '固定频率', 2: '固定延迟' }
const TRIGGER_TYPE = { 0: '本地', 1: '远程' }
const CONCURRENCY = { 0: '串行', 1: '并行' }
const ROUTE_STRATEGY = { 0: '轮询', 1: '随机', 2: '最少活跃', 3: '一致性哈希' }
const TASK_STATUS = { 0: '停止', 1: '运行中', 2: '暂停' }

const scheduleOptions = Object.entries(SCHEDULE_TYPE).map(([value, label]) => ({ value: Number(value), label }))
const triggerOptions = Object.entries(TRIGGER_TYPE).map(([value, label]) => ({ value: Number(value), label }))
const concurrencyOptions = Object.entries(CONCURRENCY).map(([value, label]) => ({ value: Number(value), label }))
const routeOptions = Object.entries(ROUTE_STRATEGY).map(([value, label]) => ({ value: Number(value), label }))
const statusOptions = Object.entries(TASK_STATUS).map(([value, label]) => ({ value: Number(value), label }))
const successOptions = [
  { value: true, label: '成功' },
  { value: false, label: '失败' }
]

const config: ImAdminPageConfig = {
  title: '任务调度',
  description: '分布式任务调度中心(im-quartz):Quartz 集群抢触发,远程任务经 Dubbo 分发到业务执行器。新建任务为停止态,需显式启动。',
  tabs: [
    {
      key: 'tasks',
      label: '任务',
      filters: [
        { key: 'jobName', label: '任务名称' },
        { key: 'jobGroup', label: '任务分组' },
        { key: 'status', label: '状态', type: 'select', options: statusOptions }
      ],
      columns: [
        { prop: 'id', label: 'ID', width: 80 },
        { prop: 'jobName', label: '任务名称', width: 160 },
        { prop: 'jobGroup', label: '分组', width: 110 },
        { prop: 'scheduleType', label: '调度类型', type: 'enum', map: SCHEDULE_TYPE, width: 100 },
        { prop: 'cronExpression', label: 'Cron / 间隔(ms)', width: 150,
          formatter: (row) => (row.cronExpression as string) || (row.repeatInterval != null ? `${row.repeatInterval} ms` : '-') },
        { prop: 'triggerType', label: '触发', type: 'enum', map: TRIGGER_TYPE, width: 80 },
        { prop: 'routeStrategy', label: '路由', type: 'enum', map: ROUTE_STRATEGY, width: 100 },
        { prop: 'appName', label: '执行器应用', width: 130 },
        { prop: 'jobHandler', label: '处理器', width: 150,
          formatter: (row) => (row.jobHandler as string) || (row.jobClass as string) || '-' },
        { prop: 'status', label: '状态', type: 'enum', map: TASK_STATUS, width: 90 },
        { prop: 'retryCount', label: '重试', width: 70 },
        { prop: 'updatedTime', label: '更新时间', type: 'datetime', width: 170 }
      ],
      loader: imAdminApi.quartz.tasks,
      detailLoader: (row) => imAdminApi.quartz.taskDetail(String(row.id)),
      form: {
        idProp: 'id',
        creatable: true,
        createLabel: '新建任务',
        fields: [
          { prop: 'jobName', label: '任务名称', required: true, disabledOnEdit: true },
          { prop: 'jobGroup', label: '任务分组', required: true, default: 'DEFAULT', disabledOnEdit: true },
          { prop: 'description', label: '描述', type: 'textarea' },
          { prop: 'scheduleType', label: '调度类型', type: 'select', options: scheduleOptions, required: true, default: 0 },
          { prop: 'cronExpression', label: 'Cron 表达式', type: 'cron', span: 24, placeholder: '调度类型为 CRON 时必填,如 0 0/5 * * * ?' },
          { prop: 'repeatInterval', label: '间隔(毫秒)', type: 'number', min: 1, placeholder: '固定频率/固定延迟时必填' },
          { prop: 'triggerType', label: '触发类型', type: 'select', options: triggerOptions, required: true, default: 1 },
          { prop: 'appName', label: '执行器应用', placeholder: '远程任务:执行器应用名,如 im-message' },
          { prop: 'jobHandler', label: '处理器名', placeholder: '远程任务:执行器内注册的处理器名' },
          { prop: 'jobClass', label: '本地执行类', placeholder: '本地任务:LocalJob 实现的 Bean 名或类全名' },
          { prop: 'concurrencyStrategy', label: '并发策略', type: 'select', options: concurrencyOptions, required: true, default: 0 },
          { prop: 'routeStrategy', label: '路由策略', type: 'select', options: routeOptions, default: 0, placeholder: '远程任务在多执行器间的选点策略' },
          { prop: 'retryCount', label: '失败重试次数', type: 'number', default: 0, min: 0 },
          { prop: 'retryInterval', label: '重试间隔(秒)', type: 'number', default: 10, min: 1 },
          { prop: 'timeout', label: '超时(秒,0=不限)', type: 'number', default: 0, min: 0 },
          { prop: 'jobData', label: '任务参数(JSON)', type: 'textarea', placeholder: '原样传给执行器' },
          { prop: 'alarmEmail', label: '告警邮箱' }
        ],
        save: (data) => (data.id != null && data.id !== ''
          ? imAdminApi.quartz.updateTask(data)
          : imAdminApi.quartz.addTask(data))
      },
      removeHandler: (row) => imAdminApi.quartz.removeTask(String(row.id)),
      rowActions: [
        { key: 'start', label: '启动', handler: (row) => imAdminApi.quartz.startTask(String(row.id)) },
        { key: 'trigger', label: '执行一次', confirm: '立即触发一次该任务?(手动触发同样落执行日志)',
          handler: (row) => imAdminApi.quartz.triggerTask(String(row.id)) },
        { key: 'pause', label: '暂停', handler: (row) => imAdminApi.quartz.pauseTask(String(row.id)) },
        { key: 'resume', label: '恢复', handler: (row) => imAdminApi.quartz.resumeTask(String(row.id)) },
        { key: 'stop', label: '停止', confirm: '停止后任务将从调度器摘除,确认?',
          handler: (row) => imAdminApi.quartz.stopTask(String(row.id)) }
      ]
    },
    {
      key: 'logs',
      label: '调度日志',
      filters: [
        { key: 'jobName', label: '任务名称' },
        { key: 'success', label: '结果', type: 'select', options: successOptions }
      ],
      columns: [
        { prop: 'id', label: 'ID', width: 90 },
        { prop: 'jobName', label: '任务名称', width: 160 },
        { prop: 'jobGroup', label: '分组', width: 110 },
        { prop: 'startTime', label: '触发时间', type: 'datetime', width: 170 },
        { prop: 'executionTime', label: '耗时(ms)', width: 100 },
        { prop: 'success', label: '结果', type: 'enum',
          map: { true: '成功', false: '失败' } as unknown as Record<string, string>, width: 80 },
        { prop: 'retryCount', label: '重试轮', width: 80 },
        { prop: 'executionNode', label: '执行节点', width: 160 },
        { prop: 'resultMsg', label: '结果摘要', width: 180 },
        { prop: 'exceptionInfo', label: '异常', width: 220 }
      ],
      loader: imAdminApi.quartz.logs
    }
  ]
}
</script>
