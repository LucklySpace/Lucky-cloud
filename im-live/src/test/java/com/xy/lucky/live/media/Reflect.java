package com.xy.lucky.live.media;

import java.lang.reflect.Field;

/** 测试辅助：为字段注入的组件（@Value/@Autowired 私有字段）设值。 */
final class Reflect {

    private Reflect() {
    }

    static void set(Object target, String field, Object value) {
        try {
            Field f = target.getClass().getDeclaredField(field);
            f.setAccessible(true);
            f.set(target, value);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("set field failed: " + field, e);
        }
    }
}
