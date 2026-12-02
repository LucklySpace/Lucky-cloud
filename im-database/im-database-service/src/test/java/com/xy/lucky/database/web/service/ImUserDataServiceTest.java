package com.xy.lucky.database.web.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xy.lucky.database.web.mapper.ImUserDataMapper;
import com.xy.lucky.domain.po.ImUserDataPo;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 找人搜索：LIKE 通配符转义 + 单页上限 + 不下发私有 user_extra。
 */
class ImUserDataServiceTest {

    private ImUserDataMapper mapper;
    private ImUserDataService service;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(ImUserDataPo.class);
    }

    @BeforeEach
    void setUp() {
        mapper = mock(ImUserDataMapper.class);
        service = new ImUserDataService();
        ReflectionTestUtils.setField(service, "baseMapper", mapper);
        when(mapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    void escapeLikeShouldEscapePercentUnderscoreAndBackslash() {
        assertThat(ImUserDataService.escapeLike("a%b_c\\d")).isEqualTo("a\\%b\\_c\\\\d");
        assertThat(ImUserDataService.escapeLike("plain")).isEqualTo("plain");
    }

    @Test
    void keywordSearchShouldEscapeWildcardsAndLimitAndDropUserExtra() {
        service.queryByKeyword("50%_off");

        LambdaQueryWrapper<ImUserDataPo> wrapper = captureWrapper();
        String sql = wrapper.getSqlSegment(); // 参数表随 SQL 片段生成才填充，先取片段
        // 通配符已转义：LIKE 参数为 %50\%\_off%
        assertThat(wrapper.getParamNameValuePairs().values()).contains("%50\\%\\_off%");
        assertThat(sql).contains("nickname LIKE").endsWith("limit " + ImUserDataService.SEARCH_LIMIT);
        assertThat(wrapper.getSqlSelect()).contains("user_id", "nickname", "avatar").doesNotContain("user_extra");
    }

    @Test
    void numericKeywordShouldMatchUserIdExactly() {
        service.queryByKeyword("10086");

        LambdaQueryWrapper<ImUserDataPo> wrapper = captureWrapper();
        String sql = wrapper.getSqlSegment();
        assertThat(sql).contains("user_id =").doesNotContain("LIKE").endsWith("limit " + ImUserDataService.SEARCH_LIMIT);
        assertThat(wrapper.getParamNameValuePairs().values()).contains(10086L);
    }

    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<ImUserDataPo> captureWrapper() {
        ArgumentCaptor<LambdaQueryWrapper<ImUserDataPo>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(mapper).selectList(captor.capture());
        return captor.getValue();
    }
}
