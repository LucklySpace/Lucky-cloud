import com.xy.lucky.core.shard.ConversationKeyResolver;
import com.xy.lucky.core.shard.SessionPartitionResolver;
import org.apache.kafka.common.utils.Utils;

/** 用真实 springboot 分片类 + 真实 Kafka murmur2 生成 golden 值，供 Rust 逐值对齐。
 *  复刻 ClientUpstreamMessageProcessor：shard=resolveShard, key=String.valueOf(shard),
 *  partition = toPositive(murmur2(key)) % N（Kafka 默认 keyed 分区器）。 */
public class GenShardGolden {
    static final int N = 64;
    static int kafkaPartition(String key) {
        return Utils.toPositive(Utils.murmur2(key.getBytes())) % N;
    }
    static void single(String from, String to) {
        int shard = ConversationKeyResolver.singlePartition(from, to, N);
        String key = String.valueOf(shard);
        System.out.printf("single\t%s\t%s\t%d\t%d%n", from, to, shard, kafkaPartition(key));
    }
    static void group(String gid) {
        int shard = ConversationKeyResolver.groupPartition(gid, N);
        String key = String.valueOf(shard);
        System.out.printf("group\t%s\t\t%d\t%d%n", gid, shard, kafkaPartition(key));
    }
    static void user(String uid) {
        int shard = SessionPartitionResolver.partitionOf(uid, N);
        String key = String.valueOf(shard);
        System.out.printf("user\t%s\t\t%d\t%d%n", uid, shard, kafkaPartition(key));
    }
    // 直接暴露 murmur2/hashCode 原始值供 Rust 底层函数对齐
    static void raw(String s) {
        System.out.printf("raw\t%s\t\t%d\t%d%n", s, s.hashCode(), Utils.murmur2(s.getBytes()));
    }
    public static void main(String[] a) {
        single("10001","10002"); single("10002","10001"); // 顺序无关
        single("20003","10007"); single("abc","xyz");
        group("500100"); group("999999999999");
        user("1800000000001"); user("lt-smoke-1");
        raw(""); raw("a"); raw("ab"); raw("kafka"); raw("10001:10002"); raw("0"); raw("63"); raw("你好");
    }
}
