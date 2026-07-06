package com.xy.lucky.database.web.utils;

import org.springframework.beans.BeanWrapper;
import org.springframework.beans.BeanWrapperImpl;

import java.beans.PropertyDescriptor;

/**
 * 实体合并工具：将源对象中非 null 字段覆盖到目标对象（用于部分更新 + 乐观锁）。
 */
public final class EntityMergeUtils {

    private EntityMergeUtils() {
    }

    /**
     * 将 {@code source} 中非 null 的属性复制到 {@code target}（不覆盖 target 中为 null 的 source 字段）。
     */
    public static void copyNonNullProperties(Object source, Object target) {
        if (source == null || target == null) {
            return;
        }
        BeanWrapper srcWrap = new BeanWrapperImpl(source);
        BeanWrapper trgWrap = new BeanWrapperImpl(target);
        for (PropertyDescriptor pd : srcWrap.getPropertyDescriptors()) {
            String name = pd.getName();
            if ("class".equals(name)) {
                continue;
            }
            Object value = srcWrap.getPropertyValue(name);
            if (value != null) {
                trgWrap.setPropertyValue(name, value);
            }
        }
    }
}
