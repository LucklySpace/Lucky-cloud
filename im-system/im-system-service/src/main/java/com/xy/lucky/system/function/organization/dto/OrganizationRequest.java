package com.xy.lucky.system.function.organization.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class OrganizationRequest {

    private OrganizationRequest() {
    }

    public record DepartmentSave(
            @Positive Long id,
            @Positive Long parentId,
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String name,
            @Positive Long leaderUserId,
            @Size(max = 32) String phone,
            @Email @Size(max = 128) String email,
            @Min(0) @Max(999999) Integer sortOrder,
            @Min(0) @Max(1) Integer status
    ) {
    }

    public record PostSave(
            @Positive Long id,
            @Positive Long departmentId,
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 128) String name,
            @Size(max = 500) String description,
            @Min(0) @Max(999999) Integer sortOrder,
            @Min(0) @Max(1) Integer status
    ) {
    }

    public record UserAssignment(
            @NotNull @Positive Long userId,
            @Positive Long departmentId,
            @NotNull List<@NotNull @Positive Long> postIds
    ) {
    }
}
