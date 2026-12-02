package com.xy.lucky.push.provider;

import com.xy.lucky.push.domain.PushDevicePo;
import com.xy.lucky.push.domain.PushTaskPo;
import com.xy.lucky.resilience.ResilientCallExecutor;
import com.xy.lucky.rpc.api.push.enums.PushChannel;
import com.xy.lucky.rpc.api.push.enums.PushResultStatus;
import io.github.resilience4j.bulkhead.BulkheadFullException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * 推送厂商出口保护器。
 *
 * <p>熔断器按厂商通道隔离，单个厂商故障不会拖垮其它通道。这里只做并发隔离和快速失败，
 * 不在进程内重试非幂等发送；失败结果交回任务表，由既有设备级去重和持久化重试闭环处理。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PushProviderGuard {

    private static final String CIRCUIT_OPEN = "CIRCUIT_OPEN";
    private static final String BULKHEAD_FULL = "BULKHEAD_FULL";
    private static final String PROVIDER_ERROR = "PROVIDER_ERROR";

    private final ResilientCallExecutor resilientCallExecutor;

    public ProviderPushResult send(PushProvider provider, PushDevicePo device, PushTaskPo task) {
        try {
            return resilientCallExecutor.execute(instanceName(provider.channel()), () -> invoke(provider, device, task));
        } catch (ProviderFailureException exception) {
            return exception.result();
        } catch (CallNotPermittedException exception) {
            return ProviderPushResult.failed(CIRCUIT_OPEN, "push provider circuit is open");
        } catch (BulkheadFullException exception) {
            return ProviderPushResult.failed(BULKHEAD_FULL, "push provider concurrency limit reached");
        } catch (Exception exception) {
            log.warn("推送厂商调用异常: channel={}, exception={}",
                    provider.channel(), exception.getClass().getSimpleName());
            return ProviderPushResult.failed(PROVIDER_ERROR, "push provider call failed");
        }
    }

    private ProviderPushResult invoke(PushProvider provider, PushDevicePo device, PushTaskPo task) {
        ProviderPushResult result = provider.send(device, task);
        if (result == null) {
            throw new IllegalStateException("push provider returned null result");
        }
        if (result.status() == PushResultStatus.FAILED) {
            throw new ProviderFailureException(result);
        }
        return result;
    }

    private static String instanceName(PushChannel channel) {
        return "push-" + channel.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static final class ProviderFailureException extends RuntimeException {

        private final ProviderPushResult result;

        private ProviderFailureException(ProviderPushResult result) {
            super(result.errorCode(), null, false, false);
            this.result = result;
        }

        private ProviderPushResult result() {
            return result;
        }
    }
}
