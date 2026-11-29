package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.welhire.b2c.interview.InterviewType;

import java.util.List;
import java.util.UUID;

public record JdBasedQuestionGenerationRequest(

        @NotNull
        UUID cvId,

        @NotNull
        InterviewType interviewType,

        @NotNull
        UUID jdId,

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
            UUID cvId,
            UUID jdId,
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