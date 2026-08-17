package com.xy.lucky.core.constants;

/**
 * 跨服务 Redis 键的<b>单一来源</b>。
 *
 * <p><b>为什么要有这个类</b>：一个键只要被「写方」和「读方」两个不同服务用到，就是一份跨进程契约——
 * 写读两侧的键字符串必须<b>逐字一致</b>。此前每个模块各自 {@code private static final String X = "im:..."}
 * 硬编码同一个键，一旦某侧改了前缀/大小写/是否加冒号，就命中不同键空间而<b>静默失效</b>
 * （真实事故：网关登出/撤销因黑名单前缀 {@code auth:} vs {@code im:auth:} 漂移而不生效）。
 *
 * <p><b>约定</b>：所有跨服务键在此集中定义；各模块的本地常量改为引用这里的值（保留本地名不改调用点），
 * 从此不可能漂移。命名统一 {@code im:<域>:<子域>[:<标识>]}。带尾冒号者为「前缀」，需拼接标识；不带者为整键。
 * 已单独成册的域不重复搬入，只在此登记指向：认证令牌见 {@link AuthTokenKeys}、在线路由见 {@link RouteKeys}、
 * 在线注册表前缀见 {@link IMConstant#USER_CACHE_PREFIX}、风控快照/审计见 im-starter-risk 内公有常量。
 */
public final class RedisKeys {

    private RedisKeys() {
    }

    /** IM 运行时配置快照。写：im-system {@code ImConfigCacheService}；读：im-message/im-auth/im-business/im-lbs 各 RuntimeConfigReader。 */
    public static final class Config {
        private Config() {
        }

        /** 平台可见配置全量快照（Hash，field=config_key、value=裸串）。 */
        public static final String ALL = "im:config:all";
        /** {@link #ALL} 的暂存键：先写暂存再 RENAME 原子切换，避免读到半量。 */
        public static final String ALL_STAGING = "im:config:all:staging";
        /** 客户端可见配置子集（scope∈{CLIENT,BOTH}），随登录 {@code LoginVo.clientConfig} 下发。 */
        public static final String CLIENT = "im:config:client";
        /** {@link #CLIENT} 的暂存键。 */
        public static final String CLIENT_STAGING = "im:config:client:staging";
    }

    /** 用户状态。写：im-system {@code UserStatusPublisher}；读：im-message {@code UserStateGuard}、im-live {@code CallAdmissionGuard}。 */
    public static final class User {
        private User() {
        }

        /** 被禁用用户 ID 集合（Set，稀疏——只存非正常用户）。命中即拦截发消息/发起通话。 */
        public static final String DISABLED = "im:user:disabled";
    }

    /** 群成员策略快照。写：im-system {@code GroupMemberPolicyPublisher}；读：im-message {@code GroupMemberPolicyGuard}。 */
    public static final class GroupPolicy {
        private GroupPolicy() {
        }

        /** 单群单成员策略前缀，拼 {@code {gid}:{uid}}（Hash：可发言/图片/语音/@全体/禁言至）。 */
        public static final String PREFIX = "im:group:policy:";
        /** 有策略的群索引集合，供发布侧增量失效。 */
        public static final String INDEX = "im:group:policy:index";
    }

    /** 表情包缓存。写(失效)：im-platform {@code StickerCacheEvictor}；读(使用端)：im-business {@code StickerRedisCache}。三键须逐字一致。 */
    public static final class Sticker {
        private Sticker() {
        }

        /** 单表情前缀，拼 {@code {id}}。 */
        public static final String ITEM_PREFIX = "im:sticker:item:";
        /** 表情包成员列表前缀，拼 {@code {packId}}。 */
        public static final String PACK_ITEMS_PREFIX = "im:sticker:packItems:";
        /** 全部表情包列表（整键）。 */
        public static final String PACKS = "im:sticker:packs";
    }

    /** 敏感词词库/审计。写：im-system {@code SensitiveWordPublisher}/审计读取；读：im-message 过滤链路。 */
    public static final class Sensitive {
        private Sensitive() {
        }

        /** 当前脱敏词库（Set）。 */
        public static final String RULES_MASK = "im:sensitive:rules:mask";
        /** 当前拦截词库（Set）。 */
        public static final String RULES_BLOCK = "im:sensitive:rules:block";
        /** 当前送审词库（Set）。 */
        public static final String RULES_REVIEW = "im:sensitive:rules:review";
        /** 白名单（Set）。 */
        public static final String WHITELIST = "im:sensitive:words:whitelist";
        /** 命中计数（Hash，field=词）。 */
        public static final String HITS = "im:sensitive:hits";
        /** 命中审计流。 */
        public static final String AUDIT = "im:sensitive:audit";
        /** 词库变更广播频道（Pub/Sub），触发运行侧刷新。 */
        public static final String REFRESH_CHANNEL = "im:sensitive:refresh";

        /** 旧版词库键（灰度兼容读，勿新写）。 */
        public static final String LEGACY_MASK = "im:sensitive:words";
        /** 旧版拦截词库键（灰度兼容读，勿新写）。 */
        public static final String LEGACY_BLOCK = "im:sensitive:words:block";
        /** 旧版送审词库键（灰度兼容读，勿新写）。 */
        public static final String LEGACY_REVIEW = "im:sensitive:words:review";
    }

    /** 禁言。写：im-business {@code MuteService}/到期监听；读：im-message/im-live 发送前门控。 */
    public static final class Mute {
        private Mute() {
        }

        /** 禁言键前缀，拼会话/群维度标识（值带到期，靠 Redis 键过期自然解禁）。 */
        public static final String PREFIX = "im:mute:";
    }

    /** 多端同步。写：im-connect 登录记录用过的设备槽；读：im-message per-device 离线扇出。 */
    public static final class Sync {
        private Sync() {
        }

        /** 旧存储：用户「用过的设备槽」SET 前缀，拼 {@code {uid}}（离线用户不在在线注册表里，据此判该用户有哪些端）。 */
        public static final String KNOWN_SLOTS_PREFIX = "im:sync:slots:";

        /**
         * 新存储：已知设备槽 Hash 分桶键前缀 {@code im:sync:slots:bucket:{n}}（field=uid，value=逗号连接的组名集）。
         * 把「每用户一个 SET key」压成 {@code KNOWN_SLOTS_BUCKET_COUNT} 个 Hash，几亿量级下省海量键开销；字段级 TTL 用 Redis 7.4 HPEXPIRE。
         */
        public static final String KNOWN_SLOTS_BUCKET_PREFIX = "im:sync:slots:bucket:";

        /** 分桶数——与 {@code RouteKeys.BUCKET_COUNT} 同口径同理由，<b>一经上线有数据即不可更改</b>（改 N = 整表 miss，须全量 drain）。 */
        public static final int KNOWN_SLOTS_BUCKET_COUNT = 16384;

        /**
         * 该 uid 的已知设备槽桶键 {@code im:sync:slots:bucket:{bucket}}（field 恒为 uid）。
         * 用 {@link String#hashCode()}（JLS 恒定、跨 JVM 一致）+ {@code floorMod} 保非负——写方 im-connect 与读方 im-message
         * 必须落同一桶，计算收口于此一处。
         */
        public static String knownSlotsBucketKey(String userId) {
            return KNOWN_SLOTS_BUCKET_PREFIX + Math.floorMod(userId.hashCode(), KNOWN_SLOTS_BUCKET_COUNT);
        }
    }
}
