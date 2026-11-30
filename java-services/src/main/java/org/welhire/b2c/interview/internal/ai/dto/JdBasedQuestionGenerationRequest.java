package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.welhire.b2c.interview.InterviewType;

import java.util.List;

public record JdBasedQuestionGenerationRequest(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String cvId,

        @NotNull
        InterviewType interviewType,

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String jdId,

        @NotNull
        @Size(min = 1, max = 15)
        List<@NotBlank @Size(max = 60) String> selectedSkills

) {

    public JdBasedQuestionGenerationRequest {

        if (interviewType != InterviewType.JD_BASED) {

            throw new IllegalArgumentException(
                    "Interview type must be JD_BASED"
            );
        }
    }

    public JdBasedQuestionGenerationRequest(
            String cvId,
            String jdId,
            List<String> selectedSkills
    ) {

        this(
                cvId,
                InterviewType.JD_BASED,
                jdId,
                selectedSkills
        );
    }
}