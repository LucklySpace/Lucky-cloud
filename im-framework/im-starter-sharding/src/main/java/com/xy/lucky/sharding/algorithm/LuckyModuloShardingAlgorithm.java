package com.xy.lucky.sharding.algorithm;

import org.apache.shardingsphere.sharding.api.sharding.standard.PreciseShardingValue;
import org.apache.shardingsphere.sharding.api.sharding.standard.RangeShardingValue;
import org.apache.shardingsphere.sharding.api.sharding.standard.StandardShardingAlgorithm;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;

/** Deterministic modulo algorithm usable for either database or table targets. */
public final class LuckyModuloShardingAlgorithm implements StandardShardingAlgorithm<Comparable<?>> {

    public static final String TYPE = "LUCKY_MODULO";
    private String salt = "";

    @Override
    public String doSharding(
            Collection<String> availableTargetNames,
            PreciseShardingValue<Comparable<?>> shardingValue) {
        List<String> targets = orderedTargets(availableTargetNames);
        long hash = stableHash(shardingValue.getValue());
        return targets.get(Math.floorMod(hash, targets.size()));
    }

    @Override
    public Collection<String> doSharding(
            Collection<String> availableTargetNames,
            RangeShardingValue<Comparable<?>> shardingValue) {
        return orderedTargets(availableTargetNames);
    }

    @Override
    public void init(Properties properties) {
        this.salt = properties == null ? "" : properties.getProperty("salt", "");
    }

    @Override
    public String getType() {
        return TYPE;
    }

    private List<String> orderedTargets(Collection<String> availableTargetNames) {
        if (availableTargetNames == null || availableTargetNames.isEmpty()) {
            throw new IllegalArgumentException("Sharding target collection must not be empty");
        }
        return availableTargetNames.stream().sorted(Comparator.naturalOrder()).toList();
    }

    private long stableHash(Object value) {
        if (value == null) {
            throw new IllegalArgumentException("Sharding value must not be null");
        }
        if (salt.isEmpty() && value instanceof Number number) {
            return number.longValue();
        }
        byte[] bytes = (salt + value).getBytes(StandardCharsets.UTF_8);
        long hash = 0xcbf29ce484222325L;
        for (byte current : bytes) {
            hash ^= current & 0xffL;
            hash *= 0x100000001b3L;
        }
        return hash;
    }
}
