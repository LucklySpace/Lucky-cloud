# im-quartz · 分布式任务调度中心

对标 xxl-job 的调度架构,贴合本仓技术栈落地:

| xxl-job 概念 | 本仓实现 |
|---|---|
| 调度中心(admin) | im-quartz-service:**Quartz JDBC JobStore 集群模式**(多实例经数据库行锁抢触发,单任务同刻只被一个节点调度) |
| 执行器(executor) | 业务服务实现 `JobHandlerService` 并以**自身应用名作 Dubbo group** 暴露;调度中心按任务 `appName` **泛化调用**(不依赖业务 jar) |
| 路由策略 | Dubbo cluster 天然负载均衡/故障转移 |
| 阻塞处理(串行) | `ConcurrencyStrategy.SERIAL` → `@DisallowConcurrentExecution`(集群级不并发) |
| 调度日志 | `scheduler_task_log`:每次触发一行(含重试轮次、执行节点、耗时、异常栈) |
| 失败重试 | 按任务定义 `retryCount/retryInterval`,one-shot 触发器延后补跑,每轮独立成日志 |
| 管理界面 | **统一在 im-system**(`/im-admin/quartz`,权限码 `im:quartz`,菜单:运维中心→任务调度/调度日志)——本服务不带独立 UI 与独立认证 |

## 调度类型

- `CRON`:Quartz CronTrigger(misfire 合并补一次);
- `FIXED_RATE`:SimpleTrigger 固定频率;
- `FIXED_DELAY`:执行完起算间隔(Quartz 无原生支持,由 DispatchJob 执行完自排下一枪)。

## 执行器接入(REMOTE 任务)

```java
@DubboService(interfaceClass = JobHandlerService.class, group = "im-message")
public class MessageJobHandlerService implements JobHandlerService {
    @Override
    public String execute(String handlerName, String params) {
        return switch (handlerName) {
            case "cleanExpiredMessages" -> doClean(params);
            default -> throw new IllegalArgumentException("未知处理器: " + handlerName);
        };
    }
}
```

任务定义:`triggerType=REMOTE, appName=im-message, jobHandler=cleanExpiredMessages`。
**失败请抛异常**——调度中心据此判定失败并走重试/告警,靠返回串区分成败不可靠。

LOCAL 任务(逻辑跑在调度中心进程内):实现 `com.xy.lucky.quartz.core.LocalJob`,任务 `jobClass` 填 Bean 名或类全名。

## 数据与部署

- 库:**管理库 `im-system`**(QRTZ_ 集群表 + `scheduler_task_info`/`scheduler_task_log`),DDL 见 `deploy/sql/40-system-scheduler.sql`(JPA `ddl-auto: validate`,显式 DDL 为权威);
- 端口:8202;多实例直接横向部署即集群(QRTZ 行锁互备,须时钟同步);
- 管理端菜单/权限种子:`deploy/sql/95-seed-system-menu-quartz.sql`。

## 关键语义(严谨性)

- 新建任务一律**停止态**,显式启动才进调度(对标 xxl-job);
- 定义校验在入口做死(CRON 合法性/FIXED 间隔/REMOTE 的 appName+jobHandler/LOCAL 的 jobClass);
- 任务定义每次触发**现读**:管理端改参数,下一次触发即生效;非 RUNNING 状态的触发被丢弃(暂停竞态窗口零副作用);
- 写操作先落库再动调度器,失败回滚,元数据与 Quartz 状态不漂移;
- 启动对账:节点就绪时把 RUNNING 任务补注册(幂等),集群冷启动/新节点加入自动收敛;
- Dubbo 层 `retries=0`:任务重试只由调度中心按定义控制,非幂等任务不被无声重复执行。
