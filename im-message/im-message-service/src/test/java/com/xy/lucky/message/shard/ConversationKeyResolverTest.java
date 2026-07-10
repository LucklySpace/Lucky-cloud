package com.xy.lucky.message.shard;

import com.xy.lucky.core.shard.ConversationKeyResolver;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationKeyResolverTest {

    @Test
    void singleKeyShouldBeSymmetric() {
        // A→B 与 B→A 必须同键、同分区（会话亲和的前提）
        assertThat(ConversationKeyResolver.singleConversationKey("100", "200"))
                .isEqualTo(ConversationKeyResolver.singleConversationKey("200", "100"));
        assertThat(ConversationKeyResolver.singlePartition("100", "200", 64))
                .isEqualTo(ConversationKeyResolver.singlePartition("200", "100", 64));
    }

    @Test
    void groupKeyIsGroupId() {
        assertThat(ConversationKeyResolver.groupConversationKey("  777 ")).isEqualTo("777");
        int p = ConversationKeyResolver.groupPartition("777", 64);
        assertThat(p).isGreaterThanOrEqualTo(0).isLessThan(64);
        // 确定性
        assertThat(ConversationKeyResolver.groupPartition("777", 64)).isEqualTo(p);
    }

    @Test
    void differentConversationsSpreadAcrossPartitions() {
        // 不同会话应能落到不同分区（抽样几个不全相同即可，防退化为单分区）
        java.util.Set<Integer> partitions = new java.util.HashSet<>();
        for (int i = 0; i < 200; i++) {
            partitions.add(ConversationKeyResolver.singlePartition("u" + i, "peer", 64));
        }
        assertThat(partitions.size()).isGreaterThan(1);
    }

    @Test
    void partitionInRange() {
        for (int i = 0; i < 1000; i++) {
            int p = ConversationKeyResolver.singlePartition(String.valueOf(i), String.valueOf(i * 7 + 3), 64);
            assertThat(p).isGreaterThanOrEqualTo(0).isLessThan(64);
        }
    }
}
