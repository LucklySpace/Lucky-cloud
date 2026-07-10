package com.xy.lucky.leaf.service;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.core.IdGeneratorRegistry;
import com.xy.lucky.rpc.api.leaf.ImIdDubboService;
import lombok.RequiredArgsConstructor;
import org.apache.dubbo.config.annotation.DubboService;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 分布式 ID 生成服务，统一 REST 与 Dubbo 入口。
 */
@DubboService
@RequiredArgsConstructor
public class IdService implements ImIdDubboService {

    private static final int MAX_BATCH_SIZE = 1000;
    private static final int MAX_KEY_LENGTH = 128;
    private static final Pattern KEY_PATTERN = Pattern.compile("^[a-zA-Z0-9:_-]+$");

    private final IdGeneratorRegistry registry;

    private static void validateKey(String key) {
        if (!StringUtils.hasText(key)) {
            throw new IllegalArgumentException("Business key must not be blank");
        }
        if (key.length() > MAX_KEY_LENGTH || !KEY_PATTERN.matcher(key).matches()) {
            throw new IllegalArgumentException("Business key contains unsupported characters");
        }
    }

    private static int validateCount(Integer count) {
        if (count == null || count < 1) {
            throw new IllegalArgumentException("Count must be at least 1");
        }
        if (count > MAX_BATCH_SIZE) {
            throw new IllegalArgumentException("Count must not exceed " + MAX_BATCH_SIZE);
        }
        return count;
    }

    @Override
    public IMetaId generateId(String type, String key) {
        validateKey(key);
        return registry.require(type).getId(key);
    }

    public Mono<IMetaId> generateIdAsync(String type, String key) {
        validateKey(key);
        return registry.require(type).get(key);
    }

    @Override
    public List<IMetaId> generateIds(String type, String key, Integer count) {
        validateKey(key);
        int batchSize = validateCount(count);
        List<IMetaId> ids = new ArrayList<>(batchSize);
        IDGen generator = registry.require(type);
        for (int i = 0; i < batchSize; i++) {
            ids.add(generator.getId(key));
        }
        return ids;
    }

    public Mono<List<IMetaId>> generateIdsAsync(String type, String key, Integer count) {
        validateKey(key);
        int batchSize = validateCount(count);
        IDGen generator = registry.require(type);
        return Flux.range(0, batchSize)
                .concatMap(i -> generator.get(key))
                .collectList();
    }
}
