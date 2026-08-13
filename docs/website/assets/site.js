/* Lucky IM 官网：中英双语切换（data-i18n）+ 入场动画。零依赖。 */
(function () {
  "use strict";

  var DICT = {
    zh: {
      "brand.name": "Lucky",
      "nav.home": "首页",
      "nav.features": "功能",
      "nav.download": "下载",
      "nav.github": "开源仓库",
      "nav.cta": "立即下载",
      "lang.switch": "English",

      "hero.title.1": "简单可靠的",
      "hero.title.em": "开源即时通讯",
      "hero.title.2": "",
      "hero.sub": "私聊、群聊、音视频通话、消息翻译——桌面与移动全端覆盖，服务端完全自部署，数据握在自己手里。",
      "hero.download": "免费下载",
      "hero.explore": "了解全部功能",

      "stats.conn": "单机长连接实测",
      "stats.msg": "消息可达",
      "stats.lang": "翻译线路",
      "stats.e2e": "端到端可靠性断言",

      "feat.head": "为什么选择 Lucky",
      "feat.sub": "从消息投递到音视频，每一环都按生产标准打磨。",
      "feat.reliable.t": "消息不丢不重",
      "feat.reliable.d": "上行确认门控 + 服务端 Outbox 补偿 + 离线消息按序补齐，多端历史一致。",
      "feat.call.t": "音视频通话",
      "feat.call.d": "单聊 / 群聊通话，权威状态机防乱序，弱网自动重连，通话记录入会话流。",
      "feat.translate.t": "消息即时翻译",
      "feat.translate.d": "16 条翻译线路三档分组，长按即译，跨语言聊天没有门槛。",
      "feat.group.t": "强大的群聊",
      "feat.group.d": "角色与禁言策略实时生效，公告 / @提及 / 群操作灰条，秒级同步到每一端。",
      "feat.media.t": "文件与媒体",
      "feat.media.d": "分片上传、断点续传、秒传去重，图片视频语音位置一应俱全。",
      "feat.secure.t": "安全与合规",
      "feat.secure.d": "敏感词过滤、内容审核、风控封禁、设备指纹异地校验，全链路可配置。",

      "products.head": "一套开源三端产品",
      "products.sub": "服务端、桌面端、移动端各自独立仓库，组合即完整 IM。",
      "products.cloud.tag": "服务端",
      "products.cloud.stack": "Java 21 · Spring Cloud · 微服务",
      "products.cloud.d": "18+ 微服务模块：网关、长连接、消息、音视频、推送、翻译、任务调度与管理后台，Docker 一键起全套。",
      "products.client.tag": "桌面端",
      "products.client.stack": "Tauri · Vue 3 · Rust 内核",
      "products.client.d": "原生级性能的桌面客户端：Rust 数据核 + SQLite 本地存储，WebSocket 原生内核休眠不掉线。",
      "products.mobile.tag": "移动端",
      "products.mobile.stack": "Flutter · Android / iOS",
      "products.mobile.d": "一套代码双平台：乐观发送、离线补偿、语音消息、位置共享，体验对齐桌面端。",
      "products.link": "了解更多",

      "split1.h": "百万级长连接架构",
      "split1.p": "连接层以 Netty / Rust 双实现打底，单机 50 万长连接实测断开为零；网关、消息、推送全链路水平扩展。",
      "split1.li1": "单机 50 万满编长连接压测通过",
      "split1.li2": "多端在线：路由定向投递，离线自动转推送",
      "split1.li3": "金丝雀发布与灰度路由内建",
      "split2.h": "把数据握在自己手里",
      "split2.p": "全套服务端开源可自部署：PostgreSQL 双库隔离、对象存储、集群化脚本齐备，从单机到集群一路有路。",
      "split2.li1": "docker compose 一键起全套基础设施",
      "split2.li2": "PG 主从 / Redis 哨兵 / Kafka 集群脚本内置",
      "split2.li3": "Prometheus + Grafana 监控告警开箱即用",

      "cta.h": "现在就开始使用 Lucky",
      "cta.p": "免费、开源、可自部署。三分钟跑起你自己的 IM。",
      "cta.btn": "下载客户端",

      "features.head": "全部功能",
      "features.sub": "覆盖即时通讯的每个角落。",
      "fg.msg": "消息",
      "fg.msg1.t": "富消息类型",
      "fg.msg1.d": "文本、图片、视频、语音、文件、位置、表情包、名片、合并转发，样样俱全。",
      "fg.msg2.t": "消息操作",
      "fg.msg2.d": "撤回、引用回复、@提及、转发、正在输入提示、已读回执。",
      "fg.msg3.t": "可靠投递",
      "fg.msg3.d": "客户端乐观发送 + 失败重发；服务端 Outbox 事务外发 + 离线补偿，多端按序补齐。",
      "fg.msg4.t": "消息翻译",
      "fg.msg4.d": "16 条翻译线路（普通 / 专享 / AI 三档），长按消息即时翻译。",
      "fg.group": "群组与社交",
      "fg.grp1.t": "群管理",
      "fg.grp1.d": "角色、禁言、公告、加群审批、成员策略，管理动作实时同步全员。",
      "fg.grp2.t": "好友体系",
      "fg.grp2.d": "好友申请、备注、黑名单、名片分享，关系变更即刻生效。",
      "fg.grp3.t": "群操作灰条",
      "fg.grp3.d": "踢人、转让、禁言等群事件以系统灰条入流，微信同款体验。",
      "fg.call": "音视频",
      "fg.call1.t": "单聊 / 群聊通话",
      "fg.call1.d": "LiveKit 媒体引擎，权威状态机裁决，多端振铃与状态镜像。",
      "fg.call2.t": "通话记录",
      "fg.call2.d": "CDR 通话记录入会话流，未接 / 时长一目了然。",
      "fg.media": "文件与存储",
      "fg.file1.t": "断点续传",
      "fg.file1.d": "分片上传、秒传去重、下载续传，大文件不怕断网。",
      "fg.file2.t": "对象存储",
      "fg.file2.d": "S3 兼容对象存储，预签名直传，可选 CDN 加速与病毒扫描。",
      "fg.platform": "平台能力",
      "fg.plat1.t": "管理后台",
      "fg.plat1.d": "用户 / 群组 / 敏感词 / 风控 / 应用发布 / 国际化，运营全面掌控。",
      "fg.plat2.t": "开放与集成",
      "fg.plat2.d": "分布式任务调度、离线推送多厂商通道、短信多渠道路由。",
      "fg.plat3.t": "可观测性",
      "fg.plat3.d": "全链路 traceId、Prometheus 指标、集中日志与告警 Webhook。",
      "fg.sec": "安全",
      "fg.sec1.t": "内容安全",
      "fg.sec1.d": "敏感词 DFA 过滤、图片 NSFW 审核、逐条审计留痕。",
      "fg.sec2.t": "账号安全",
      "fg.sec2.d": "设备指纹、异地登录二次验证、令牌族轮换防重放。",

      "dl.head": "下载 Lucky",
      "dl.sub": "选择你的平台，三分钟上手。",
      "dl.desktop": "桌面端",
      "dl.desktop.meta": "Tauri 构建 · 安装包 < 20MB",
      "dl.mobile": "移动端",
      "dl.mobile.meta": "Flutter 构建 · Android / iOS",
      "dl.server": "服务端",
      "dl.server.meta": "Docker Compose · 自部署",
      "dl.docs": "部署文档",
      "dl.note": "桌面与移动安装包由应用发布中心分发；服务端源码与部署脚本见开源仓库。",
      "dl.soon": "构建产物即将上线",

      "footer.desc": "简单、可靠、可自部署的开源即时通讯套件。",
      "footer.product": "产品",
      "footer.dev": "开发者",
      "footer.about": "关于",
      "footer.deploy": "部署指南",
      "footer.arch": "架构文档",
      "footer.api": "API 文档",
      "footer.license": "开源协议",
      "footer.contact": "联系我们",
      "footer.copy": "© 2026 Lucky IM · 开源即时通讯套件"
    },
    en: {
      "brand.name": "Lucky",
      "nav.home": "Home",
      "nav.features": "Features",
      "nav.download": "Download",
      "nav.github": "Source",
      "nav.cta": "Get Lucky",
      "lang.switch": "中文",

      "hero.title.1": "Simple, reliable,",
      "hero.title.em": "open-source messaging",
      "hero.title.2": "",
      "hero.sub": "Private chats, groups, voice & video calls and instant translation — on desktop and mobile, with a fully self-hosted backend. Your data stays yours.",
      "hero.download": "Download for free",
      "hero.explore": "Explore features",

      "stats.conn": "concurrent connections per node",
      "stats.msg": "message delivery",
      "stats.lang": "translation routes",
      "stats.e2e": "end-to-end reliability checks",

      "feat.head": "Why Lucky",
      "feat.sub": "Every link in the chain is built to production standards.",
      "feat.reliable.t": "Never lose a message",
      "feat.reliable.d": "Acked uplink, transactional outbox and ordered offline catch-up keep history consistent on every device.",
      "feat.call.t": "Voice & video calls",
      "feat.call.d": "1-on-1 and group calls with an authoritative state machine, auto-reconnect and call history in the chat stream.",
      "feat.translate.t": "Instant translation",
      "feat.translate.d": "16 translation routes in three tiers. Long-press to translate — chat across languages effortlessly.",
      "feat.group.t": "Powerful groups",
      "feat.group.d": "Roles, mutes and announcements take effect in real time and sync to every member instantly.",
      "feat.media.t": "Files & media",
      "feat.media.d": "Chunked, resumable, deduplicated transfers. Photos, video, voice notes and live location built in.",
      "feat.secure.t": "Safety & compliance",
      "feat.secure.d": "Sensitive-word filtering, content review, risk control and device-fingerprint verification, all configurable.",

      "products.head": "One suite, three open-source apps",
      "products.sub": "Server, desktop and mobile live in independent repos — together they form a complete IM.",
      "products.cloud.tag": "Server",
      "products.cloud.stack": "Java 21 · Spring Cloud · Microservices",
      "products.cloud.d": "18+ microservices: gateway, connections, messaging, calls, push, translation, scheduling and an admin console. One Docker command boots it all.",
      "products.client.tag": "Desktop",
      "products.client.stack": "Tauri · Vue 3 · Rust core",
      "products.client.d": "Native-grade desktop client: Rust data core with local SQLite, and a native WebSocket engine that survives system sleep.",
      "products.mobile.tag": "Mobile",
      "products.mobile.stack": "Flutter · Android / iOS",
      "products.mobile.d": "One codebase, both platforms: optimistic sending, offline catch-up, voice notes and location sharing on par with desktop.",
      "products.link": "Learn more",

      "split1.h": "Built for a million connections",
      "split1.p": "The connection layer ships in both Netty and Rust — 500k concurrent connections verified on a single node with zero drops. Gateway, messaging and push all scale horizontally.",
      "split1.li1": "500k concurrent connections load-tested per node",
      "split1.li2": "Multi-device routing with automatic offline push fallback",
      "split1.li3": "Canary release and gray routing built in",
      "split2.h": "Own your data",
      "split2.p": "The entire backend is open source and self-hostable: isolated dual PostgreSQL databases, object storage, and cluster scripts from a single box to full HA.",
      "split2.li1": "One docker compose boots the whole stack",
      "split2.li2": "PG replication / Redis Sentinel / Kafka cluster scripts included",
      "split2.li3": "Prometheus + Grafana monitoring out of the box",

      "cta.h": "Start using Lucky today",
      "cta.p": "Free, open source, self-hosted. Run your own IM in minutes.",
      "cta.btn": "Download the apps",

      "features.head": "All features",
      "features.sub": "Everything you expect from a modern messenger.",
      "fg.msg": "Messaging",
      "fg.msg1.t": "Rich message types",
      "fg.msg1.d": "Text, photos, video, voice notes, files, location, stickers, contact cards and merged forwards.",
      "fg.msg2.t": "Message actions",
      "fg.msg2.d": "Recall, quote replies, @mentions, forwarding, typing indicators and read receipts.",
      "fg.msg3.t": "Reliable delivery",
      "fg.msg3.d": "Optimistic sending with retry on the client; transactional outbox and ordered offline catch-up on the server.",
      "fg.msg4.t": "Translation",
      "fg.msg4.d": "16 routes in three tiers (standard / premium / AI). Long-press any message to translate.",
      "fg.group": "Groups & social",
      "fg.grp1.t": "Group management",
      "fg.grp1.d": "Roles, mutes, announcements, join approval and member policies — enforced in real time.",
      "fg.grp2.t": "Friends",
      "fg.grp2.d": "Requests, aliases, blocklists and contact cards; relationship changes apply instantly.",
      "fg.grp3.t": "System notices",
      "fg.grp3.d": "Kicks, transfers and mutes appear as inline system notices, just like mainstream messengers.",
      "fg.call": "Calls",
      "fg.call1.t": "1-on-1 & group calls",
      "fg.call1.d": "LiveKit media engine with an authoritative call state machine and multi-device ringing.",
      "fg.call2.t": "Call history",
      "fg.call2.d": "CDR records land in the chat stream — missed calls and durations at a glance.",
      "fg.media": "Files & storage",
      "fg.file1.t": "Resumable transfers",
      "fg.file1.d": "Chunked uploads, instant dedup and resumable downloads. Big files survive bad networks.",
      "fg.file2.t": "Object storage",
      "fg.file2.d": "S3-compatible storage with presigned direct upload, optional CDN and virus scanning.",
      "fg.platform": "Platform",
      "fg.plat1.t": "Admin console",
      "fg.plat1.d": "Users, groups, sensitive words, risk control, app releases and i18n — full operational control.",
      "fg.plat2.t": "Integrations",
      "fg.plat2.d": "Distributed job scheduling, multi-vendor push channels and multi-provider SMS routing.",
      "fg.plat3.t": "Observability",
      "fg.plat3.d": "End-to-end traceId, Prometheus metrics, centralized logging and alert webhooks.",
      "fg.sec": "Security",
      "fg.sec1.t": "Content safety",
      "fg.sec1.d": "DFA sensitive-word filtering, NSFW image review and per-item audit trails.",
      "fg.sec2.t": "Account safety",
      "fg.sec2.d": "Device fingerprints, location-based re-verification and token-family rotation against replay.",

      "dl.head": "Download Lucky",
      "dl.sub": "Pick your platform and get going in minutes.",
      "dl.desktop": "Desktop",
      "dl.desktop.meta": "Built with Tauri · installer < 20MB",
      "dl.mobile": "Mobile",
      "dl.mobile.meta": "Built with Flutter · Android / iOS",
      "dl.server": "Server",
      "dl.server.meta": "Docker Compose · self-hosted",
      "dl.docs": "Deployment guide",
      "dl.note": "Desktop and mobile installers are distributed via the release center; server source and deploy scripts live in the open-source repos.",
      "dl.soon": "Builds coming soon",

      "footer.desc": "A simple, reliable, self-hosted open-source messaging suite.",
      "footer.product": "Product",
      "footer.dev": "Developers",
      "footer.about": "About",
      "footer.deploy": "Deployment guide",
      "footer.arch": "Architecture",
      "footer.api": "API docs",
      "footer.license": "License",
      "footer.contact": "Contact",
      "footer.copy": "© 2026 Lucky IM · Open-source messaging suite"
    }
  };

  var PAGE_TITLES = {
    index: { zh: "Lucky — 简单可靠的开源即时通讯", en: "Lucky — Simple, reliable, open-source messaging" },
    features: { zh: "功能 · Lucky IM", en: "Features · Lucky IM" },
    download: { zh: "下载 · Lucky IM", en: "Download · Lucky IM" }
  };

  function currentLang() {
    var q = new URLSearchParams(location.search).get("lang");
    if (q === "en" || q === "zh") { localStorage.setItem("lucky.lang", q); return q; }
    var saved = localStorage.getItem("lucky.lang");
    if (saved === "en" || saved === "zh") return saved;
    return (navigator.language || "zh").toLowerCase().indexOf("zh") === 0 ? "zh" : "en";
  }

  function apply(lang) {
    var dict = DICT[lang];
    document.documentElement.lang = lang === "zh" ? "zh-CN" : "en";
    document.querySelectorAll("[data-i18n]").forEach(function (el) {
      var key = el.getAttribute("data-i18n");
      if (dict[key] !== undefined) el.textContent = dict[key];
    });
    var page = document.body.getAttribute("data-page") || "index";
    if (PAGE_TITLES[page]) document.title = PAGE_TITLES[page][lang];
    var sw = document.querySelector(".lang-switch");
    if (sw) sw.textContent = dict["lang.switch"];
  }

  var lang = currentLang();
  document.addEventListener("DOMContentLoaded", function () {
    apply(lang);
    var sw = document.querySelector(".lang-switch");
    if (sw) sw.addEventListener("click", function () {
      lang = lang === "zh" ? "en" : "zh";
      localStorage.setItem("lucky.lang", lang);
      apply(lang);
    });

    // 入场动画
    if ("IntersectionObserver" in window) {
      var io = new IntersectionObserver(function (entries) {
        entries.forEach(function (e) {
          if (e.isIntersecting) { e.target.classList.add("on"); io.unobserve(e.target); }
        });
      }, { threshold: 0.12 });
      document.querySelectorAll(".reveal").forEach(function (el) { io.observe(el); });
    } else {
      document.querySelectorAll(".reveal").forEach(function (el) { el.classList.add("on"); });
    }
  });
})();
