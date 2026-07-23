package com.xy.lucky.message.message;

import com.xy.lucky.domain.po.ImChatPo;
import com.xy.lucky.domain.support.SessionMessageHead;
import com.xy.lucky.message.config.MessageRpcClients;
import com.xy.lucky.message.repository.MessageDataRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ChatViewCoalescerTest {

    @Mock
    private MessageDataRepository repository;
    @Mock
    private MessageRpcClients rpcClients;

    private ChatViewCoalescer coalescer;

    @BeforeEach
    void setUp() {
        coalescer = new ChatViewCoalescer(repository, rpcClients);
        ReflectionTestUtils.setField(coalescer, "coalesceMs", 100_000L);
        ReflectionTestUtils.setField(coalescer, "maxEntries", 8_192);
    }

    @Test
    void receiverEventsShouldMergeIntoOneDelta() {
        when(repository.incrementChatViewBy(any(ImChatPo.class), eq(false), eq(2))).thenReturn(true);

        coalescer.enqueue(10L, 20L, head(1L), false);
        coalescer.enqueue(10L, 20L, head(2L), false);
        flush();

        verify(repository).incrementChatViewBy(any(ImChatPo.class), eq(false), eq(2));
    }

    @Test
    void senderThenReceiverMustResetBeforeIncrementing() {
        when(repository.incrementChatViewBy(any(ImChatPo.class), eq(true), eq(0))).thenReturn(true);
        when(repository.incrementChatViewBy(any(ImChatPo.class), eq(false), eq(1))).thenReturn(true);

        coalescer.enqueue(10L, 20L, head(1L), true);
        coalescer.enqueue(10L, 20L, head(2L), false);
        flush();

        InOrder order = inOrder(repository);
        ArgumentCaptor<ImChatPo> reset = ArgumentCaptor.forClass(ImChatPo.class);
        ArgumentCaptor<ImChatPo> received = ArgumentCaptor.forClass(ImChatPo.class);
        order.verify(repository).incrementChatViewBy(reset.capture(), eq(true), eq(0));
        order.verify(repository).incrementChatViewBy(received.capture(), eq(false), eq(1));
        org.assertj.core.api.Assertions.assertThat(reset.getValue().getSequence()).isEqualTo(1L);
        org.assertj.core.api.Assertions.assertThat(received.getValue().getSequence()).isEqualTo(2L);
    }

    @Test
    void receiverThenSenderShouldDiscardEarlierUnreadDelta() {
        when(repository.incrementChatViewBy(any(ImChatPo.class), eq(true), eq(0))).thenReturn(true);

        coalescer.enqueue(10L, 20L, head(1L), false);
        coalescer.enqueue(10L, 20L, head(2L), true);
        flush();

        verify(repository).incrementChatViewBy(any(ImChatPo.class), eq(true), eq(0));
    }

    private void flush() {
        ReflectionTestUtils.invokeMethod(coalescer, "flushAll");
    }

    private SessionMessageHead head(long sequence) {
        return new SessionMessageHead(sequence, 10L, 30L, 101, "m" + sequence,
                LocalDateTime.now(), sequence, "t" + sequence, null, null);
    }
}
