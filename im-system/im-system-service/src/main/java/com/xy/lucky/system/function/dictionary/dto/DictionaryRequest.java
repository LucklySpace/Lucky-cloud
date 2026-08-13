package com.xy.lucky.system.function.dictionary.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class DictionaryRequest {

    private DictionaryRequest() {
    }

    public record TypeSave(
            @Positive Long id,
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 500) String description,
            @Min(0) @Max(1) Integer status
    ) {
    }

    public record ItemSave(
            @Positive Long id,
            @NotNull @Positive Long typeId,
            @NotBlank @Size(max = 128) String label,
            @NotBlank @Size(max = 128) String value,
            @Size(max = 500) String description,
            @Size(max = 32) String tagType,
            @Min(0) @Max(999999) Integer sortOrder,
            @Min(0) @Max(1) Integer defaultItem,
            @Min(0) @Max(1) Integer status
    ) {
    }
}
