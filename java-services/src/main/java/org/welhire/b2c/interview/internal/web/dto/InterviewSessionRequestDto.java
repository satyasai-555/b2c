package org.welhire.b2c.interview.internal.web.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.welhire.b2c.interview.InterviewType;

import java.util.List;

public record InterviewSessionRequestDto(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String cvId,

        @NotNull
        InterviewType interviewType,

        @Pattern(regexp = "[0-9a-f]{24}")
        String jdId,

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