package org.welhire.b2c.interview.internal.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;


public record NextQuestionRequest(

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String interviewSessionId,

        @NotNull
        @Pattern(regexp = "[0-9a-f]{24}")
        String questionId,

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