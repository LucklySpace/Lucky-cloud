package com.xy.lucky.rpc.api.leaf;

import com.xy.lucky.core.model.IMetaId;

/**
 * IMetaId 取值与类型转换工具。
 */
public final class IdMetaIds {

    private IdMetaIds() {
    }

    /**
     * 按 metaId → longId → stringId 优先级解析实际 ID 值。
     */
    public static Object resolveValue(IMetaId metaId) {
        if (metaId == null) {
            return null;
        }
        if (metaId.getMetaId() != null) {
            return metaId.getMetaId();
        }
        if (metaId.getLongId() != null) {
            return metaId.getLongId();
        }
        return metaId.getStringId();
    }

    @SuppressWarnings("unchecked")
    public static <T> T convert(IMetaId metaId, Class<T> targetType) {
        Object value = resolveValue(metaId);
        if (value == null) {
            return null;
        }
        if (targetType == Long.class) {
            if (value instanceof Number number) {
                return (T) Long.valueOf(number.longValue());
            }
            if (value instanceof String text) {
                return (T) Long.valueOf(Long.parseLong(text));
            }
        }
        if (targetType == String.class) {
            return (T) String.valueOf(value);
        }
        return targetType.cast(value);
    }
}
