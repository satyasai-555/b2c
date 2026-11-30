package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.welhire.b2c.interview.InterviewType;

import java.util.List;

public record RoleBasedQuestionGenerationRequest(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String cvId,

        @NotNull
        InterviewType interviewType,

        @NotBlank
        String targetRole,

        @NotNull
        @Min(0)
        Integer minExperience,

        @Min(0)
        Integer maxExperience,

        @NotNull
        @Size(min = 1, max = 15)
        List<@NotBlank @Size(max = 60) String> selectedSkills

) {

    public RoleBasedQuestionGenerationRequest {

        if (interviewType != InterviewType.ROLE_BASED) {

            throw new IllegalArgumentException(
                    "Interview type must be ROLE_BASED"
            );
        }
    }

    public RoleBasedQuestionGenerationRequest(
            String cvId,
            String targetRole,
            Integer minExperience,
            Integer maxExperience,
            List<String> selectedSkills
    ) {

        this(
                cvId,
                InterviewType.ROLE_BASED,
                targetRole,
                minExperience,
                maxExperience,
                selectedSkills
        );
    }
}