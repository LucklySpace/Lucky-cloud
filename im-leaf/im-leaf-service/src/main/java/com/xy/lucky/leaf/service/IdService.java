package com.xy.lucky.leaf.service;

import com.xy.lucky.core.model.IMetaId;
import com.xy.lucky.leaf.core.IDGen;
import com.xy.lucky.leaf.model.IdMetaInfo;
import com.xy.lucky.leaf.repository.IdMetaInfoRepository;
import com.xy.lucky.leaf.utils.StrategyContext;
import com.xy.lucky.rpc.api.leaf.ImIdDubboService;
import org.apache.dubbo.config.annotation.DubboService;
import org.hibernate.service.spi.ServiceException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * ID服务类
 * 提供多种ID生成策略的统一入口
 */
@DubboService
public class IdService implements ImIdDubboService {

    /**
     * 策略上下文
     */
    private final StrategyContext<IDGen> strategyContext;

    /**
     * 构造函数，注入各种ID生成策略实现
     *
     * @param snowflakeGen Snowflake算法实现
     * @param redisGen     Redis段模式实现
     * @param uidGen       UID实现
     * @param uuidGen      UUID实现
     */

    public IdService(
            @Autowired @Qualifier("snowflakeIDGen") IDGen snowflakeGen,
            @Autowired @Qualifier("redisSegmentIDGen") IDGen redisGen,
            @Autowired @Qualifier("uidIDGen") IDGen uidGen,
            @Autowired @Qualifier("uuidIDGen") IDGen uuidGen) {

        this.strategyContext = new StrategyContext<>();
        // 在构造时统一注册
        this.strategyContext
                .register("snowflake", snowflakeGen)
                .register("redis", redisGen)
                .register("uid", uidGen)
                .register("uuid", uuidGen);

        // 一次性调用 init，确保各实现完成内部准备
        this.strategyContext.getAllStrategies().values().forEach(IDGen::init);

    }

    /**
     * 根据类型和业务标识生成单个ID
     *
     * @param type 策略类型
     * @param key  业务标识
     * @return 生成的ID对象
     */
    public IMetaId generateId(String type, String key) {
        return strategyContext.getStrategy(type).getId(key);
    }


    public Mono<IMetaId> generateIdAsync(String type, String key) {
        return strategyContext.getStrategy(type).get(key);
    }

    /**
     * 根据类型和业务标识批量生成ID
     *
     * @param type  策略类型
     * @param key   业务标识
     * @param count 生成数量
     * @return 生成的ID列表
     */
    public List<IMetaId> generateIds(String type, String key, Integer count) {
        List<IMetaId> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            IMetaId id = generateId(type, key);
            if (id != null) {
                ids.add(id);
            }
        }
        return ids;
    }

    public Mono<List<IMetaId>> generateIdsAsync(String type, String key, Integer count) {
        return Flux.range(0, count)
                .concatMap(i -> generateIdAsync(type, key))
                .collectList();
    }
}
