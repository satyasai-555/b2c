package org.welhire.b2c.interview.internal.ai.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record NextQuestionRequest(

        @NotBlank
        String interviewSessionId,

        @NotBlank
        String questionId,

        @NotNull
        @Size(max = 20_000)
        @JsonInclude(JsonInclude.Include.ALWAYS)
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