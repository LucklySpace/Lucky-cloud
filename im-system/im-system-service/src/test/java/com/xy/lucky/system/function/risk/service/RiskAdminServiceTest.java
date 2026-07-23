package com.xy.lucky.system.function.risk.service;

import com.xy.lucky.system.function.risk.domain.ImRiskLoginRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskRateLimitRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskUserBanPo;
import com.xy.lucky.system.function.risk.mapper.ImRiskIpRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskLoginRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskRateLimitRuleMapper;
import com.xy.lucky.system.function.risk.mapper.ImRiskUserBanMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RiskAdminServiceTest {
    private ImRiskLoginRuleMapper loginRuleMapper;
    private ImRiskRateLimitRuleMapper rateLimitRuleMapper;
    private ImRiskUserBanMapper userBanMapper;
    private RiskAdminService service;

    @BeforeEach
    void setUp() {
        loginRuleMapper = mock(ImRiskLoginRuleMapper.class);
        rateLimitRuleMapper = mock(ImRiskRateLimitRuleMapper.class);
        ImRiskIpRuleMapper ipRuleMapper = mock(ImRiskIpRuleMapper.class);
        userBanMapper = mock(ImRiskUserBanMapper.class);
        service = new RiskAdminService(loginRuleMapper, rateLimitRuleMapper, ipRuleMapper, userBanMapper);
    }

    @Test
    void saveLoginRuleSetsDefaultsWithoutReflection() {
        when(loginRuleMapper.insert(any(ImRiskLoginRulePo.class))).thenReturn(1);

        boolean saved = service.saveLoginRule(new ImRiskLoginRulePo());

        assertThat(saved).isTrue();
        ArgumentCaptor<ImRiskLoginRulePo> captor = ArgumentCaptor.forClass(ImRiskLoginRulePo.class);
        verify(loginRuleMapper).insert(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo((short) 1);
        assertThat(captor.getValue().getDeleted()).isFalse();
        assertThat(captor.getValue().getCreateTime()).isNotNull();
        assertThat(captor.getValue().getUpdateTime()).isNotNull();
    }

    @Test
    void rejectsInvalidRateLimitThreshold() {
        ImRiskRateLimitRulePo rule = new ImRiskRateLimitRulePo();
        rule.setThreshold(0);

        assertThatThrownBy(() -> service.saveRateLimitRule(rule))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("阈值");
    }

    @Test
    void userBanRequiresUserAndSoftDeletesExistingRecord() {
        assertThatThrownBy(() -> service.saveUserBan(new ImRiskUserBanPo()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("封禁用户");

        ImRiskUserBanPo po = new ImRiskUserBanPo();
        po.setId(9L);
        po.setUserId(10001L);
        when(userBanMapper.selectById(9L)).thenReturn(po);
        when(userBanMapper.updateById(any(ImRiskUserBanPo.class))).thenReturn(1);

        assertThat(service.deleteUserBan(9L)).isTrue();
        assertThat(po.getDeleted()).isTrue();
        assertThat(po.getUpdateTime()).isNotNull();
    }
}
