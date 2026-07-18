package com.xy.lucky.system.function.content.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveWordAdminRequestValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void acceptsStatusOnlyWordUpdate() {
        SensitiveWordAdminRequest.SaveWord request = new SensitiveWordAdminRequest.SaveWord(
                11L, null, null, null, null, (short) 0, null);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void acceptsStatusOnlyTypeUpdate() {
        SensitiveWordAdminRequest.SaveType request = new SensitiveWordAdminRequest.SaveType(
                12L, null, null, null, null, null, (short) 1);

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void stillRejectsIncompleteWordCreate() {
        SensitiveWordAdminRequest.SaveWord request = new SensitiveWordAdminRequest.SaveWord(
                null, " ", null, null, null, (short) 1, null);

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getMessage())
                .containsExactly("新增敏感词时，敏感词和分类不能为空");
    }

    @Test
    void stillRejectsIncompleteTypeCreate() {
        SensitiveWordAdminRequest.SaveType request = new SensitiveWordAdminRequest.SaveType(
                null, null, " ", null, null, null, (short) 1);

        assertThat(validator.validate(request))
                .extracting(violation -> violation.getMessage())
                .containsExactly("新增敏感词分类时，分类名称不能为空");
    }
}
