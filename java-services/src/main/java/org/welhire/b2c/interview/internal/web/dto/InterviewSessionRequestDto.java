package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.welhire.b2c.interview.InterviewType;

import java.util.List;
import java.util.UUID;

public record InterviewSessionRequestDto(

        @NotNull
        UUID cvId,

        @NotNull
        InterviewType interviewType,

        UUID jdId,

        @Size(max = 200)
        String targetRole,

        @Min(0)
        Integer minExperience,

        @Min(0)
        Integer maxExperience,

        @NotNull
        @Size(min = 1, max = 15)
        List<@NotBlank @Size(max = 60) String> selectedSkills

) {
}