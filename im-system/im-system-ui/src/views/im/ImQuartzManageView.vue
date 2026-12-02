<template>
  <div class="admin-page notify-page">
    <header class="notify-header">
      <div>
        <h1>任务调度</h1>
        <p>分布式任务调度中心（im-quartz，对标 xxl-job）：Quartz 集群抢触发，远程任务经 Dubbo 分发到业务执行器；支持路由/分片广播、阻塞策略、失败重试、超时、子任务链、过期策略与告警。新建任务为停止态，需显式启动。</p>
      </div>
    </header>

    <el-tabs v-model="activeTab" class="notify-tabs">
      <el-tab-pane label="概览" name="overview">
        <SchedulerDashboardPanel />
      </el-tab-pane>
      <el-tab-pane label="任务" name="tasks" lazy>
        <ImAdminDataView :config="tasksConfig" compact />
      </el-tab-pane>
      <el-tab-pane label="执行器" name="executors" lazy>
        <ExecutorPanel />
      </el-tab-pane>
      <el-tab-pane label="调度日志" name="logs" lazy>
        <ImAdminDataView :config="logsConfig" compact />
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import ImAdminDataView from './components/ImAdminDataView.vue'
import SchedulerDashboardPanel from './components/quartz/SchedulerDashboardPanel.vue'
import ExecutorPanel from './components/quartz/ExecutorPanel.vue'
import type { ImAdminPageConfig } from '@/features/im/admin-data/types'
import { imAdminApi, type AdminRecord } from '@/api'

/**
 * 分布式任务调度管理(对标 xxl-job admin 的信息架构):
 * - 概览:运行报表(任务/执行器/节点计数、今日成功率、日趋势、失败 Top);
 * - 任务:定义列表 + 新建/编辑 + 生命周期操作(启动/停止/暂停/恢复/执行一次(可带参)/下次触发时间);
 * - 执行器:按 appName 聚合的在线实例(来自 Dubbo 注册中心目录);
 * - 调度日志:每次触发/每个分片一行,含触发来源/重试轮次/分片/耗时/执行节点/异常。
 * 状态机与定义校验在 im-quartz 服务端强约束,此处仅呈现与触达。
 */
const TABS = ['overview', 'tasks', 'executors', 'logs'] as const
type Tab = (typeof TABS)[number]
const route = useRoute()
const activeTab = ref<Tab>(resolveTab(route.meta?.tab))
watch(() => route.meta?.tab, (tab) => { activeTab.value = resolveTab(tab) })
function resolveTab(tab: unknown): Tab {
  return TABS.includes(tab as Tab) ? (tab as Tab) : 'overview'
}

/** 枚举 code 映射(与 im-quartz-rpc-api 的 @JsonValue code 逐码对齐,勿改序号,新增只追加) */
const SCHEDULE_TYPE = { 0: 'CRON', 1: '固定频率', 2: '固定延迟' }
const TRIGGER_TYPE = { 0: '本地', 1: '远程' }
const CONCURRENCY = { 0: '串行', 1: '并行', 2: '丢弃后续', 3: '覆盖之前' }
const ROUTE_STRATEGY = { 0: '轮询', 1: '随机', 2: '最少活跃', 3: '一致性哈希', 4: '分片广播' }
const MISFIRE_STRATEGY = { 0: '忽略', 1: '立即执行一次' }
const TASK_STATUS = { 0: '停止', 1: '运行中', 2: '暂停' }
const TRIGGER_SOURCE = { 0: '调度', 1: '手动', 2: '重试', 3: '父任务', 4: '过期补跑' }

const toOptions = (map: Record<number, string>) => Object.entries(map).map(([value, label]) => ({ value: Number(value), label }))
const scheduleOptions = toOptions(SCHEDULE_TYPE)
const triggerOptions = toOptions(TRIGGER_TYPE)
const concurrencyOptions = toOptions(CONCURRENCY)
const routeOptions = toOptions(ROUTE_STRATEGY)
const misfireOptions = toOptions(MISFIRE_STRATEGY)
const statusOptions = toOptions(TASK_STATUS)
const triggerSourceOptions = toOptions(TRIGGER_SOURCE)
const successOptions = [
  { value: true, label: '成功' },
  { value: false, label: '失败' }
]

/** 「下次触发时间」:按行定义预览接下来 5 次触发时刻(不落库)。 */
async function previewTriggers(row: AdminRecord) {
  const times = (await imAdminApi.quartz.previewTriggers({
    scheduleType: row.scheduleType,
    cronExpression: row.cronExpression,
    repeatInterval: row.repeatInterval,
    triggerType: row.triggerType,
    concurrencyStrategy: row.concurrencyStrategy,
    jobName: row.jobName,
    jobGroup: row.jobGroup
  }, 5)) as unknown as string[]
  const lines = (times || []).map((t) => String(t).replace('T', ' ')).join('<br/>') || '（无后续触发）'
  await ElMessageBox.alert(lines, `${row.jobGroup}/${row.jobName} 接下来 5 次触发`, { dangerouslyUseHTMLString: true, confirmButtonText: '关闭' })
}

const tasksConfig: ImAdminPageConfig = {
  title: '任务',
  description: '',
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
        { prop: 'id', label: 'ID', width: 70 },
        { prop: 'jobName', label: '任务名称', width: 160 },
        { prop: 'jobGroup', label: '分组', width: 110 },
        { prop: 'scheduleType', label: '调度类型', type: 'enum', map: SCHEDULE_TYPE, width: 100 },
        { prop: 'cronExpression', label: 'Cron / 间隔(ms)', width: 150,
          formatter: (row) => (row.cronExpression as string) || (row.repeatInterval != null ? `${row.repeatInterval} ms` : '-') },
        { prop: 'triggerType', label: '触发', type: 'enum', map: TRIGGER_TYPE, width: 80 },
        { prop: 'routeStrategy', label: '路由', type: 'enum', map: ROUTE_STRATEGY, width: 100 },
        { prop: 'concurrencyStrategy', label: '阻塞策略', type: 'enum', map: CONCURRENCY, width: 100 },
        { prop: 'appName', label: '执行器应用', width: 130 },
        { prop: 'jobHandler', label: '处理器', width: 150,
          formatter: (row) => (row.jobHandler as string) || (row.jobClass as string) || '-' },
        { prop: 'status', label: '状态', type: 'enum', map: TASK_STATUS, width: 90 },
        { prop: 'retryCount', label: '重试', width: 70 },
        { prop: 'childTaskIds', label: '子任务', width: 100 },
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
          { prop: 'misfireStrategy', label: '过期策略', type: 'select', options: misfireOptions, default: 1, placeholder: '调度中心停机期间错过的触发:忽略 / 恢复后立即补跑一次' },
          { prop: 'triggerType', label: '触发类型', type: 'select', options: triggerOptions, required: true, default: 1 },
          { prop: 'appName', label: '执行器应用', placeholder: '远程任务:执行器应用名,如 im-database' },
          { prop: 'jobHandler', label: '处理器名', placeholder: '远程任务:执行器内注册的处理器名' },
          { prop: 'jobClass', label: '本地执行类', placeholder: '本地任务:LocalJob 实现的 Bean 名或类全名' },
          { prop: 'routeStrategy', label: '路由策略', type: 'select', options: routeOptions, default: 0, placeholder: '远程任务多实例选点;分片广播=全部实例各跑一份(带 shardIndex/shardTotal)' },
          { prop: 'concurrencyStrategy', label: '阻塞策略', type: 'select', options: concurrencyOptions, required: true, default: 0, placeholder: '上一轮未结束时新触发怎么办' },
          { prop: 'retryCount', label: '失败重试次数', type: 'number', default: 0, min: 0 },
          { prop: 'retryInterval', label: '重试间隔(秒)', type: 'number', default: 10, min: 1 },
          { prop: 'timeout', label: '超时(秒,0=不限)', type: 'number', default: 0, min: 0 },
          { prop: 'childTaskIds', label: '子任务ID', placeholder: '逗号分隔;本任务成功后依次触发(须为运行中任务)' },
          { prop: 'jobData', label: '任务参数(JSON)', type: 'textarea', placeholder: '原样传给执行器' },
          { prop: 'alarmEmail', label: '告警邮箱', placeholder: '逗号分隔;失败/超时经通知中心发邮件(模板 job.alarm)' }
        ],
        save: (data) => (data.id != null && data.id !== ''
          ? imAdminApi.quartz.updateTask(data)
          : imAdminApi.quartz.addTask(data))
      },
      removeHandler: (row) => imAdminApi.quartz.removeTask(String(row.id)),
      rowActions: [
        { key: 'start', label: '启动', handler: (row) => imAdminApi.quartz.startTask(String(row.id)) },
        {
          key: 'trigger', label: '执行一次', formTitle: '执行一次(可覆盖本次参数)',
          form: [{ prop: 'params', label: '任务参数(JSON)', type: 'textarea', placeholder: '留空 = 用任务定义的参数;填写则仅本次生效' }],
          prefill: (row) => ({ params: row.jobData }),
          handler: (row, payload) => imAdminApi.quartz.triggerTask(String(row.id), payload?.params ? String(payload.params) : undefined)
        },
        { key: 'preview', label: '下次触发时间', handler: (row) => previewTriggers(row) },
        { key: 'pause', label: '暂停', handler: (row) => imAdminApi.quartz.pauseTask(String(row.id)) },
        { key: 'resume', label: '恢复', handler: (row) => imAdminApi.quartz.resumeTask(String(row.id)) },
        { key: 'stop', label: '停止', confirm: '停止后任务将从调度器摘除,确认?',
          handler: (row) => imAdminApi.quartz.stopTask(String(row.id)) }
      ]
    }
  ]
}

const logsConfig: ImAdminPageConfig = {
  title: '调度日志',
  description: '',
  tabs: [
    {
      key: 'logs',
      label: '调度日志',
      filters: [
        { key: 'jobName', label: '任务名称' },
        { key: 'success', label: '结果', type: 'select', options: successOptions },
        { key: 'triggerSource', label: '触发来源', type: 'select', options: triggerSourceOptions }
      ],
      columns: [
        { prop: 'id', label: 'ID', width: 90 },
        { prop: 'jobName', label: '任务名称', width: 160 },
        { prop: 'jobGroup', label: '分组', width: 110 },
        { prop: 'triggerSource', label: '来源', type: 'enum', map: TRIGGER_SOURCE, width: 90 },
        { prop: 'startTime', label: '触发时间', type: 'datetime', width: 170 },
        { prop: 'executionTime', label: '耗时(ms)', width: 100 },
        { prop: 'success', label: '结果', width: 80,
          formatter: (row) => (row.endTime == null ? '进行中' : row.success ? '成功' : '失败') },
        { prop: 'retryCount', label: '重试轮', width: 80 },
        { prop: 'shardIndex', label: '分片', width: 80,
          formatter: (row) => (row.shardTotal != null ? `${row.shardIndex}/${row.shardTotal}` : '-') },
        { prop: 'parentLogId', label: '父日志', width: 90 },
        { prop: 'executionNode', label: '执行节点', width: 200 },
        { prop: 'resultMsg', label: '结果摘要', width: 180 },
        { prop: 'exceptionInfo', label: '异常', width: 220 }
      ],
      loader: imAdminApi.quartz.logs
    }
  ]
}
</script>

<style scoped>
.notify-page { display: flex; flex-direction: column; gap: 12px; }
.notify-header { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.notify-header h1 { margin: 0 0 4px; font-size: 20px; }
.notify-header p { margin: 0; font-size: 13px; color: var(--el-text-color-secondary); }
</style>
