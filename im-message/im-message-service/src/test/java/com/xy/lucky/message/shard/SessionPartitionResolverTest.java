package com.xy.lucky.message.shard;

import com.xy.lucky.core.shard.SessionPartitionResolver;
import org.junit.jupiter.api.Test;

import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

class SessionPartitionResolverTest {

    @Test
    void partitionShouldBeDeterministicAndInRange() {
        long sessionId = 123456789012345L;
        int n = 256;
        int p = SessionPartitionResolver.partitionOf(sessionId, n);
        assertThat(p).isGreaterThanOrEqualTo(0).isLessThan(n);
        // 确定性：同一入参恒等
        assertThat(SessionPartitionResolver.partitionOf(sessionId, n)).isEqualTo(p);
    }

    @Test
    void stringAndLongOverloadsShouldAgree() {
        long sessionId = 987654321098765L;
        assertThat(SessionPartitionResolver.partitionOf(String.valueOf(sessionId), 256))
                .isEqualTo(SessionPartitionResolver.partitionOf(sessionId, 256));
    }

    @Test
    void colocationWithTableShardWhenNDividesTableShards() {
        // 分区数整除 256 时：partition == (session_id % 256) % N，保证队列分区与表分片共置
        int n = 32; // 32 | 256
        for (int i = 0; i < 5000; i++) {
            long sid = ThreadLocalRandom.current().nextLong();
            int partition = SessionPartitionResolver.partitionOf(sid, n);
            int tableShard = Math.floorMod(sid, SessionPartitionResolver.TABLE_SHARDS);
            assertThat(partition).isEqualTo(Math.floorMod(tableShard, n));
        }
    }

    @Test
    void negativeAndEdgeCasesAreSafe() {
        assertThat(SessionPartitionResolver.partitionOf(-1L, 256)).isBetween(0, 255);
        assertThat(SessionPartitionResolver.partitionOf(100L, 1)).isZero();
        assertThat(SessionPartitionResolver.partitionOf(100L, 0)).isZero();
        assertThat(SessionPartitionResolver.partitionOf((String) null, 256)).isZero();
        assertThat(SessionPartitionResolver.partitionOf("not-a-number", 256)).isBetween(0, 255);
    }

    @Test
    void distributionShouldBeReasonablyEven() {
        int n = 64;
        int[] buckets = new int[n];
        int total = 200_000;
        for (int i = 0; i < total; i++) {
            buckets[SessionPartitionResolver.partitionOf(ThreadLocalRandom.current().nextLong(), n)]++;
        }
        double expected = (double) total / n;
        for (int c : buckets) {
            // 每桶偏差 < 25%，排除严重倾斜
            assertThat(Math.abs(c - expected) / expected).isLessThan(0.25);
        }
    }

    @Test
    void partitionedNameShouldBeStableJoin() {
        assertThat(SessionPartitionResolver.partitionedName("im.message.upstream.queue", 37))
                .isEqualTo("im.message.upstream.queue.37");
    }
}
