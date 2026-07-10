package com.xy.lucky.message.shard;

import com.xy.lucky.core.shard.PartitionAssignor;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.SortedSet;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 Rendezvous(HRW) 分配器的四大不变量：确定性、单主全覆盖、均衡、最小扰动。
 * 这些是 rebalance/故障转移正确性的地基。
 */
class PartitionAssignorTest {

    private static final int N = 256;

    private static List<String> members(int count) {
        List<String> m = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            m.add("10.0.0." + i + ":9100");
        }
        return m;
    }

    @Test
    void deterministic() {
        List<String> members = members(5);
        SortedSet<Integer> a = PartitionAssignor.assign(N, members.get(2), members);
        SortedSet<Integer> b = PartitionAssignor.assign(N, members.get(2), members);
        assertThat(a).isEqualTo(b);
        // 成员顺序打乱不影响结果（顺序无关）
        List<String> shuffled = new ArrayList<>(members);
        java.util.Collections.reverse(shuffled);
        assertThat(PartitionAssignor.assign(N, members.get(2), shuffled)).isEqualTo(a);
    }

    @Test
    void everyPartitionOwnedByExactlyOneMember() {
        List<String> members = members(4);
        Set<Integer> union = new HashSet<>();
        int totalOwned = 0;
        for (String self : members) {
            SortedSet<Integer> owned = PartitionAssignor.assign(N, self, members);
            for (int p : owned) {
                assertThat(union.add(p)).as("分区 %s 被多个成员同时拥有", p).isTrue();
            }
            totalOwned += owned.size();
        }
        // 全覆盖 + 互斥：并集恰为全部分区，累计数量无重叠
        assertThat(union).hasSize(N);
        assertThat(totalOwned).isEqualTo(N);
    }

    @Test
    void reasonablyBalanced() {
        int m = 8;
        List<String> members = members(m);
        int ideal = N / m;
        for (String self : members) {
            int owned = PartitionAssignor.assign(N, self, members).size();
            // 允许 ±60% 抖动（HRW 是概率均衡，256/8=32，区间约 [12,52]）
            assertThat(owned)
                    .as("成员 %s 分到 %s 个分区，偏离理想 %s 过大", self, owned, ideal)
                    .isBetween((int) (ideal * 0.4), (int) (ideal * 1.6));
        }
    }

    @Test
    void memberJoinMovesAboutOneOverM_andNeverReshufflesUntouchedOwners() {
        List<String> before = members(4);
        // 记录加入前的全量归属
        String[] ownerBefore = owners(before);
        List<String> after = new ArrayList<>(before);
        String joiner = "10.0.0.99:9100";
        after.add(joiner);
        String[] ownerAfter = owners(after);

        int moved = 0;
        for (int p = 0; p < N; p++) {
            if (!ownerBefore[p].equals(ownerAfter[p])) {
                moved++;
                // 迁移的分区只能是「流向新成员」——绝不能在两个老成员间无谓搬迁
                assertThat(ownerAfter[p]).as("分区 %s 迁移目标应为新成员", p).isEqualTo(joiner);
            }
        }
        // 约 N/M(=256/5≈51) 迁移；给宽松上界防偶发
        assertThat(moved).isGreaterThan(0).isLessThan(N / 3);
    }

    @Test
    void memberLeaveOnlyRedistributesItsOwnPartitions() {
        List<String> before = members(5);
        String leaver = before.get(2);
        String[] ownerBefore = owners(before);
        List<String> after = new ArrayList<>(before);
        after.remove(leaver);
        String[] ownerAfter = owners(after);

        for (int p = 0; p < N; p++) {
            if (ownerBefore[p].equals(leaver)) {
                // 离开者的分区必须被别的存活成员接管
                assertThat(ownerAfter[p]).isNotEqualTo(leaver);
                assertThat(after).contains(ownerAfter[p]);
            } else {
                // 未涉及的分区原地不动（最小扰动的核心保证）
                assertThat(ownerAfter[p])
                        .as("分区 %s 原主 %s 未离开，不应改变归属", p, ownerBefore[p])
                        .isEqualTo(ownerBefore[p]);
            }
        }
    }

    @Test
    void selfNotInMembersOwnsNothing() {
        List<String> members = members(3);
        assertThat(PartitionAssignor.assign(N, "10.0.0.404:9100", members)).isEmpty();
    }

    @Test
    void degenerateInputs() {
        assertThat(PartitionAssignor.assign(N, "a", List.of())).isEmpty();
        assertThat(PartitionAssignor.assign(N, "a", null)).isEmpty();
        assertThat(PartitionAssignor.assign(0, "a", List.of("a"))).isEmpty();
        assertThat(PartitionAssignor.assign(-1, "a", List.of("a"))).isEmpty();
        // 单成员独占全部
        assertThat(PartitionAssignor.assign(N, "solo", List.of("solo"))).hasSize(N);
        assertThat(PartitionAssignor.ownerOf(0, Arrays.asList((String) null))).isNull();
    }

    private static String[] owners(List<String> members) {
        String[] owner = new String[N];
        for (int p = 0; p < N; p++) {
            owner[p] = PartitionAssignor.ownerOf(p, members);
        }
        return owner;
    }
}
