package com.xy.lucky.business.domain.mapper;

import com.xy.lucky.business.api.vo.relationship.FriendProfileVo;
import com.xy.lucky.domain.po.ImFriendshipPo;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 好友列表增量游标：{@code FriendProfileVo.sequence} 必须回填为关系行 update_time 的 UTC epoch 毫秒，
 * 与 {@code contacts(userId, sequence)} 的过滤口径（update_time > cursor）一致，客户端才能真正增量拉取。
 */
class RelationshipMapperSequenceTest {

    private final RelationshipMapper mapper = newMapper();

    private static RelationshipMapper newMapper() {
        RelationshipMapperImpl impl = new RelationshipMapperImpl();
        ReflectionTestUtils.setField(impl, "mappingConverters", new MappingConverters());
        return impl;
    }

    @Test
    void sequenceShouldBeUpdateTimeEpochMillisUtc() {
        long epoch = 1_783_996_144_512L;
        ImFriendshipPo relation = new ImFriendshipPo().setUserId(1L).setFriendId(2L).setRemark("同事");
        relation.setUpdateTime(LocalDateTime.ofInstant(Instant.ofEpochMilli(epoch), ZoneOffset.UTC));
        ImUserDataPo user = new ImUserDataPo().setUserId(2L).setNickname("Bob");

        FriendProfileVo vo = mapper.toFriendProfile(relation, 1L, relation.getRemark(), user);

        assertThat(vo.getSequence()).isEqualTo(epoch);
        assertThat(vo.getFriendId()).isEqualTo(2L);
        assertThat(vo.getRemark()).isEqualTo("同事");
    }

    /** 黑名单页复用同一映射但没有关系行：sequence 保持 null，不得 NPE。 */
    @Test
    void sequenceShouldBeNullWithoutRelationRow() {
        ImUserDataPo user = new ImUserDataPo().setUserId(2L).setNickname("Bob");

        FriendProfileVo vo = mapper.toFriendProfile(null, 1L, null, user);

        assertThat(vo.getSequence()).isNull();
        assertThat(vo.getName()).isEqualTo("Bob");
    }
}
