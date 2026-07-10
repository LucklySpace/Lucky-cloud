package com.xy.lucky.core.model;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IMessageValidationTest {

    private final Validator validator = Validation.byDefaultProvider()
            .configure()
            .messageInterpolator(new ParameterMessageInterpolator())
            .buildValidatorFactory()
            .getValidator();

    @Test
    void textMessageShouldRejectOversizedContent() {
        IMessage.TextMessageBody body = new IMessage.TextMessageBody();
        body.setText("a".repeat(20_001));

        assertThat(validator.validate(body))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("text");
    }

    @Test
    void mediaBodyShouldRejectNegativeSizeAndDuration() {
        IMessage.VideoMessageBody body = new IMessage.VideoMessageBody();
        body.setPath("https://cdn.example.com/video.mp4");
        body.setDuration(-1);
        body.setSize(-1);

        assertThat(validator.validate(body))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("duration", "size");
    }
}
