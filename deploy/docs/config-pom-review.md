# lucky-cloud 配置 / POM 审查整理报告

> 范围：lucky-cloud 后端。原则：只改**明确且安全**的问题并编译验证；已经规范的不制造 diff 噪声；
> 不确定/有部署风险的只出建议，不擅改。

## 一、总体评价（大部分已规范，勿过度改）
- **POM 版本管理已到位**：根 pom 用 `revision` + `properties` + `dependencyManagement` 集中管 spring-boot/cloud/alibaba、mapstruct、hutool、redisson、dubbo 等；65 个 pom 里散落硬编码版本极少。
- **配置分层合理**：`application.yml` + `-dev/-prod` profile + `deploy/nacos/{local,dev,prod}`；prod 密钥基本走 `${ENV}` 注入；docker-compose 用 `${VAR:?required}` 失败即停。
- 结论：不做全量重排（会污染 diff、增风险），只修下列明确问题。

## 二、本轮已修（编译验证通过）
1. **im-lbs mapstruct 版本漂移** — `im-lbs-service/pom.xml` 本地钉 `1.5.5.Final`，而根 pom 已统一为 `1.6.3`。
   去掉本地 `<version>`，改为继承中央管理。
2. **↑ 顺带修出一个此前编译不过的真 bug** — 升到 1.6.3(更严格)暴露：`LocationHistoryPo` 的字段早已由
   `ownerId` 改名为 `userId`，但两处漏改：
   - `LocationConverter` 的 `@Mapping(target="ownerId", ignore=true)` → 改为 `userId`（并补 `distance` 瞬态字段忽略）；
   - `LocationServiceImpl#saveToHistoryAsync` 的 `history.setOwnerId(userId)` → `setUserId(userId)`。
   **im-lbs-service 此前实际编译不过**（旧 mapstruct 版本让编译在别处先中止而掩盖），现已修复。
3. **im-connect-netty 提交式明文凭证** — 主 `application.yml` 硬编码 RabbitMQ `qsczse111`、Redis `Lucky20251001`、
   Nacos `nacos/nacos` + 公网 IP `124.220.10.188`。改为 `${ENV:默认}` 占位（RabbitMQ/Redis/Nacos 口令默认空、host 默认 localhost）。

## 三、建议（本轮未改，需你决策/有风险）
1. **删除 im-connect-netty 整个模块**：它**未纳入构建**（`im-connect/pom.xml` 只 build `im-connect-springboot`），
   属遗留死代码。建议 `git rm -r im-connect/im-connect-netty`（删整目录是不可逆操作，留给你确认）。
2. **轮换已泄露凭证**：`qsczse111 / Lucky20251001 / nacos` 已进 git 历史，**清理当前文件不等于清历史**——
   请在基础设施侧轮换这些口令，并视需要用 git filter-repo 清历史。
3. **prod 弱回退口令**：`im-logging-prod.yml` / `im-platform-prod.yml` 的 `password: ${DB_PASSWORD:123456}`、
   `im-database` 的 `${...:lucky}`——env 未注入时会回退到弱默认。建议 prod 改 `${DB_PASSWORD:?required}`
   失败即停（更安全），但会让"依赖回退启动"的部署失败，故留给你按部署实际改。
4. **配置重复（最影响"简洁"）**：`dubbo`、`nacos.discovery/config`、`sentinel` 三段在几乎每个模块的
   `application.yml` 里逐字复制。建议抽一个 Nacos 共享 dataId（如 `im-common-shared.yml`）用
   `spring.config.import` 引入，各模块只留差异项。这是较大重构，未在本轮做。

## 四、结论
本轮以最小改动修复了 3 类明确问题（含一个被掩盖的编译错误），未触碰已规范的文件。其余为需决策或
较大重构的项，列表在上，建议按优先级 2 → 1 → 3 → 4 推进。
