package com.xy.lucky.message.config;

import com.xy.lucky.core.constants.IMConstant;
import com.xy.lucky.core.shard.SessionPartitionResolver;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarable;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.annotation.EnableRabbit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Configuration
@EnableRabbit
@ConditionalOnProperty(prefix = "lucky.im.mq", name = "type", havingValue = "rabbitmq")
public class RabbitTopologyConfig {

    @Value("${lucky.im.message.rabbit.upstream.queue:" + MessageRabbitConstants.UPSTREAM_QUEUE + "}")
    private String upstreamQueueName;

    @Value("${lucky.im.message.rabbit.upstream.routing-key:" + MessageRabbitConstants.UPSTREAM_ROUTING_KEY + "}")
    private String upstreamRoutingKey;

    /** 上行分区数：必须与 connect 侧 lucky.im.message.upstream.partition-count 一致，否则分区消息落不到队列。 */
    @Value("${lucky.im.message.upstream.partition-count:64}")
    private int upstreamPartitionCount;

    /** 分区亲和开关：开启后分区队列由 UpstreamPartitionCoordinator 按归属独占消费，静态监听只消费老单队列。 */
    @Value("${lucky.im.message.partition.affinity-enabled:false}")
    private boolean partitionAffinityEnabled;

    @Value("${lucky.im.message.rabbit.mute.delay-queue:" + MessageRabbitConstants.MUTE_DELAY_QUEUE + "}")
    private String muteDelayQueueName;

    @Value("${lucky.im.message.rabbit.mute.delay-routing-key:" + MessageRabbitConstants.MUTE_DELAY_ROUTING_KEY + "}")
    private String muteDelayRoutingKey;

    @Value("${lucky.im.message.rabbit.mute.release-queue:" + MessageRabbitConstants.MUTE_RELEASE_QUEUE + "}")
    private String muteReleaseQueueName;

    @Value("${lucky.im.message.rabbit.mute.release-routing-key:" + MessageRabbitConstants.MUTE_RELEASE_ROUTING_KEY + "}")
    private String muteReleaseRoutingKey;

    @Value("${lucky.im.message.rabbit.push-offline.queue:" + MessageRabbitConstants.PUSH_OFFLINE_QUEUE + "}")
    private String pushOfflineQueueName;

    @Value("${lucky.im.message.rabbit.push-offline.routing-key:" + MessageRabbitConstants.PUSH_OFFLINE_ROUTING_KEY + "}")
    private String pushOfflineRoutingKey;

    @Value("${lucky.im.message.rabbit.push-offline.dlq:" + MessageRabbitConstants.PUSH_OFFLINE_DLQ + "}")
    private String pushOfflineDlqName;

    @Value("${lucky.im.message.rabbit.push-offline.dlq-routing-key:" + MessageRabbitConstants.PUSH_OFFLINE_DLX_ROUTING_KEY + "}")
    private String pushOfflineDlqRoutingKey;

    /**
     * 启动回显生效的上行分区配置，便于运维与 connect 侧对眼（防两侧配置漂移）。
     * 跨进程配置无法纯代码强一致，故以启动日志 + 运行时降级告警(warnIfOrderingDegraded)双兜底。
     */
    @PostConstruct
    void logPartitionConfig() {
        log.info("上行分区配置(im-message侧): affinity-enabled={}, partition-count={}, 静态监听={}。"
                        + "须与 connect 侧 lucky.im.message.upstream.partition-enabled / partition-count 对齐："
                        + "count 不一致→分区消息落不到队列；affinity 开而 connect 路由关→会话保序静默降级。",
                partitionAffinityEnabled, upstreamPartitionCount,
                partitionAffinityEnabled ? "仅老单队列(分区队列由协调器独占消费)" : "老单队列+全部分区队列(竞争消费)");
    }

    @Bean("imServerExchange")
    public DirectExchange imServerExchange() {
        return new DirectExchange(IMConstant.MQ_EXCHANGE_NAME, true, false);
    }

    @Bean("upstreamQueue")
    public Queue upstreamQueue() {
        return QueueBuilder.durable(upstreamQueueName).build();
    }

    @Bean
    public Binding upstreamBinding(
            @Qualifier("upstreamQueue") Queue upstreamQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(upstreamQueue).to(imServerExchange).with(upstreamRoutingKey);
    }

    /**
     * 上行分区队列拓扑：声明 N 个分区队列 upstream.queue.{p} 并绑定路由键 IM-MESSAGE.{p}。
     * 与老单队列并存（迁移期兼容）；connect 打开分区开关后按会话键路由到对应分区队列。
     */
    @Bean
    public Declarables upstreamPartitionTopology(@Qualifier("imServerExchange") DirectExchange imServerExchange) {
        int n = Math.max(1, upstreamPartitionCount);
        List<Declarable> decls = new ArrayList<>(n * 2);
        for (int p = 0; p < n; p++) {
            Queue q = QueueBuilder.durable(SessionPartitionResolver.partitionedName(upstreamQueueName, p)).build();
            decls.add(q);
            decls.add(BindingBuilder.bind(q).to(imServerExchange)
                    .with(SessionPartitionResolver.partitionedName(upstreamRoutingKey, p)));
        }
        return new Declarables(decls);
    }

    /**
     * 静态监听的队列名。
     * <ul>
     *   <li>亲和<b>关</b>（默认）：老单队列 + N 个分区队列——竞争消费，去掉单队列吞吐瓶颈（里程碑④）。</li>
     *   <li>亲和<b>开</b>：仅老单队列——分区队列改由 {@code UpstreamPartitionCoordinator} 按 HRW 归属独占消费，
     *       实现「同一分区恒定一个实例」的会话亲和（有状态化前提）。</li>
     * </ul>
     * 供 {@code @RabbitListener} 的 SpEL {@code #{upstreamQueueNames}} 引用。
     */
    @Bean("upstreamQueueNames")
    public String[] upstreamQueueNames() {
        int n = Math.max(1, upstreamPartitionCount);
        List<String> names = new ArrayList<>(n + 1);
        names.add(upstreamQueueName);
        if (!partitionAffinityEnabled) {
            for (int p = 0; p < n; p++) {
                names.add(SessionPartitionResolver.partitionedName(upstreamQueueName, p));
            }
        }
        return names.toArray(new String[0]);
    }

    @Bean("muteReleaseQueue")
    public Queue muteReleaseQueue() {
        return QueueBuilder.durable(muteReleaseQueueName).build();
    }

    @Bean("muteDelayQueue")
    public Queue muteDelayQueue() {
        Map<String, Object> args = new HashMap<>(2);
        args.put("x-dead-letter-exchange", IMConstant.MQ_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", muteReleaseRoutingKey);
        return QueueBuilder.durable(muteDelayQueueName).withArguments(args).build();
    }

    @Bean
    public Binding muteDelayBinding(
            @Qualifier("muteDelayQueue") Queue muteDelayQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(muteDelayQueue).to(imServerExchange).with(muteDelayRoutingKey);
    }

    @Bean
    public Binding muteReleaseBinding(
            @Qualifier("muteReleaseQueue") Queue muteReleaseQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(muteReleaseQueue).to(imServerExchange).with(muteReleaseRoutingKey);
    }

    @Bean("pushOfflineQueue")
    public Queue pushOfflineQueue() {
        Map<String, Object> args = new HashMap<>(2);
        args.put("x-dead-letter-exchange", IMConstant.MQ_EXCHANGE_NAME);
        args.put("x-dead-letter-routing-key", pushOfflineDlqRoutingKey);
        return QueueBuilder.durable(pushOfflineQueueName).withArguments(args).build();
    }

    @Bean
    public Binding pushOfflineBinding(
            @Qualifier("pushOfflineQueue") Queue pushOfflineQueue,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(pushOfflineQueue).to(imServerExchange).with(pushOfflineRoutingKey);
    }

    @Bean("pushOfflineDlq")
    public Queue pushOfflineDlq() {
        return QueueBuilder.durable(pushOfflineDlqName).build();
    }

    @Bean
    public Binding pushOfflineDlqBinding(
            @Qualifier("pushOfflineDlq") Queue pushOfflineDlq,
            @Qualifier("imServerExchange") DirectExchange imServerExchange) {
        return BindingBuilder.bind(pushOfflineDlq).to(imServerExchange).with(pushOfflineDlqRoutingKey);
    }
}
