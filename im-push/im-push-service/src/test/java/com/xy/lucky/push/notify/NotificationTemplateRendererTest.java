package com.xy.lucky.push.notify;

import com.xy.lucky.push.notify.render.NotificationTemplateRenderer;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationTemplateRendererTest {

    private final NotificationTemplateRenderer renderer = new NotificationTemplateRenderer();

    @Test
    void rendersAllThreePlaceholderStyles() {
        Map<String, String> vars = new LinkedHashMap<>();
        vars.put("code", "1234");
        assertThat(renderer.render("your code is {code}", vars)).isEqualTo("your code is 1234");
        assertThat(renderer.render("your code is ${code}", vars)).isEqualTo("your code is 1234");
        assertThat(renderer.render("your code is {{code}}", vars)).isEqualTo("your code is 1234");
    }

    @Test
    void keepsUnknownPlaceholderAndToleratesEmptyInputs() {
        Map<String, String> vars = Map.of("a", "1");
        assertThat(renderer.render("{a} {b}", vars)).isEqualTo("1 {b}");
        assertThat(renderer.render(null, vars)).isNull();
        assertThat(renderer.render("plain", Map.of())).isEqualTo("plain");
    }
}
