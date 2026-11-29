package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record NextQuestionRequest(

        @NotNull
        UUID interviewSessionId,

        @NotNull
        UUID questionId,

        @NotBlank
        @Size(max = 20000)
        String answer

) {

    @Override
    public String toString() {

        return "NextQuestionRequest[" +
                "interviewSessionId=" + interviewSessionId +
                ", questionId=" + questionId +
                ", answer=[REDACTED]" +
                "]";
    }
}