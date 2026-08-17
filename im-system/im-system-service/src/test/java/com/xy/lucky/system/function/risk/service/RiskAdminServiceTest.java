package com.xy.lucky.system.function.risk.service;

import com.xy.lucky.system.function.risk.domain.ImRiskLoginRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskRateLimitRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskRulePo;
import com.xy.lucky.system.function.risk.domain.ImRiskUserBanPo;
import com.xy.lucky.system.function.risk.mapper.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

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
        service = new RiskAdminService(
                loginRuleMapper, rateLimitRuleMapper, ipRuleMapper, userBanMapper,
                mock(ImRiskProfileMapper.class), mock(ImRiskPunishmentMapper.class),
                mock(ImRiskRuleMapper.class), new ObjectMapper());
    }

    @Test
    void saveLoginRuleSetsDefaultsWithoutReflection() {
        when(loginRuleMapper.insert(any(ImRiskLoginRulePo.class))).thenReturn(1);

        ImRiskLoginRulePo rule = new ImRiskLoginRulePo();
        rule.setRuleName("登录失败频控");
        rule.setDimension("ACCOUNT");
        rule.setThreshold(5);
        rule.setWindowSeconds(300);
        rule.setScore((short) 30);
        boolean saved = service.saveLoginRule(rule);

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

    @Test
    void featureRuleRejectsUnknownSceneFeature() {
        ImRiskRulePo rule = new ImRiskRulePo();
        rule.setRuleCode("LOGIN_FAKE_FEATURE");
        rule.setRuleName("非法特征");
        rule.setBizScene("LOGIN");
        rule.setAction("RECORD");
        rule.setScore((short) 20);
        rule.setConditions("[{\"feature\":\"hasUrl\",\"operator\":\"EQ\",\"value\":\"true\"}]");

        assertThatThrownBy(() -> service.saveFeatureRule(rule))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持特征");
    }

    @Test
    void featureRuleRejectsInvalidBooleanComparison() {
        ImRiskRulePo rule = new ImRiskRulePo();
        rule.setRuleCode("MESSAGE_URL_INVALID");
        rule.setRuleName("非法布尔比较");
        rule.setBizScene("MESSAGE_SEND");
        rule.setAction("RECORD");
        rule.setScore((short) 20);
        rule.setConditions("[{\"feature\":\"hasUrl\",\"operator\":\"GT\",\"value\":\"1\"}]");

        assertThatThrownBy(() -> service.saveFeatureRule(rule))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("不支持数值比较");
    }
}
