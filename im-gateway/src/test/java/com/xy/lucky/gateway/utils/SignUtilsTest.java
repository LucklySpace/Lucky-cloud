package com.xy.lucky.gateway.utils;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SignUtilsTest {

    @Test
    void calculateSignShouldUseSortedScalarParamsAndHmacSha256() {
        String sign = SignUtils.calculateSign(Map.of(
                "b", 2,
                "a", "one",
                "enabled", true,
                "sign", "client-sign",
                "nested", List.of("ignored")
        ), "secret");

        assertThat(sign).isEqualTo("393B01FD7DFBD009FA657C84B9B15CB5CEF58FC5A9E4902294FAF76A9E6A1396");
    }

    @Test
    void calculateSignShouldNotDependOnInputOrder() {
        String first = SignUtils.calculateSign(Map.of("z", 9, "a", "x"), "secret");
        String second = SignUtils.calculateSign(Map.of("a", "x", "z", 9), "secret");

        assertThat(first).isEqualTo(second);
    }
}
