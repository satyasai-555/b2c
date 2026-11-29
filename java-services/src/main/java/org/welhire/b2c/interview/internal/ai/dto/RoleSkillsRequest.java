package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record RoleSkillsRequest(

        @NotBlank
        String targetRole,

        @NotNull
        @Min(0)
        Integer minExperience,

        @Min(0)
        Integer maxExperience

) {
}