package com.xy.lucky.message.chaos;

import com.xy.lucky.domain.po.ImOfflineMessagePo;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.domain.mapper.OfflineMessageMapper;
import com.xy.lucky.message.message.offline.DatabaseOfflineMessageService;
import com.xy.lucky.message.message.offline.OfflineMessageRecord;
import com.xy.lucky.message.message.offline.RedisOfflineMessageService;
import com.xy.lucky.rpc.api.database.offline.ImOfflineMessageDubboService;
import com.xy.lucky.rpc.api.leaf.ImBizIdDubboService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 混沌/降级（Layer 3）：数据库离线服务不可用时，离线消息必须<b>降级落 Redis</b>、不丢。
 *
 * <p>这是纯逻辑的降级验证（依赖抛异常→兜底），确定性、无需真基础设施——覆盖「DB 挂了消息不丢」这一关键路径。
 * 真正的基础设施级混沌（toxiproxy 给 Redis/MQ/DB 注延迟/断连）见 docs/verification.md 的混沌路线。
 */
class OfflineDbDownChaosTest {

    @Test
    void offlineStoreFallsBackToRedisWhenDatabaseDubboThrows() {
        RedisOfflineMessageService redis = mock(RedisOfflineMessageService.class);
        OfflineMessageMapper mapper = mock(OfflineMessageMapper.class);
        MessageRpcClients rpcClients = mock(MessageRpcClients.class);
        ImBizIdDubboService bizId = mock(ImBizIdDubboService.class);
        ImOfflineMessageDubboService offlineDubbo = mock(ImOfflineMessageDubboService.class);

        when(rpcClients.getBizIdService()).thenReturn(bizId);
        when(bizId.nextOfflineMessageId()).thenReturn(1L);
        when(mapper.toPo(anyLong(), anyLong(), any(OfflineMessageRecord.class),
                any(LocalDateTime.class), any(LocalDateTime.class))).thenReturn(new ImOfflineMessagePo());
        // 模拟 DB 离线服务挂掉：create 抛异常
        when(offlineDubbo.create(any(ImOfflineMessagePo.class))).thenThrow(new RuntimeException("db down"));

        DatabaseOfflineMessageService service = new DatabaseOfflineMessageService(redis, mapper, rpcClients);
        ReflectionTestUtils.setField(service, "offlineMessageDubboService", offlineDubbo); // @DubboReference 字段

        OfflineMessageRecord record = OfflineMessageRecord.builder()
                .messageId(1001L).messageType(1000).payload("{\"code\":1000}").build();

        service.store("100", record);

        // 降级不变量：DB 抛异常 → 落 Redis，离线消息不丢
        verify(redis, times(1)).store(eq("100"), eq(record));
    }
}
