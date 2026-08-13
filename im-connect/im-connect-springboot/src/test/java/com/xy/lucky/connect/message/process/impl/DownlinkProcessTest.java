package com.xy.lucky.connect.message.process.impl;

import com.xy.lucky.connect.channel.UserChannelMap;
import com.xy.lucky.connect.message.EncodedDownlink;
import com.xy.lucky.connect.message.process.MessageProcess;
import com.xy.lucky.core.enums.IMDeviceType;
import com.xy.lucky.core.enums.IMessageType;
import com.xy.lucky.core.model.IMessageWrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 下行扇出（fan-out）回归护栏：{@link SingleMessageProcess} 与 {@link GroupMessageProcess}。
 *
 * <p>这两个处理器是「把一条消息推给目标用户各在线设备通道」的核心，此前零覆盖。即将有一次重构
 * 把它们共用的扇出逻辑抽成一个 helper，本测试在重构前钉死其可观测行为，任何行为漂移都应变红：
 * <ol>
 *   <li>用哪个通道解析器、用什么参数（userId / targetDeviceGroup 决定 per-device「按槽推」）；</li>
 *   <li>每个可写通道恰好收到一次推送；</li>
 *   <li>ids 为空/null 时不做任何通道查找、不推送、不抛异常；</li>
 *   <li>用户无在线通道时优雅跳过；</li>
 *   <li>不可写 / 失活通道被 {@code pushIfWritable} 丢弃，兄弟可写通道照推；</li>
 *   <li>外层 try/catch 收敛推送异常——{@code dispose} 永不向外抛。</li>
 * </ol>
 *
 * <p>两个处理器结构完全一致，故共用同一份契约（{@link DownlinkContract}），由两个 {@link Nested}
 * 子类分别注入被测实例与期望消息类型，保证两侧逐条场景等价覆盖。
 */
class DownlinkProcessTest {

    /**
     * 共享契约：所有场景在此定义，子类只提供「被测处理器」与「期望的支持类型」。
     */
    abstract static class DownlinkContract {

        UserChannelMap userChannelMap;
        MessageProcess<Object> process;

        /** 由子类构造具体处理器（构造入参即被 mock 的 UserChannelMap）。 */
        abstract MessageProcess<Object> create(UserChannelMap userChannelMap);

        /** 该处理器声明支持的消息类型（SINGLE_MESSAGE / GROUP_MESSAGE）。 */
        abstract IMessageType expectedType();

        @BeforeEach
        void init() {
            userChannelMap = mock(UserChannelMap.class);
            process = create(userChannelMap);
        }

        private IMessageWrap<Object> wrap(List<String> ids) {
            return new IMessageWrap<Object>().setCode(expectedType().getCode()).setIds(ids);
        }

        private EncodedDownlink readDownlink(EmbeddedChannel channel, IMessageWrap<?> expectedWrap) {
            Object outbound = channel.readOutbound();
            assertThat(outbound).isInstanceOf(EncodedDownlink.class);
            EncodedDownlink downlink = (EncodedDownlink) outbound;
            assertThat(downlink.wrap()).isSameAs(expectedWrap);
            return downlink;
        }

        // ---------- 场景 1：happy fan-out（无 targetDeviceGroup → 走 getChannelsByUser） ----------

        /**
         * N 个目标 id、每个 id 解析出一到多个可写通道 → 每个可写通道恰好收到一次推送，
         * 且解析走「全设备通道」路径 getChannelsByUser(userId)（未带 targetDeviceGroup）。
         */
        @Test
        void fansOutExactlyOnePushToEachWritableChannel() {
            EmbeddedChannel u1a = new EmbeddedChannel();
            EmbeddedChannel u1b = new EmbeddedChannel();
            EmbeddedChannel u2a = new EmbeddedChannel();
            when(userChannelMap.getChannelsByUser("u1")).thenReturn(List.of(u1a, u1b));
            when(userChannelMap.getChannelsByUser("u2")).thenReturn(List.of(u2a));

            IMessageWrap<Object> msg = wrap(List.of("u1", "u2"));
            process.dispose(msg);

            // 每个通道恰好收到一次，且就是这条消息（第二次 read 应为空 → 只推了一次）
            EncodedDownlink shared = readDownlink(u1a, msg);
            assertThat((Object) u1a.readOutbound()).isNull();
            assertThat(readDownlink(u1b, msg)).isSameAs(shared);
            assertThat((Object) u1b.readOutbound()).isNull();
            assertThat(readDownlink(u2a, msg)).isSameAs(shared);
            assertThat((Object) u2a.readOutbound()).isNull();

            // 解析器与参数：每个 id 各查一次「全设备通道」，绝不走「按槽推」
            verify(userChannelMap).getChannelsByUser("u1");
            verify(userChannelMap).getChannelsByUser("u2");
            verify(userChannelMap, never()).getChannelsByUserAndGroup(any(), any());

            u1a.finishAndReleaseAll();
            u1b.finishAndReleaseAll();
            u2a.finishAndReleaseAll();
        }

        // ---------- 场景 1b：per-device「按槽推」（带 targetDeviceGroup → 走 getChannelsByUserAndGroup） ----------

        /**
         * 带 targetDeviceGroup 时解析必须改走 getChannelsByUserAndGroup(userId, group)，
         * 只投对应设备槽的通道；这是 per-device 同步批的定向语义，重构必须保持。
         */
        @Test
        void routesToSingleDeviceSlotWhenTargetDeviceGroupPresent() {
            EmbeddedChannel slot = new EmbeddedChannel();
            when(userChannelMap.getChannelsByUserAndGroup("u1", IMDeviceType.DeviceGroup.MOBILE))
                    .thenReturn(List.of(slot));

            IMessageWrap<Object> msg = wrap(List.of("u1")).setTargetDeviceGroup("MOBILE");
            process.dispose(msg);

            readDownlink(slot, msg);
            verify(userChannelMap).getChannelsByUserAndGroup("u1", IMDeviceType.DeviceGroup.MOBILE);
            verify(userChannelMap, never()).getChannelsByUser(any());

            slot.finishAndReleaseAll();
        }

        // ---------- 场景 2：ids 为空 / null → 不查、不推、不抛 ----------

        @Test
        void doesNothingWhenIdsEmpty() {
            assertThatCode(() -> process.dispose(wrap(Collections.emptyList())))
                    .doesNotThrowAnyException();
            verifyNoInteractions(userChannelMap);
        }

        @Test
        void doesNothingWhenIdsNull() {
            // 默认构造的 wrap，ids 为 null
            IMessageWrap<Object> msg = new IMessageWrap<Object>().setCode(expectedType().getCode());
            assertThatCode(() -> process.dispose(msg)).doesNotThrowAnyException();
            verifyNoInteractions(userChannelMap);
        }

        // ---------- 场景 3：用户无在线通道 → 优雅跳过 ----------

        /**
         * 某 id 解析出空通道集 → 跳过（不抛异常），同批中有通道的其他用户照常收到推送。
         */
        @Test
        void skipsUserWithNoChannelsButStillPushesOthers() {
            EmbeddedChannel u2a = new EmbeddedChannel();
            when(userChannelMap.getChannelsByUser("u1")).thenReturn(Collections.emptyList());
            when(userChannelMap.getChannelsByUser("u2")).thenReturn(List.of(u2a));

            IMessageWrap<Object> msg = wrap(List.of("u1", "u2"));
            assertThatCode(() -> process.dispose(msg)).doesNotThrowAnyException();

            readDownlink(u2a, msg);
            verify(userChannelMap).getChannelsByUser("u1");
            verify(userChannelMap).getChannelsByUser("u2");

            u2a.finishAndReleaseAll();
        }

        // ---------- 场景 4：不可写 / 失活通道被丢弃，兄弟可写通道照推 ----------

        /**
         * 解析出的通道 isActive 但 !isWritable（慢消费者逼近高水位）→ 被 pushIfWritable 丢弃，
         * 不写出；同一 id 下的兄弟可写通道仍被推送。
         */
        @Test
        void skipsNonWritableChannelButPushesWritableSibling() {
            Channel notWritable = mock(Channel.class);
            when(notWritable.isActive()).thenReturn(true);
            when(notWritable.isWritable()).thenReturn(false);
            EmbeddedChannel writable = new EmbeddedChannel();
            when(userChannelMap.getChannelsByUser("u1")).thenReturn(List.of(notWritable, writable));

            IMessageWrap<Object> msg = wrap(List.of("u1"));
            process.dispose(msg);

            // 不可写通道一次都不写
            verify(notWritable, never()).writeAndFlush(any());
            verify(notWritable, never()).writeAndFlush(any(), any());
            // 可写兄弟照推
            readDownlink(writable, msg);

            writable.finishAndReleaseAll();
        }

        /**
         * 解析出的通道已失活（!isActive）→ 同样被丢弃，不写出；兄弟可写通道照推。
         */
        @Test
        void skipsInactiveChannelButPushesWritableSibling() {
            Channel inactive = mock(Channel.class);
            when(inactive.isActive()).thenReturn(false);
            EmbeddedChannel writable = new EmbeddedChannel();
            when(userChannelMap.getChannelsByUser("u1")).thenReturn(List.of(inactive, writable));

            IMessageWrap<Object> msg = wrap(List.of("u1"));
            process.dispose(msg);

            verify(inactive, never()).writeAndFlush(any());
            verify(inactive, never()).writeAndFlush(any(), any());
            readDownlink(writable, msg);

            writable.finishAndReleaseAll();
        }

        // ---------- 场景 5：推送异常被外层 try/catch 收敛，dispose 永不外抛 ----------

        /**
         * 单个通道推送时抛异常 → 被 {@code dispose} 的外层 try/catch 收敛，方法不向外抛；
         * 抛错通道之前已处理的可写通道其推送不受影响。
         *
         * <p>注意：现结构是「整段循环外包一个 try/catch」，因此该保证是<b>异常收敛</b>
         * （dispose 不外抛），而非「抛错通道之后的通道仍被推」。重构抽 helper 时必须保住这条收敛线。
         */
        @Test
        void containsChannelPushExceptionWithoutPropagating() {
            EmbeddedChannel good = new EmbeddedChannel();
            Channel failing = mock(Channel.class);
            when(failing.isActive()).thenReturn(true);
            when(failing.isWritable()).thenReturn(true);
            when(failing.voidPromise()).thenReturn(mock(ChannelPromise.class));
            when(failing.writeAndFlush(any(), any())).thenThrow(new RuntimeException("boom"));
            // good 在前、failing 在后：good 先被推，failing 抛错被外层收敛
            when(userChannelMap.getChannelsByUser("u1")).thenReturn(List.of(good, failing));

            IMessageWrap<Object> msg = wrap(List.of("u1"));
            assertThatCode(() -> process.dispose(msg)).doesNotThrowAnyException();

            // 抛错前已处理的可写通道确实收到了推送
            readDownlink(good, msg);

            good.finishAndReleaseAll();
        }

        // ---------- 类型注册 ----------

        @Test
        void reportsSupportedType() {
            assertThat(process.getSupportedType()).isEqualTo(expectedType());
        }
    }

    @Nested
    class SingleMessageProcessDownlink extends DownlinkContract {
        @Override
        MessageProcess<Object> create(UserChannelMap userChannelMap) {
            return new SingleMessageProcess(userChannelMap);
        }

        @Override
        IMessageType expectedType() {
            return IMessageType.SINGLE_MESSAGE;
        }
    }

    @Nested
    class GroupMessageProcessDownlink extends DownlinkContract {
        @Override
        MessageProcess<Object> create(UserChannelMap userChannelMap) {
            return new GroupMessageProcess(userChannelMap);
        }

        @Override
        IMessageType expectedType() {
            return IMessageType.GROUP_MESSAGE;
        }
    }
}
