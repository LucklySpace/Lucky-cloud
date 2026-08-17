package com.xy.lucky.system.function.risk.convert;

import com.xy.lucky.system.function.risk.dto.RiskRuleCondition;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

@Component
@RequiredArgsConstructor
public class RiskConditionCodec {

    private static final TypeReference<List<RiskRuleCondition>> CONDITION_LIST = new TypeReference<>() {
    };
    private final ObjectMapper objectMapper;

    public String encode(List<RiskRuleCondition> conditions) {
        return objectMapper.writeValueAsString(conditions == null ? List.of() : conditions);
    }

    public List<RiskRuleCondition> decode(String conditions) {
        if (conditions == null || conditions.isBlank()) {
            return List.of();
        }
        return List.copyOf(objectMapper.readValue(conditions, CONDITION_LIST));
    }
}
