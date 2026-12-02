package com.xy.lucky.quartz.domain;

import com.xy.lucky.rpc.api.quartz.enums.ConcurrencyStrategy;
import com.xy.lucky.rpc.api.quartz.enums.MisfireStrategy;
import com.xy.lucky.rpc.api.quartz.enums.TriggerSource;
import com.xy.lucky.rpc.api.quartz.enums.RouteStrategy;
import com.xy.lucky.rpc.api.quartz.enums.ScheduleType;
import com.xy.lucky.rpc.api.quartz.enums.TaskStatus;
import com.xy.lucky.rpc.api.quartz.enums.TriggerType;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/**
 * 枚举 ⇆ code(int) 列转换器(autoApply 全局生效)。
 *
 * <p>刻意不用 JPA 默认的 ORDINAL:枚举一旦重排/插值,历史数据全部错位。
 * code 是 rpc-api 里带 @JsonValue 的稳定契约,落库与序列化同一口径。
 */
public final class EnumCodeConverters {

    private EnumCodeConverters() {
    }

    @Converter(autoApply = true)
    public static class ScheduleTypeConverter implements AttributeConverter<ScheduleType, Integer> {
        @Override
        public Integer convertToDatabaseColumn(ScheduleType attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public ScheduleType convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : ScheduleType.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class ConcurrencyStrategyConverter implements AttributeConverter<ConcurrencyStrategy, Integer> {
        @Override
        public Integer convertToDatabaseColumn(ConcurrencyStrategy attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public ConcurrencyStrategy convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : ConcurrencyStrategy.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class RouteStrategyConverter implements AttributeConverter<RouteStrategy, Integer> {
        @Override
        public Integer convertToDatabaseColumn(RouteStrategy attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public RouteStrategy convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : RouteStrategy.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class MisfireStrategyConverter implements AttributeConverter<MisfireStrategy, Integer> {
        @Override
        public Integer convertToDatabaseColumn(MisfireStrategy attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public MisfireStrategy convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : MisfireStrategy.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class TriggerSourceConverter implements AttributeConverter<TriggerSource, Integer> {
        @Override
        public Integer convertToDatabaseColumn(TriggerSource attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public TriggerSource convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : TriggerSource.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class TriggerTypeConverter implements AttributeConverter<TriggerType, Integer> {
        @Override
        public Integer convertToDatabaseColumn(TriggerType attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public TriggerType convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : TriggerType.of(dbData);
        }
    }

    @Converter(autoApply = true)
    public static class TaskStatusConverter implements AttributeConverter<TaskStatus, Integer> {
        @Override
        public Integer convertToDatabaseColumn(TaskStatus attribute) {
            return attribute == null ? null : attribute.getCode();
        }

        @Override
        public TaskStatus convertToEntityAttribute(Integer dbData) {
            return dbData == null ? null : TaskStatus.of(dbData);
        }
    }
}
